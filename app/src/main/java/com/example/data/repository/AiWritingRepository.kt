package com.example.data.repository

import android.util.Log
import com.example.core.TextQualityValidator
import com.example.data.model.AcademicImprovementReport
import com.example.data.model.AiAnalysisReport
import com.example.data.model.GrammarIssue
import com.example.data.model.GrammarReport
import com.example.data.model.GrammarSuggestionStatus
import com.example.data.model.HighlightedPassage
import com.example.data.model.QualityAssuranceReport
import com.example.data.model.QuickPatternMetrics
import com.example.data.model.RewritingIntensity
import com.example.data.model.SummaryReport
import com.example.data.model.WritingToolType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiWritingRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val QUICK_SCORE_TIMEOUT_MS = 12_000L
private const val QA_TIMEOUT_MS = 16_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiWritingRepository {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg) {
                Log.e(TAG, "App Check rejected AI request: ${e.message}", e)
                throw IllegalStateException(
                    "Firebase App Check token is invalid. If you installed a debug APK directly on a phone, generate and install a Release APK from AI Studio (Settings > Generate APK) or test in the AI Studio preview.",
                    e
                )
            }
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        temperatureValue: Float? = null,
        topPValue: Float? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemInstructionText) },
        generationConfig = generationConfig {
            maxOutputTokens = 4096
            if (temperatureValue != null) temperature = temperatureValue
            if (topPValue != null) topP = topPValue
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun createJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        systemInstructionText: String,
        maxTokens: Int = 6144,
        temperatureValue: Float? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemInstructionText) },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            if (temperatureValue != null) temperature = temperatureValue
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    // --- 1. Advanced AI Humanizer ---
    private val humanizerInstruction = """
        You are an elite human developmental editor and academic writing specialist.
        Transform awkward, repetitive, mechanical, or formulaic prose into clear, fluent, natural English with organic rhythm and varied syntax — while keeping 100% of original meaning, facts, technical terminology, names, numbers, dates, units, equations, and citations intact.
        Core linguistic rules:
        1. Natural Sentence Variety: Mix concise direct sentences (6-11 words) with mid-length analytical sentences (14-21 words) and occasional layered sentences (24-30 words). Never repeat the same sentence length or opening word across consecutive sentences.
        2. Strip Formulaic Filler & Clichés: Remove empty filler ("it is worth noting", "in order to", "plays a crucial role", "moreover/furthermore/additionally" chains, "delve", "tapestry", "multifaceted", "testament", "pivotal", "underscore", "paramount", "landscape", "realm", "myriad", "utilize", "leverage") unless inside a direct quotation or technical term.
        3. Match Audience Vocabulary: Avoid pretentious or needlessly convoluted synonyms; use clear, precise wording fit for the requested style.
        4. Zero Invention: Never fabricate facts, statistics, research findings, DOIs, or references. Preserve every technical term, equation, numerical result, unit, and citation exactly.
        5. Output ONLY the refined text without headings, commentary, or markdown wrappers.
    """.trimIndent()

    private val humanizerPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            humanizerInstruction,
            temperatureValue = 0.86f,
            topPValue = 0.94f
        )
    }
    private val humanizerFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            humanizerInstruction,
            temperatureValue = 0.86f,
            topPValue = 0.94f
        )
    }

    suspend fun humanizeText(
        text: String,
        style: String,
        intensity: RewritingIntensity = RewritingIntensity.MODERATE,
        targetedSignals: List<String> = emptyList(),
        isDeepPass: Boolean = false,
        onChunk: (String) -> Unit
    ): String = runWithFallback(humanizerPrimary, humanizerFallback) { model ->
        val modeGuidance = when (style) {
            "Natural", "Deep Natural" -> "Balanced, idiomatic human cadence with smooth transitions and varied clause lengths."
            "Academic", "Academic Human" -> "Disciplined scholarly voice fit for peer-reviewed papers: precise, direct, natural academic hedging ('suggests', 'indicates'), zero mechanical filler, and exact citations."
            "Formal" -> "Polished, authoritative formal register with crisp clarity and respectful tone."
            "Professional" -> "Clear, decisive workplace and executive communication focused on brevity, precision, and natural flow."
            "Simple" -> "Plain, accessible everyday language with short clear sentences and zero unnecessary jargon (while keeping essential technical terms accurate)."
            "Conversational" -> "Warm, approachable human voice with fluid rhythm, natural transitions, and occasional contractions where fitting."
            "Technical" -> "Accurate engineering/scientific exposition prioritizing unambiguous domain terminology, equations, units, and logical step-by-step flow."
            "Creative" -> "Vivid, expressive, engaging prose with varied cadence and fresh phrasing while keeping all factual details faithful."
            else -> "Natural, varied human prose matching the requested $style tone."
        }
        val intensityGuidance = when (intensity) {
            RewritingIntensity.LIGHT -> "LIGHT INTENSITY: Perform minimal targeted edits — smooth awkward phrasing, fix repetition, and remove AI clichés while preserving existing sentence order closely."
            RewritingIntensity.MODERATE -> "MODERATE INTENSITY: Improve wording, transitions, and sentence variety across paragraphs while preserving logical sequence and core structure."
            RewritingIntensity.EXTENSIVE -> "EXTENSIVE INTENSITY: Substantially restructure sentence architecture, reorder clauses, shift English tone naturally, and break repetitive symmetry while preserving 100% of facts, technical terms, numbers, units, and citations."
        }
        val extraTargeting = buildString {
            if (isDeepPass) {
                appendLine("- SECOND-PASS DEEP REFINE: Previous draft retained residual uniform cadence or mechanical transitions. Recast repetitive sentence openings and vary clause structures further without altering facts or citations.")
            }
            if (targetedSignals.isNotEmpty()) {
                appendLine("- Specifically resolve these stylistic signals: ${targetedSignals.joinToString("; ")}")
            }
        }.trim()

        val prompt = """
            Refine the following text using style "$style" at $intensityGuidance
            Style guidance: $modeGuidance
            Mandatory constraints:
            - Preserve original meaning, factual claims, names, numbers, dates, units, equations, and in-text/numeric citations accurately.
            - Never invent facts, findings, or citations.
            ${if (extraTargeting.isNotBlank()) extraTargeting else "- Keep natural rhythm, clear transitions, and zero filler."}
            - Output ONLY the rewritten text.

            Text:
            $text
        """.trimIndent()
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onChunk(buffer.toString())
            }
        }
        val result = buffer.toString().trim()
        if (result.isBlank()) error("Model returned an empty response.")
        result
    }

    // --- 2. AI Content Analyzer & Fast Pattern Meter ---
    private val analyzerSchema = Schema.obj(
        properties = mapOf(
            "aiLikelihoodScore" to Schema.integer(description = "Estimated AI-like linguistic pattern score from 0 to 100"),
            "confidenceLevel" to Schema.enumeration(
                values = listOf("LOW", "MEDIUM", "HIGH"),
                description = "Assessment confidence based on text length and clarity of signals"
            ),
            "uncertaintyExplanation" to Schema.string(
                description = "Clear explanation of statistical uncertainty and why linguistic signals never prove human or AI authorship"
            ),
            "overallAssessment" to Schema.string(description = "Concise summary of linguistic observations"),
            "highlightedPassages" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "excerpt" to Schema.string(description = "Exact short excerpt from the input text"),
                        "reason" to Schema.string(description = "Why this passage contributed to the linguistic pattern score"),
                        "patternCategory" to Schema.string(description = "Pattern category such as Uniform Cadence, Formulaic Transition, or Generic Phrasing")
                    )
                ),
                description = "Up to 8 passages from the input text that contributed most to the assessment"
            )
        )
    )

    private val analyzerInstruction =
        "You are a forensic computational linguist. Analyze linguistic patterns associated with AI-generated text (burstiness, syntactic uniformity, formulaic transitions, hedging density, repetitive structures). Never claim that any score proves whether writing is human or AI-generated; always explain probabilistic uncertainty clearly, especially on short, technical, or ESL academic prose."

    private val analyzerPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, analyzerSchema, analyzerInstruction, maxTokens = 6144, temperatureValue = 0.2f)
    }
    private val analyzerFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, analyzerSchema, analyzerInstruction, maxTokens = 6144, temperatureValue = 0.2f)
    }

    private val quickScoreSchema = Schema.obj(
        properties = mapOf(
            "aiLikelihoodScore" to Schema.integer(description = "Estimated AI-like stylistic pattern score from 0 to 100"),
            "summaryNote" to Schema.string(description = "One short sentence summarizing burstiness, transition naturalness, and predictability"),
            "remainingSignals" to Schema.array(
                items = Schema.string(),
                description = "Up to 3 short phrases naming any remaining stylistic uniformity signals, or empty if natural"
            )
        )
    )

    private val quickScoreModel by lazy {
        createJsonModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            quickScoreSchema,
            "You are a fast computational-linguistics scorer. Score stylistic uniformity/AI-pattern likelihood (0-100) based on sentence burstiness, cliché density, predictable openings, and structural symmetry. Probabilistic indicator only; never claims proof of authorship.",
            maxTokens = 512,
            temperatureValue = 0.15f
        )
    }

    suspend fun quickPatternScore(text: String): QuickPatternMetrics? {
        if (text.trim().length < 25) return null
        return try {
            val jsonStr = withTimeout(QUICK_SCORE_TIMEOUT_MS) {
                val prompt = """
                    Score the stylistic AI-pattern likelihood (0-100) of this text.
                    Output JSON with aiLikelihoodScore (0-100), one short summaryNote, and up to 3 brief remainingSignals (empty list if score <= 15).
                    Text:
                    ${text.take(6000)}
                """.trimIndent()
                val buffer = StringBuilder()
                quickScoreModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) return TextQualityValidator.analyzeStylometryLocal(text)
            val obj = JSONObject(jsonStr)
            val signalsArr = obj.optJSONArray("remainingSignals")
            val signals = buildList {
                if (signalsArr != null) {
                    for (i in 0 until signalsArr.length()) {
                        val s = signalsArr.optString(i, "").trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
            }.take(3)
            QuickPatternMetrics(
                aiLikelihoodScore = obj.optInt("aiLikelihoodScore", 0).coerceIn(0, 100),
                summaryNote = obj.optString("summaryNote", "Probabilistic stylistic pattern assessment."),
                remainingSignals = signals
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Quick pattern score fell back to local stylometry: ${e.message}")
            TextQualityValidator.analyzeStylometryLocal(text)
        }
    }

    suspend fun analyzeAiContent(text: String, style: String): AiAnalysisReport {
        val jsonStr = runWithFallback(analyzerPrimary, analyzerFallback) { model ->
            val prompt = """
                Perform a probabilistic linguistic pattern analysis ($style) on the following text.
                Provide:
                1. aiLikelihoodScore (0-100 integer).
                2. confidenceLevel (LOW, MEDIUM, or HIGH).
                3. uncertaintyExplanation explicitly stating that linguistic pattern scores do not prove whether writing is human or AI-generated.
                4. overallAssessment summarizing stylistic and structural patterns.
                5. highlightedPassages containing exact short substrings from the input text that contributed to the score.

                Text:
                $text
            """.trimIndent()
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) error("Analyzer returned an empty response.")
        val obj = JSONObject(jsonStr)
        val passagesArray = obj.optJSONArray("highlightedPassages")
        val passages = buildList {
            if (passagesArray != null) {
                for (i in 0 until passagesArray.length()) {
                    val item = passagesArray.optJSONObject(i) ?: continue
                    add(
                        HighlightedPassage(
                            excerpt = item.optString("excerpt", ""),
                            reason = item.optString("reason", ""),
                            patternCategory = item.optString("patternCategory", "Linguistic Signal")
                        )
                    )
                }
            }
        }.filter { it.excerpt.isNotBlank() }.take(12)

        return AiAnalysisReport(
            aiLikelihoodScore = obj.optInt("aiLikelihoodScore", 0).coerceIn(0, 100),
            confidenceLevel = obj.optString("confidenceLevel", "MEDIUM"),
            uncertaintyExplanation = obj.optString(
                "uncertaintyExplanation",
                "Linguistic pattern scoring estimates stylistic regularity only and never proves whether text is human or AI-generated."
            ),
            overallAssessment = obj.optString("overallAssessment", ""),
            highlightedPassages = passages
        )
    }

    // --- 3. Advanced Paraphrasing Tool ---
    private val paraphraserInstruction = """
        You are an expert human paraphrasing editor built for academic, scientific, and professional writing.
        Understand the full context and restructure sentences from the ground up — offering natural alternative sentence structures, clearer vocabulary, and less repetition — while strictly preserving intended meaning, facts, numbers, units, equations, direct quotations, and citations.
        Never add unsupported claims or invent references. Output only the paraphrased text.
    """.trimIndent()

    private val paraphraserPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            paraphraserInstruction,
            temperatureValue = 0.84f,
            topPValue = 0.94f
        )
    }
    private val paraphraserFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            paraphraserInstruction,
            temperatureValue = 0.84f,
            topPValue = 0.94f
        )
    }

    suspend fun paraphraseText(
        text: String,
        style: String,
        intensity: RewritingIntensity = RewritingIntensity.MODERATE,
        targetedSignals: List<String> = emptyList(),
        isDeepPass: Boolean = false,
        previousAlternative: String? = null,
        onChunk: (String) -> Unit
    ): String = runWithFallback(paraphraserPrimary, paraphraserFallback) { model ->
        val modeDetails = when (style) {
            "Natural", "Deep Rewrite" -> "Overhaul sentence structure and phrasing naturally with smooth flow and varied cadence while keeping every fact, technical term, quote, and citation intact."
            "Fluency" -> "Maximize readability and smoothness; fix awkward or stiff transitions so sentences read effortlessly."
            "Academic" -> "Use disciplined scholarly prose with precise terminology, intact quotations, and exact citations."
            "Formal" -> "Use polished formal register suitable for official reports, dissertations, or correspondence."
            "Concise" -> "Tighten expression by ~25% without losing essential facts, data, or nuance; cut redundant filler."
            "Expand" -> "Clarify and unpack logical connections smoothly without inventing unsupported information."
            else -> "Balanced, clear human paraphrase preserving original tone and meaning."
        }
        val intensityGuidance = when (intensity) {
            RewritingIntensity.LIGHT -> "LIGHT: Keep sentence sequence and phrasing close; adjust only repetitive or stiff expressions."
            RewritingIntensity.MODERATE -> "MODERATE: Offer fresh sentence structures and improved expression while keeping paragraph flow faithful."
            RewritingIntensity.EXTENSIVE -> "EXTENSIVE: Substantially recast syntax and sentence boundaries while preserving 100% of intended meaning, quotations, numbers, technical terms, and citations."
        }
        val extraTargeting = buildString {
            if (!previousAlternative.isNullOrBlank()) {
                appendLine("- ALTERNATIVE VERSION REQUESTED: Produce a clearly distinct alternative phrasing and sentence structure compared to this previous version:")
                appendLine("  \"\"\"${previousAlternative.take(2500)}\"\"\"")
            }
            if (isDeepPass) {
                appendLine("- DEEP REWRITE PASS: Further diversify openings and rhythm while preserving meaning and citations.")
            }
            if (targetedSignals.isNotEmpty()) {
                appendLine("- Address these stylistic signals: ${targetedSignals.joinToString("; ")}")
            }
        }.trim()

        val prompt = """
            Paraphrase the following text using mode "$style" at $intensityGuidance
            Mode guidance: $modeDetails
            Rules:
            - Preserve the author's intended meaning, facts, statistical numbers, units, and equations.
            - Preserve important technical terminology, direct quotations, and citations verbatim.
            - Never introduce unsupported information.
            ${if (extraTargeting.isNotBlank()) extraTargeting else "- Ensure varied sentence rhythm and natural phrasing."}
            - Output only the paraphrased text.

            Text:
            $text
        """.trimIndent()
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onChunk(buffer.toString())
            }
        }
        val result = buffer.toString().trim()
        if (result.isBlank()) error("Paraphraser returned an empty response.")
        result
    }

    // --- 4. Grammar & Writing Improver ---
    private val grammarSchema = Schema.obj(
        properties = mapOf(
            "correctedText" to Schema.string(description = "Full text with grammar, spelling, punctuation, clarity, vocabulary, coherence, and voice improvements applied"),
            "overallSummary" to Schema.string(description = "Brief summary of the overall editorial health and improvements made"),
            "corrections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "originalSnippet" to Schema.string(description = "Exact original problematic phrase found in input"),
                        "correctedSnippet" to Schema.string(description = "Suggested replacement phrase"),
                        "category" to Schema.enumeration(
                            values = listOf(
                                "SPELLING",
                                "PUNCTUATION",
                                "GRAMMAR",
                                "CONSTRUCTION",
                                "CLARITY",
                                "VOCABULARY",
                                "COHERENCE",
                                "VOICE"
                            ),
                            description = "Category including active/passive VOICE, CLARITY, VOCABULARY, and COHERENCE"
                        ),
                        "explanation" to Schema.string(description = "Clear explanation of why the suggestion improves grammar, clarity, coherence, or voice")
                    )
                ),
                description = "List of individual suggestions that the user can accept or reject"
            )
        )
    )

    private val grammarInstruction =
        "You are a rigorous academic copy editor. Detect and suggest improvements for grammar, spelling, punctuation, sentence restructuring (CONSTRUCTION), CLARITY, precise VOCABULARY, paragraph COHERENCE, and active/passive VOICE. Keep exact originalSnippet substrings so each fix can be accepted or rejected individually. Preserve citations, numbers, and specialized scientific terms."

    private val grammarPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, grammarSchema, grammarInstruction, maxTokens = 8192)
    }
    private val grammarFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, grammarSchema, grammarInstruction, maxTokens = 8192)
    }

    suspend fun checkGrammar(text: String, style: String): GrammarReport {
        val jsonStr = runWithFallback(grammarPrimary, grammarFallback) { model ->
            val prompt = """
                Proofread and improve the following text according to $style conventions.
                Check for:
                1. Grammar, spelling, and punctuation errors.
                2. Sentence restructuring (CONSTRUCTION) and CLARITY improvements.
                3. VOCABULARY precision, paragraph COHERENCE, and active/passive VOICE suggestions.
                Provide exact originalSnippet and correctedSnippet pairs so the writer can accept or reject each change individually.

                Text:
                $text
            """.trimIndent()
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) error("Grammar checker returned an empty response.")
        val obj = JSONObject(jsonStr)
        val arr = obj.optJSONArray("corrections")
        val issues = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val orig = item.optString("originalSnippet", "")
                    val corr = item.optString("correctedSnippet", "")
                    if (orig.isBlank() && corr.isBlank()) continue
                    add(
                        GrammarIssue(
                            id = "issue_$i",
                            originalSnippet = orig,
                            correctedSnippet = corr,
                            category = item.optString("category", "GRAMMAR"),
                            explanation = item.optString("explanation", ""),
                            status = GrammarSuggestionStatus.ACCEPTED
                        )
                    )
                }
            }
        }
        return GrammarReport(
            correctedText = obj.optString("correctedText", text),
            overallSummary = obj.optString("overallSummary", ""),
            issues = issues
        )
    }

    // --- 5. Academic Writing Mode ---
    private val academicSchema = Schema.obj(
        properties = mapOf(
            "improvedText" to Schema.string(description = "Scholarly improved text with preserved citations, reference lists, statistical values, and technical terminology"),
            "structuralNotes" to Schema.array(
                items = Schema.string(),
                description = "Key improvements made to academic coherence, tone, organization, and precision"
            ),
            "citationPreservationNote" to Schema.string(
                description = "Confirmation that existing in-text citations, reference lists, statistical results, and technical terms were preserved without fabricating DOIs, authors, or references"
            ),
            "findingsVsInterpretationsNote" to Schema.string(
                description = "Note on how established empirical findings were clearly distinguished from interpretations or hypotheses"
            ),
            "flaggedClaims" to Schema.array(
                items = Schema.string(),
                description = "Specific empirical or factual claims in the draft that lack citations and require supporting scholarly references"
            )
        )
    )

    private val academicInstruction =
        "You are a senior peer-reviewed journal editor for students and university researchers. Elevate scholarly language, coherence, and clarity while strictly preserving scientific accuracy, statistical values, experimental results, technical terminology, in-text citations, and reference lists verbatim. Distinguish clearly between established findings and authorial interpretations. Flag unsupported empirical claims that need supporting references, and NEVER fabricate DOI numbers, authors, statistics, or references."

    private val academicPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, academicSchema, academicInstruction, maxTokens = 8192)
    }
    private val academicFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, academicSchema, academicInstruction, maxTokens = 8192)
    }

    suspend fun improveAcademicWriting(text: String, focus: String): AcademicImprovementReport {
        val jsonStr = runWithFallback(academicPrimary, academicFallback) { model ->
            val prompt = """
                Improve the following academic draft with primary focus on: $focus.
                Mandatory rules:
                - Maintain disciplined scholarly language and improve academic coherence.
                - Preserve scientific accuracy, statistical values (p-values, percentages, sample sizes), units, equations, and technical terminology intact.
                - Preserve all in-text citations and any reference lists verbatim.
                - NEVER fabricate DOI numbers, authors, study results, or references.
                - Distinguish clearly between established findings and interpretations.
                - Populate flaggedClaims with any specific empirical claims in the text that require supporting references.

                Draft:
                $text
            """.trimIndent()
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) error("Academic improver returned an empty response.")
        val obj = JSONObject(jsonStr)
        val notesArr = obj.optJSONArray("structuralNotes")
        val notes = buildList {
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val note = notesArr.optString(i, "").trim()
                    if (note.isNotBlank()) add(note)
                }
            }
        }
        val claimsArr = obj.optJSONArray("flaggedClaims")
        val claims = buildList {
            if (claimsArr != null) {
                for (i in 0 until claimsArr.length()) {
                    val claim = claimsArr.optString(i, "").trim()
                    if (claim.isNotBlank()) add(claim)
                }
            }
        }
        return AcademicImprovementReport(
            improvedText = obj.optString("improvedText", text),
            structuralNotes = notes,
            citationPreservationNote = obj.optString(
                "citationPreservationNote",
                "All original citations, reference lists, statistics, and technical terminology were preserved without inventing references."
            ),
            findingsVsInterpretationsNote = obj.optString(
                "findingsVsInterpretationsNote",
                "Empirical findings and interpretations were phrased with appropriate scholarly distinction."
            ),
            flaggedClaims = claims
        )
    }

    // --- 6. Summarizer ---
    private val summarySchema = Schema.obj(
        properties = mapOf(
            "summaryText" to Schema.string(description = "Accurate summary formatted cleanly for the requested summary mode"),
            "keyArguments" to Schema.array(
                items = Schema.string(),
                description = "Main arguments, key findings, relevant figures, and conclusions preserved from the source"
            ),
            "reductionSummary" to Schema.string(description = "Brief note on summary mode and condensation scope")
        )
    )

    private val summaryInstruction =
        "You are an academic and executive research synthesizer. Produce accurate summaries across Short, Medium, Detailed, Bullet-Point, Academic, and Executive modes while strictly preserving main arguments, findings, relevant figures, and conclusions. NEVER introduce facts, figures, or interpretations absent from the source."

    private val summaryPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, summarySchema, summaryInstruction, maxTokens = 6144)
    }
    private val summaryFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, summarySchema, summaryInstruction, maxTokens = 6144)
    }

    suspend fun summarizeText(text: String, modeOption: String): SummaryReport {
        val guidance = when (modeOption) {
            "Short" -> "2-3 concise sentences capturing only the core thesis, main finding, and primary conclusion."
            "Detailed" -> "a comprehensive multi-paragraph synthesis preserving thesis, methods/evidence, key figures, nuances, and conclusions."
            "Bullet-Point" -> "structured scannable bullet points (using • prefix lines) covering the core objective, key findings, figures, and conclusions."
            "Academic" -> "a structured scholarly abstract-style summary covering background, methods/arguments, quantitative/qualitative findings, and conclusions while retaining technical precision."
            "Executive" -> "a concise decision-oriented executive brief highlighting key outcomes, relevant figures, implications, and bottom-line conclusions."
            else -> "a balanced 1-2 paragraph summary capturing the thesis, key supporting arguments, relevant figures, and conclusion."
        }
        val jsonStr = runWithFallback(summaryPrimary, summaryFallback) { model ->
            val prompt = """
                Generate a $modeOption summary ($guidance) of the following source text.
                Strict rules:
                - Preserve main arguments, important findings, relevant figures, and conclusions.
                - Do NOT introduce any information absent from the source text.

                Text:
                $text
            """.trimIndent()
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) error("Summarizer returned an empty response.")
        val obj = JSONObject(jsonStr)
        val argsArr = obj.optJSONArray("keyArguments")
        val args = buildList {
            if (argsArr != null) {
                for (i in 0 until argsArr.length()) {
                    val arg = argsArr.optString(i, "").trim()
                    if (arg.isNotBlank()) add(arg)
                }
            }
        }
        return SummaryReport(
            summaryText = obj.optString("summaryText", ""),
            keyArguments = args,
            reductionSummary = obj.optString("reductionSummary", "$modeOption summary generated")
        )
    }

    // --- 7. Quality Assurance Engine (Second Pass + Auto-Revision) ---
    private val qaSchema = Schema.obj(
        properties = mapOf(
            "semanticSimilarityScore" to Schema.integer(description = "Estimated meaning preservation 0 to 100"),
            "missingInformation" to Schema.array(
                items = Schema.string(),
                description = "Key facts, numbers, or citations from the original missing in the output (empty if none)"
            ),
            "unsupportedClaims" to Schema.array(
                items = Schema.string(),
                description = "Claims or references introduced in the output that were absent from the original (empty if none)"
            ),
            "needsRevision" to Schema.boolean(description = "True if important meaning drift, dropped data/citations, or unsupported additions require revision"),
            "revisionInstruction" to Schema.string(description = "Specific corrective action if needsRevision is true")
        )
    )

    private val qaEvaluatorModel by lazy {
        createJsonModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            qaSchema,
            "You are a strict writing quality assurance auditor. Compare ORIGINAL vs OUTPUT for semantic similarity, missing critical facts/numbers/citations, and added unsupported claims. For summaries, brevity is expected — flag missingInfo only if core conclusions/figures are distorted, and always flag unsupported additions.",
            maxTokens = 1024,
            temperatureValue = 0.1f
        )
    }

    private val revisionPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            "You are a precision corrective editor. Fix meaning drift, restore any omitted facts/numbers/units/citations/technical terms from the original, and remove any unsupported claims while keeping smooth natural English. Output ONLY the corrected text.",
            temperatureValue = 0.35f
        )
    }
    private val revisionFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            "You are a precision corrective editor. Fix meaning drift, restore any omitted facts/numbers/units/citations/technical terms from the original, and remove any unsupported claims while keeping smooth natural English. Output ONLY the corrected text.",
            temperatureValue = 0.35f
        )
    }

    suspend fun evaluateAndReviseIfNeeded(
        originalText: String,
        candidateOutput: String,
        toolType: WritingToolType,
        style: String
    ): Pair<String, QualityAssuranceReport> {
        if (originalText.isBlank() || candidateOutput.isBlank() || toolType == WritingToolType.ANALYZER) {
            return candidateOutput to TextQualityValidator.evaluateLocalQuality(
                original = originalText,
                rewritten = candidateOutput,
                toolType = toolType
            )
        }

        var aiSemanticScore: Int? = null
        var aiMissing = emptyList<String>()
        var aiUnsupported = emptyList<String>()
        var aiNeedsRevision = false
        var aiRevisionHint = ""

        try {
            val qaJson = withTimeout(QA_TIMEOUT_MS) {
                val qaPrompt = """
                    Audit the quality and fidelity of this ${toolType.displayName} ($style) output against the ORIGINAL.
                    ORIGINAL:
                    ${originalText.take(5000)}

                    OUTPUT:
                    ${candidateOutput.take(5000)}
                """.trimIndent()
                val buf = StringBuilder()
                qaEvaluatorModel.generateContentStream(qaPrompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            if (qaJson.isNotBlank()) {
                val obj = JSONObject(qaJson)
                aiSemanticScore = obj.optInt("semanticSimilarityScore", 0).takeIf { it in 1..100 }
                aiNeedsRevision = obj.optBoolean("needsRevision", false)
                aiRevisionHint = obj.optString("revisionInstruction", "").trim()
                obj.optJSONArray("missingInformation")?.let { arr ->
                    aiMissing = (0 until arr.length()).mapNotNull { i -> arr.optString(i, "").trim().takeIf { it.isNotBlank() } }
                }
                obj.optJSONArray("unsupportedClaims")?.let { arr ->
                    aiUnsupported = (0 until arr.length()).mapNotNull { i -> arr.optString(i, "").trim().takeIf { it.isNotBlank() } }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI QA audit fell back to deterministic validator: ${e.message}")
        }

        val initialReport = TextQualityValidator.evaluateLocalQuality(
            original = originalText,
            rewritten = candidateOutput,
            toolType = toolType,
            aiSemanticScore = aiSemanticScore,
            aiMissingInfo = aiMissing,
            aiUnsupportedClaims = aiUnsupported
        )

        val shouldAutoRevise = !initialReport.passed ||
            (aiNeedsRevision && (aiUnsupported.isNotEmpty() || (toolType != WritingToolType.SUMMARIZER && aiMissing.isNotEmpty())))

        if (!shouldAutoRevise) {
            return candidateOutput to initialReport
        }

        return try {
            val issuesSummary = buildList {
                if (initialReport.missingInformation.isNotEmpty()) add("Restore missing details: ${initialReport.missingInformation.joinToString("; ")}")
                if (initialReport.unsupportedClaims.isNotEmpty()) add("Remove unsupported claims: ${initialReport.unsupportedClaims.joinToString("; ")}")
                if (!initialReport.citationsPreserved) add("Preserve all original citations verbatim.")
                if (!initialReport.numbersAndUnitsPreserved) add("Preserve all original numbers, units, and statistical results accurately.")
                if (!initialReport.namesPreserved) add("Preserve all original proper names, authors, and entities accurately.")
                if (!initialReport.technicalTermsPreserved) add("Keep all specialized technical terms intact.")
                if (aiRevisionHint.isNotBlank()) add(aiRevisionHint)
            }.joinToString("\n- ")

            val revisedText = runWithFallback(revisionPrimary, revisionFallback) { model ->
                val fixPrompt = """
                    Correct the CANDIDATE OUTPUT below so it accurately reflects the ORIGINAL TEXT in the "$style" voice for ${toolType.displayName}.
                    Required fixes:
                    - $issuesSummary

                    ORIGINAL TEXT:
                    $originalText

                    CANDIDATE OUTPUT:
                    $candidateOutput

                    Return ONLY the corrected text.
                """.trimIndent()
                val buf = StringBuilder()
                model.generateContentStream(fixPrompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString().trim()
            }

            if (revisedText.isBlank() || revisedText == candidateOutput) {
                candidateOutput to initialReport
            } else {
                val rechecked = TextQualityValidator.evaluateLocalQuality(
                    original = originalText,
                    rewritten = revisedText,
                    toolType = toolType
                ).copy(
                    autoRevised = true,
                    revisionSummary = "QA second pass detected fidelity issues and automatically revised the output."
                )
                revisedText to rechecked
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-revision pass skipped due to error: ${e.message}")
            candidateOutput to initialReport
        }
    }

    // --- Multimodal PDF Text Extraction Fallback ---
    private val pdfExtractorPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            "Extract all readable text faithfully from the provided PDF document, preserving paragraph breaks and headings. Do not summarize or invent text."
        )
    }
    private val pdfExtractorFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            "Extract all readable text faithfully from the provided PDF document, preserving paragraph breaks and headings. Do not summarize or invent text."
        )
    }

    suspend fun extractTextFromPdfBytes(pdfBytes: ByteArray): String =
        runWithFallback(pdfExtractorPrimary, pdfExtractorFallback) { model ->
            val prompt = content {
                inlineData(pdfBytes, "application/pdf")
                text("Extract and output the full plain text of this PDF document accurately, preserving paragraph breaks. Do not add commentary.")
            }
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
}
