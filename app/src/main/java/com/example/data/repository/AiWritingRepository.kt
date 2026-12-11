package com.example.data.repository

import android.util.Log
import com.example.data.model.AcademicImprovementReport
import com.example.data.model.AiAnalysisReport
import com.example.data.model.GrammarIssue
import com.example.data.model.GrammarReport
import com.example.data.model.HighlightedPassage
import com.example.data.model.QuickPatternMetrics
import com.example.data.model.SummaryReport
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

    // --- 1. AI Humanizer ---
    private val humanizerInstruction = """
        You are an elite human developmental editor and academic ghostwriter.
        Your mission is to transform stiff, formulaic, or AI-sounding drafts into genuinely natural human prose with authentic rhythm, varied syntax, and organic word choice — while keeping 100% of original facts, figures, citations, quotes, and technical terms intact.
        Core linguistic rules:
        1. High Burstiness: Vary sentence length sharply. Mix short, direct sentences (5-11 words) with mid-length analytical sentences (14-21 words) and occasional layered sentences (24-32 words). Never repeat the same sentence length or clause opening three times in a row.
        2. Zero AI Clichés: Strip stereotypical AI markers unless inside a direct quote or technical proper name — never output "delve", "tapestry", "multifaceted", "testament", "pivotal", "underscore", "paramount", "foster", "navigate", "landscape", "realm", "myriad", "embark", "symphony", "spearhead", "utilize", "leverage", "plays a crucial role", "it is worth noting", "it is important to note", or robotic chains of "Moreover,", "Furthermore,", "Additionally,", "In conclusion,".
        3. Break Robotic Symmetry: Replace repetitive three-item lists, balanced "not only... but also..." structures, and passive nominalizations ("conduct an analysis of") with crisp, direct human phrasing ("analyze").
        4. Strict Fidelity: Preserve all citations like (Author, 2024) or [1], statistics, proper nouns, and specialized terminology accurately. Never invent claims or references.
        5. Output ONLY the rewritten text without headings, notes, or markdown wrappers.
    """.trimIndent()

    private val humanizerPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            humanizerInstruction,
            temperatureValue = 0.88f,
            topPValue = 0.95f
        )
    }
    private val humanizerFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            humanizerInstruction,
            temperatureValue = 0.88f,
            topPValue = 0.95f
        )
    }

    suspend fun humanizeText(
        text: String,
        style: String,
        targetedSignals: List<String> = emptyList(),
        isDeepPass: Boolean = false,
        onChunk: (String) -> Unit
    ): String = runWithFallback(humanizerPrimary, humanizerFallback) { model ->
        val modeGuidance = when (style) {
            "Deep Natural" -> "Maximum natural human cadence. Thoroughly recast syntax, replace stiff academic filler with crisp lived-in prose, and maximize sentence-length variety while keeping all facts and citations exact."
            "Academic Human" -> "Write like an experienced university researcher or journal author: scholarly, clear, direct, grounded, with natural academic hedging ('points to', 'suggests') and zero mechanical transition filler. Preserve all citations verbatim."
            "Formal" -> "Polished, authoritative executive/professional voice with crisp clarity and zero robotic phrasing."
            "Simple" -> "Plain, direct, accessible everyday language with short clear clauses and zero pretentious jargon."
            "Conversational" -> "Warm, natural, human voice with fluid rhythm, occasional contractions where fitting, and effortless transitions."
            else -> "Natural, varied human prose matching the requested $style tone."
        }
        val extraTargeting = buildString {
            if (isDeepPass) {
                appendLine("- DEEP REFINE PASS: The previous draft still showed residual mechanical symmetry or predictable phrasing. Completely recast sentence openings, break long uniform clauses into uneven natural cadences, and eliminate any leftover formal filler.")
            }
            if (targetedSignals.isNotEmpty()) {
                appendLine("- Specifically fix these remaining stylistic signals: ${targetedSignals.joinToString("; ")}")
            }
        }.trim()

        val prompt = """
            Humanize the following text using the "$style" mode.
            Mode guidance: $modeGuidance
            Requirements:
            - Completely rewrite sentence architecture rather than just swapping isolated synonyms.
            - Keep paragraph intent, logical flow, citations, numbers, dates, and specialized domain terms 100% accurate.
            ${if (extraTargeting.isNotBlank()) extraTargeting else "- Ensure smooth, idiomatic, unmistakably human rhythm throughout."}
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
                description = "Clear explanation of statistical uncertainty and why linguistic signals never prove authorship"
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
        "You are a forensic computational linguist. Analyze linguistic patterns associated with AI-generated text (burstiness, syntactic uniformity, formulaic transitions, hedging density, AI clichés). Never claim that any score proves authorship; always explain uncertainty clearly, especially on short, technical, or ESL academic prose."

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
                description = "Up to 3 short phrases naming any remaining AI-like stylistic patterns, or empty if natural"
            )
        )
    )

    private val quickScoreModel by lazy {
        createJsonModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            quickScoreSchema,
            "You are a fast computational-linguistics scorer. Score stylistic AI-pattern likelihood (0-100) based on sentence burstiness, cliché density, predictable openings, and structural symmetry. Be strict on AI clichés/uniform cadence and reward authentic human rhythm.",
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
            if (jsonStr.isBlank()) return null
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
            Log.w(TAG, "Quick pattern score skipped: ${e.message}")
            null
        }
    }

    suspend fun analyzeAiContent(text: String, style: String): AiAnalysisReport {
        val jsonStr = runWithFallback(analyzerPrimary, analyzerFallback) { model ->
            val prompt = """
                Perform an AI-likelihood linguistic pattern analysis ($style) on the following text.
                Provide:
                1. aiLikelihoodScore (0-100 integer).
                2. confidenceLevel (LOW, MEDIUM, or HIGH).
                3. uncertaintyExplanation explicitly noting that linguistic heuristics are probabilistic and do not prove human or AI authorship.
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
                "Linguistic pattern scoring estimates stylistic similarity only and never constitutes proof of authorship."
            ),
            overallAssessment = obj.optString("overallAssessment", ""),
            highlightedPassages = passages
        )
    }

    // --- 3. Paraphrasing Tool ---
    private val paraphraserInstruction = """
        You are an expert human paraphrasing editor built for academic and professional writing.
        Restructure sentences from the ground up — changing clause order, voice, and phrasing naturally — while strictly preserving core meaning, logical relationships, citations, numbers, and specialized technical terminology.
        Avoid stiff thesaurus-swapping and avoid stereotypical AI clichés ("delve", "tapestry", "underscore", "multifaceted", "moreover/furthermore" chains). Vary sentence cadence naturally. Output only the paraphrased text.
    """.trimIndent()

    private val paraphraserPrimary by lazy {
        createTextModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            paraphraserInstruction,
            temperatureValue = 0.82f,
            topPValue = 0.94f
        )
    }
    private val paraphraserFallback by lazy {
        createTextModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            paraphraserInstruction,
            temperatureValue = 0.82f,
            topPValue = 0.94f
        )
    }

    suspend fun paraphraseText(
        text: String,
        style: String,
        targetedSignals: List<String> = emptyList(),
        isDeepPass: Boolean = false,
        onChunk: (String) -> Unit
    ): String = runWithFallback(paraphraserPrimary, paraphraserFallback) { model ->
        val modeDetails = when (style) {
            "Deep Rewrite" -> "Substantially overhaul sentence structure, clause sequencing, and phrasing for natural human flow and zero robotic transitions while preserving every factual point and citation."
            "Fluency" -> "Maximize readability and smoothness; fix awkward or stiff transitions so sentences glide effortlessly like skilled human writing."
            "Academic" -> "Use disciplined scholarly prose with natural academic register, varied sentence cadence, and intact citations/technical terms."
            "Concise" -> "Tighten expression by ~25% without losing any essential facts, data, or nuance; cut redundant filler."
            "Expand" -> "Elaborate logical connections and clarity smoothly in natural human prose without inventing unsupported facts or fluff."
            else -> "Balanced, clear, natural human paraphrase preserving original tone and meaning."
        }
        val extraTargeting = buildString {
            if (isDeepPass) {
                appendLine("- DEEP REWRITE PASS: Aggressively break predictable openings and uniform clause lengths from the previous version while preserving meaning and citations.")
            }
            if (targetedSignals.isNotEmpty()) {
                appendLine("- Address these remaining stylistic signals: ${targetedSignals.joinToString("; ")}")
            }
        }.trim()

        val prompt = """
            Paraphrase the following text using the "$style" mode.
            Mode guidance: $modeDetails
            Rules:
            - Preserve the original meaning, facts, numbers, and logical relationships.
            - Keep established technical terms, proper nouns, formulas, and citations intact rather than swapping them for awkward synonyms.
            ${if (extraTargeting.isNotBlank()) extraTargeting else "- Ensure varied sentence rhythm and natural human phrasing."}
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

    // --- 4. Grammar Checker ---
    private val grammarSchema = Schema.obj(
        properties = mapOf(
            "correctedText" to Schema.string(description = "Full text with spelling, punctuation, grammar, and sentence construction corrected"),
            "overallSummary" to Schema.string(description = "Brief summary of the overall editorial health and improvements made"),
            "corrections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "originalSnippet" to Schema.string(description = "Original problematic phrase"),
                        "correctedSnippet" to Schema.string(description = "Corrected phrase"),
                        "category" to Schema.enumeration(
                            values = listOf("SPELLING", "PUNCTUATION", "GRAMMAR", "CONSTRUCTION"),
                            description = "Category of writing issue"
                        ),
                        "explanation" to Schema.string(description = "Clear pedagogical explanation of why the correction improves the sentence")
                    )
                ),
                description = "List of identified errors and explanations"
            )
        )
    )

    private val grammarInstruction =
        "You are a rigorous academic copy editor. Detect spelling mistakes, punctuation issues, grammatical errors, and awkward sentence constructions, provide the fully corrected text, and explain each correction clearly."

    private val grammarPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, grammarSchema, grammarInstruction, maxTokens = 8192)
    }
    private val grammarFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, grammarSchema, grammarInstruction, maxTokens = 8192)
    }

    suspend fun checkGrammar(text: String, style: String): GrammarReport {
        val jsonStr = runWithFallback(grammarPrimary, grammarFallback) { model ->
            val prompt = """
                Proofread and correct the following text according to $style conventions.
                Identify spelling, punctuation, grammar, and sentence construction issues and explain each fix.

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
                    add(
                        GrammarIssue(
                            originalSnippet = item.optString("originalSnippet", ""),
                            correctedSnippet = item.optString("correctedSnippet", ""),
                            category = item.optString("category", "GRAMMAR"),
                            explanation = item.optString("explanation", "")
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

    // --- 5. Academic Writing Improver ---
    private val academicSchema = Schema.obj(
        properties = mapOf(
            "improvedText" to Schema.string(description = "Academically elevated text with stronger tone, transitions, organization, and preserved citations"),
            "structuralNotes" to Schema.array(
                items = Schema.string(),
                description = "Key improvements made to academic tone, paragraph organization, transitions, and coherence"
            ),
            "citationPreservationNote" to Schema.string(
                description = "Confirmation that existing citations/references were preserved and none were fabricated"
            )
        )
    )

    private val academicInstruction =
        "You are a senior academic journal editor. Improve scholarly tone, paragraph structure, transitions, clarity, and coherence. Strictly preserve all existing citations, data, and references verbatim, and NEVER invent research findings, statistics, or references."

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
                Strict rules:
                - Elevate academic register, clarity, coherence, paragraph organization, and inter-paragraph transitions.
                - Preserve all existing citations and references exactly.
                - NEVER fabricate research findings, citations, statistics, or external references.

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
                    val note = notesArr.optString(i, "")
                    if (note.isNotBlank()) add(note)
                }
            }
        }
        return AcademicImprovementReport(
            improvedText = obj.optString("improvedText", text),
            structuralNotes = notes,
            citationPreservationNote = obj.optString(
                "citationPreservationNote",
                "All original citations and factual claims were preserved without inventing references."
            )
        )
    }

    // --- 6. Summarizer ---
    private val summarySchema = Schema.obj(
        properties = mapOf(
            "summaryText" to Schema.string(description = "Cohesive summary matching the requested detail level"),
            "keyArguments" to Schema.array(
                items = Schema.string(),
                description = "Main arguments, findings, and evidence preserved from the source"
            ),
            "reductionSummary" to Schema.string(description = "Brief note on condensation scope")
        )
    )

    private val summaryInstruction =
        "You are an academic research synthesizer. Produce accurate, structured summaries at the requested length (Short, Medium, or Detailed) while preserving the author's main thesis, arguments, and essential evidence."

    private val summaryPrimary by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, summarySchema, summaryInstruction, maxTokens = 6144)
    }
    private val summaryFallback by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, summarySchema, summaryInstruction, maxTokens = 6144)
    }

    suspend fun summarizeText(text: String, lengthOption: String): SummaryReport {
        val guidance = when (lengthOption) {
            "Short" -> "2-3 concise sentences capturing only the core thesis and primary conclusion."
            "Detailed" -> "a comprehensive multi-paragraph academic synthesis covering thesis, methodology/evidence, nuances, and conclusions."
            else -> "a balanced 1-2 paragraph summary capturing the thesis, key supporting arguments, and conclusion."
        }
        val jsonStr = runWithFallback(summaryPrimary, summaryFallback) { model ->
            val prompt = """
                Generate a $lengthOption summary ($guidance) of the following text.
                Preserve main arguments and important factual information accurately.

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
                    val arg = argsArr.optString(i, "")
                    if (arg.isNotBlank()) add(arg)
                }
            }
        }
        return SummaryReport(
            summaryText = obj.optString("summaryText", ""),
            keyArguments = args,
            reductionSummary = obj.optString("reductionSummary", "$lengthOption summary generated")
        )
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
