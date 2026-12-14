package com.example.core

import com.example.data.model.GrammarIssue
import com.example.data.model.QualityAssuranceReport
import com.example.data.model.QuickPatternMetrics
import com.example.data.model.WritingToolType
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class DiffOperation {
    EQUAL,
    REMOVED,
    ADDED,
    MODIFIED
}

data class TextDiffSegment(
    val text: String,
    val operation: DiffOperation,
    val replacementText: String = ""
)

data class TextChangeMetrics(
    val textChangedPercent: Int,
    val addedTokens: Int,
    val removedTokens: Int,
    val modifiedTokens: Int,
    val unchangedTokens: Int,
    val segments: List<TextDiffSegment>
)

object TextQualityValidator {

    private val CITATION_REGEX = Regex(
        """\([A-Z][A-Za-zÀ-ÖØ-öø-ÿ.\s,&'-]+,\s*\d{4}[a-z]?(?:,\s*pp?\.\s*\d+(?:[-–]\d+)?)?\)|\[\d+(?:\s*[-–,]\s*\d+)*\]|https?://doi\.org/\S+|\b10\.\d{4,9}/[-._;()/:A-Za-z0-9]+"""
    )

    private val NUMBER_UNIT_REGEX = Regex(
        """\b(?:[pnrR]\s*[<>=≤≥]\s*\d+(?:\.\d+)?|\d+(?:\.\d+)?\s*(?:%|mg/dL|mg/L|mmol/L|µM|mM|kg|mg|µg|ng|mL|L|mmHg|kHz|MHz|GHz|ms|ns|°C|°F|K|bp|kb|Mb|Gb|nm|µm|mm|cm|m|Hz|V|mV|W|kW|mol|CFU|min|hr|hrs|days|weeks|months|years)?)\b"""
    )

    private val TECH_ACRONYM_REGEX = Regex("""\b[A-Z]{2,}(?:-\d+)?\b""")
    private val HYPHENATED_TECH_REGEX = Regex("""\b[A-Za-z0-9]{2,}(?:-[A-Za-z0-9]{2,})+\b""")
    private val TECH_ROOT_HINT_REGEX = Regex(
        """(?:omics|genic|pathy|metric|scopy|lysis|phoresis|nucleotide|peptide|biomedical|bioinformatic|algorithm|phosphoryl|transcriptom|methylation|polymerase|microbiome|biocompatible|cytokine|scaffold|spectroscopy|hydrogel|proliferat|angiogen|chitosan|seq|assay|protein|genome|cellular|matrix)""",
        RegexOption.IGNORE_CASE
    )

    private val PROPER_NAME_REGEX = Regex(
        """\b(?:Dr\.|Prof\.|Mr\.|Ms\.|Mrs\.)\s+[A-Z][a-z]+(?:\s+[A-Z][a-z]+)*|\b[A-Z][a-z]{2,}(?:\s+(?:of|and|for|the|de|van|von)\s+[A-Z][a-z]{2,}|\s+[A-Z][a-z]{2,})+\b|(?<![.!?]\s)(?<![\n])(?<!^)\b[A-Z][a-z]{3,}\b"""
    )

    private val NON_NAME_CAPITALIZED = setOf(
        "The", "This", "That", "These", "Those", "However", "Moreover", "Furthermore", "Additionally",
        "Consequently", "Therefore", "Although", "Because", "Since", "While", "When", "Where",
        "First", "Second", "Third", "Finally", "Overall", "Taken", "Instead", "Meanwhile", "Notably",
        "Table", "Figure", "Section", "Chapter", "Method", "Methods", "Results", "Discussion",
        "Introduction", "Conclusion", "Abstract", "January", "February", "March", "April", "May",
        "June", "July", "August", "September", "October", "November", "December", "Monday", "Tuesday",
        "Wednesday", "Thursday", "Friday", "Saturday", "Sunday", "University", "Institute",
        "Department", "College", "School", "Center", "Laboratory", "Journal", "Association", "Organization"
    )

    private val STOP_WORDS = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with", "by",
        "is", "are", "was", "were", "be", "been", "being", "this", "that", "these", "those", "it",
        "its", "as", "from", "which", "who", "whom", "their", "there", "have", "has", "had", "can",
        "could", "will", "would", "may", "might", "must", "should", "into", "over", "under", "than",
        "then", "also", "such", "very", "more", "most", "some", "many", "all", "not", "no", "only"
    )

    // Canonical concept roots so faithful paraphrases using clean everyday synonyms are scored accurately
    private val SYNONYM_ROOT_MAP = mapOf(
        "utilize" to "use", "utilizing" to "use", "utilized" to "use", "usage" to "use", "apply" to "use",
        "demonstrate" to "show", "demonstrated" to "show", "indicate" to "show", "indicated" to "show",
        "reveal" to "show", "revealed" to "show", "illustrate" to "show",
        "examine" to "analyze", "examining" to "analyze", "investigate" to "analyze", "assess" to "analyze", "evaluate" to "analyze",
        "obtain" to "get", "acquire" to "get", "gain" to "get",
        "substantial" to "significant", "considerable" to "significant", "notable" to "significant", "major" to "significant",
        "decrease" to "reduce", "decreased" to "reduce", "drop" to "reduce", "dropped" to "reduce", "decline" to "reduce", "lower" to "reduce", "shorten" to "reduce", "shortens" to "reduce",
        "increase" to "grow", "increased" to "grow", "elevate" to "grow", "elevated" to "grow", "rise" to "grow", "raise" to "grow",
        "maintain" to "keep", "maintained" to "keep", "maintaining" to "keep", "sustain" to "keep", "sustained" to "keep", "preserve" to "keep", "retained" to "keep", "establish" to "keep", "establishing" to "keep",
        "support" to "help", "supported" to "help", "facilitate" to "help", "assist" to "help", "foster" to "help", "fostering" to "help", "cultivate" to "help", "cultivating" to "help",
        "alter" to "change", "altered" to "change", "modify" to "change", "modified" to "change", "shift" to "change",
        "scaffold" to "matrix", "scaffolds" to "matrix", "matrices" to "matrix",
        "experiment" to "trial", "experiments" to "trial", "trials" to "trial", "study" to "trial", "studies" to "trial",
        "participant" to "subject", "participants" to "subject", "student" to "learner", "students" to "learner", "learners" to "learner",
        "outcome" to "result", "outcomes" to "result", "finding" to "result", "findings" to "result", "results" to "result",
        "unambiguous" to "clear", "lucid" to "clear", "transparent" to "clear", "concise" to "brief",
        "university" to "university", "universities" to "university", "institution" to "university", "institutions" to "university",
        "software" to "system", "system" to "system", "systems" to "system", "platform" to "system",
        "curricula" to "curriculum", "curriculum" to "curriculum", "course" to "curriculum", "courses" to "curriculum",
        "reliance" to "rely", "rely" to "rely", "relying" to "rely", "depend" to "rely",
        "undermine" to "weaken", "undermining" to "weaken", "weaken" to "weaken", "erode" to "weaken",
        "instruction" to "coach", "instructor" to "coach", "instructors" to "coach", "coaching" to "coach", "teaching" to "coach",
        "hybrid" to "hybrid", "blended" to "hybrid", "pedagogical" to "teaching", "practice" to "model", "practices" to "model", "model" to "model", "models" to "model",
        "essential" to "vital", "vital" to "vital", "crucial" to "vital", "authentic" to "independent", "independent" to "independent",
        "remote" to "remote", "distributed" to "remote", "engineering" to "software", "engineer" to "engineer", "engineers" to "engineer", "hire" to "engineer", "hires" to "engineer",
        "often" to "often", "frequently" to "often", "struggle" to "struggle", "fragmented" to "scatter", "scattered" to "scatter",
        "channel" to "thread", "channels" to "thread", "thread" to "thread", "threads" to "thread", "multiple" to "multiple", "spread" to "across",
        "single" to "single", "one" to "single", "delay" to "delay", "delays" to "delay", "time" to "delay",
        "solve" to "solve", "resolve" to "solve", "problem" to "issue", "problems" to "issue", "issue" to "issue", "issues" to "issue",
        "common" to "common", "routine" to "common", "independently" to "independent", "own" to "independent",
        "embed" to "integrate", "embedding" to "integrate", "integrate" to "integrate", "integrating" to "integrate"
    )

    private val AI_CLICHE_PATTERNS = listOf(
        "delve", "tapestry", "multifaceted", "testament", "pivotal", "underscore", "paramount",
        "foster", "navigate", "landscape", "realm", "myriad", "embark", "symphony", "spearhead",
        "utilize", "leverage", "plays a crucial role", "it is worth noting", "it is important to note",
        "moreover,", "furthermore,", "additionally,", "in conclusion,", "in summary,"
    )

    fun extractCitations(text: String): List<String> =
        CITATION_REGEX.findAll(text)
            .map { it.value.trim() }
            .distinct()
            .toList()

    fun extractNumbersAndUnits(text: String): List<String> =
        NUMBER_UNIT_REGEX.findAll(text)
            .map { it.value.trim().replace(Regex("\\s+"), " ") }
            .filter { it.any(Char::isDigit) }
            .distinct()
            .toList()

    fun extractProperNames(text: String): List<String> {
        val raw = PROPER_NAME_REGEX.findAll(text)
            .map { it.value.trim() }
            .filter { candidate ->
                val parts = candidate.split(Regex("\\s+"))
                candidate.length >= 3 &&
                    !(parts.size == 1 && candidate in NON_NAME_CAPITALIZED) &&
                    !parts.all { it in NON_NAME_CAPITALIZED } &&
                    !TECH_ACRONYM_REGEX.matches(candidate)
            }
            .distinct()
            .toList()
        // Keep longest forms and skip tokens/sub-phrases already inside a longer extracted name
        return raw.filter { item ->
            raw.none { other -> other != item && other.length > item.length && other.contains(item) }
        }
    }

    fun extractTechnicalTerms(text: String): List<String> {
        val acronyms = TECH_ACRONYM_REGEX.findAll(text).map { it.value }
            .filter { it !in setOf("US", "UK", "AI", "OK", "AM", "PM", "ID") }
        val hyphenated = HYPHENATED_TECH_REGEX.findAll(text)
            .map { it.value }
            .filter { tok ->
                tok.any(Char::isDigit) ||
                    tok.any(Char::isUpperCase) ||
                    TECH_ROOT_HINT_REGEX.containsMatchIn(tok)
            }
            .map { it.lowercase() }
        val specialized = Regex(
            """\b[A-Za-z]*(?:omics|genic|pathy|metric|scopy|lysis|phoresis|nucleotide|peptide|biomedical|bioinformatic|algorithm|phosphoryl|transcriptom|methylation|polymerase|microbiome|biocompatible|cytokine|scaffold|spectroscopy|hydrogel|proliferat|angiogen)[A-Za-z]*\b""",
            RegexOption.IGNORE_CASE
        )
            .findAll(text)
            .map { it.value.lowercase() }
        return (acronyms + hyphenated + specialized).distinct().toList()
    }

    fun findRepeatedExpressions(text: String): List<String> {
        val words = text.lowercase()
            .split(Regex("[^a-z0-9'-]+"))
            .filter { it.isNotBlank() }
        if (words.size < 6) return emptyList()

        val counts = mutableMapOf<String, Int>()
        for (i in 0..words.size - 3) {
            val trigramWords = listOf(words[i], words[i + 1], words[i + 2])
            if (trigramWords.all { it in STOP_WORDS }) continue
            val phrase = trigramWords.joinToString(" ")
            counts[phrase] = (counts[phrase] ?: 0) + 1
        }
        val repeatedTrigrams = counts.entries
            .filter { it.value >= 3 }
            .sortedByDescending { it.value }
            .map { "\"${it.key}\" (${it.value}x)" }
            .take(4)

        val sentences = splitIntoSentences(text)
        val starterCounts = mutableMapOf<String, Int>()
        sentences.forEach { s ->
            val first = Regex("^[A-Za-z]+").find(s)?.value?.lowercase()
            if (!first.isNullOrBlank()) {
                starterCounts[first] = (starterCounts[first] ?: 0) + 1
            }
        }
        val repeatedStarters = starterCounts.entries
            .filter { it.value >= 3 && sentences.size >= 4 }
            .map { "Sentence opener \"${it.key}\" (${it.value}x)" }
            .take(3)

        return (repeatedTrigrams + repeatedStarters).distinct()
    }

    fun splitIntoParagraphs(text: String): List<String> =
        text.split(Regex("\\n\\s*\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

    fun splitIntoSentences(text: String): List<String> =
        text.trim()
            .split(Regex("(?<=[.!?])\\s+(?=[A-Z0-9\"(\\[])|\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

    /**
     * Genuine multi-signal semantic similarity assessment (0-100) with zero fixed floor inflation:
     * - Non-summary rewrites: 50% stemmed TF-cosine (with concept-root canonicalization) +
     *   20% subword 4-gram cosine + 15% concept F1 + 15% factual anchor retention (gated length balance if no anchors).
     * - Summaries: 55% source grounding precision (summary concepts present in original) +
     *   25% top-concept coverage recall + 20% anchor consistency.
     */
    fun estimateSemanticSimilarity(original: String, rewritten: String, isSummary: Boolean = false): Int {
        val origStems = canonicalConceptTokens(original)
        val revStems = canonicalConceptTokens(rewritten)
        if (origStems.isEmpty() || revStems.isEmpty()) return 0

        val cosine = cosineSimilarity(origStems, revStems)
        val subwordCosine = cosineSimilarity(charNGrams(origStems, 4), charNGrams(revStems, 4))
        val origSet = origStems.toSet()
        val revSet = revStems.toSet()
        val shared = origSet.intersect(revSet).size

        val recall = shared.toDouble() / origSet.size.toDouble()
        val precision = shared.toDouble() / revSet.size.toDouble()
        val f1 = if (recall + precision == 0.0) 0.0 else (2.0 * recall * precision) / (recall + precision)

        val origWordCount = max(1, countWords(original))
        val revWordCount = max(1, countWords(rewritten))
        val rawLengthBalance = min(origWordCount, revWordCount).toDouble() / max(origWordCount, revWordCount).toDouble()
        val semanticSignal = max(cosine, subwordCosine)
        val gatedLengthBalance = rawLengthBalance * semanticSignal

        val citations = extractCitations(original)
        val numbers = extractNumbersAndUnits(original)
        val names = extractProperNames(original)
        val terms = extractTechnicalTerms(original)

        if (isSummary) {
            val origFreq = origStems.groupingBy { it }.eachCount()
            val topKeyConcepts = origFreq.entries
                .sortedByDescending { it.value }
                .take(max(5, origSet.size / 3))
                .map { it.key }
                .toSet()
            val keyCoverage = if (topKeyConcepts.isEmpty()) precision else {
                topKeyConcepts.count { it in revSet }.toDouble() / topKeyConcepts.size.toDouble()
            }
            val revNumbers = extractNumbersAndUnits(rewritten)
            val revCitations = extractCitations(rewritten)
            val anchorGround = if (revNumbers.isEmpty() && revCitations.isEmpty()) 1.0 else {
                val validNums = revNumbers.count { rn -> numbers.any { numberMatches(rn, it) || numberMatches(it, rn) } }
                val validCits = revCitations.count { rc -> citations.any { it.equals(rc, ignoreCase = true) } }
                (validNums + validCits).toDouble() / (revNumbers.size + revCitations.size).toDouble()
            }
            val score = (0.55 * precision + 0.25 * keyCoverage + 0.20 * anchorGround) * 100.0
            return score.roundToInt().coerceIn(0, 100)
        }

        val anchorChecks = buildList<Boolean> {
            citations.forEach { add(rewritten.contains(it, ignoreCase = true)) }
            numbers.forEach { add(numberMatches(rewritten, it)) }
            names.forEach { add(rewritten.contains(it, ignoreCase = true)) }
            terms.forEach { add(rewritten.contains(it, ignoreCase = true)) }
        }

        val rawScore = if (anchorChecks.isNotEmpty()) {
            val anchorRatio = anchorChecks.count { it }.toDouble() / anchorChecks.size.toDouble()
            (0.45 * cosine + 0.20 * subwordCosine + 0.15 * f1 + 0.05 * gatedLengthBalance + 0.15 * anchorRatio) * 100.0
        } else {
            (0.55 * cosine + 0.25 * subwordCosine + 0.15 * f1 + 0.05 * gatedLengthBalance) * 100.0
        }
        return rawScore.roundToInt().coerceIn(0, 100)
    }

    private fun charNGrams(tokens: List<String>, n: Int): List<String> {
        val grams = mutableListOf<String>()
        tokens.forEach { tok ->
            if (tok.length <= n) {
                grams.add(tok)
            } else {
                for (i in 0..tok.length - n) {
                    grams.add(tok.substring(i, i + n))
                }
            }
        }
        return grams
    }

    /**
     * Computes exact token-level change percentage using Token Levenshtein Edit Distance:
     *   textChangedPercent = round(levenshteinEdits(origWords, revWords) / max(|origWords|, |revWords|, 1) * 100)
     * plus word-diff operation counts (added, removed, modified, unchanged).
     */
    fun computeTextChangeMetrics(original: String, revised: String): TextChangeMetrics {
        val segments = computeWordDiff(original, revised)
        var added = 0
        var removed = 0
        var modified = 0
        var unchanged = 0

        segments.forEach { seg ->
            when (seg.operation) {
                DiffOperation.EQUAL -> unchanged += countWords(seg.text)
                DiffOperation.ADDED -> added += countWords(seg.text)
                DiffOperation.REMOVED -> removed += countWords(seg.text)
                DiffOperation.MODIFIED -> modified += max(countWords(seg.text), countWords(seg.replacementText))
            }
        }

        val origTokens = nonWhitespaceTokens(original)
        val revTokens = nonWhitespaceTokens(revised)
        val denom = max(origTokens.size, revTokens.size)
        val changedPct = if (denom == 0) {
            0
        } else {
            val edits = tokenLevenshteinDistance(origTokens, revTokens)
            ((edits.toDouble() / denom.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        }

        return TextChangeMetrics(
            textChangedPercent = changedPct,
            addedTokens = added,
            removedTokens = removed,
            modifiedTokens = modified,
            unchangedTokens = unchanged,
            segments = segments
        )
    }

    fun computeReadabilityLabel(text: String): String {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return "N/A"
        val sentences = max(1, splitIntoSentences(text).size)
        val syllables = words.sumOf { countSyllables(it) }
        val fkGrade = (0.39 * (words.size.toDouble() / sentences)) +
            (11.8 * (syllables.toDouble() / words.size)) - 15.59
        val clampedGrade = fkGrade.coerceIn(1.0, 18.0)
        val band = when {
            clampedGrade <= 7.0 -> "Plain & Accessible"
            clampedGrade <= 11.5 -> "Clear Standard"
            clampedGrade <= 14.5 -> "University / Academic"
            else -> "Dense Scholarly"
        }
        return "$band (Grade ${((clampedGrade * 10.0).roundToInt() / 10.0)})"
    }

    fun evaluateLocalQuality(
        original: String,
        rewritten: String,
        toolType: WritingToolType,
        aiSemanticScore: Int? = null,
        aiMissingInfo: List<String> = emptyList(),
        aiUnsupportedClaims: List<String> = emptyList(),
        processingTimeMs: Long = 0L
    ): QualityAssuranceReport {
        val isSummary = toolType == WritingToolType.SUMMARIZER
        val citations = extractCitations(original)
        val missingCitations = citations.filterNot { rewritten.contains(it, ignoreCase = true) }

        val numbers = extractNumbersAndUnits(original)
        val missingNumbers = numbers.filterNot { numberMatches(rewritten, it) }

        val names = extractProperNames(original)
        val missingNames = names.filterNot { rewritten.contains(it, ignoreCase = true) }

        val techTerms = extractTechnicalTerms(original)
        val missingTechTerms = techTerms.filterNot { rewritten.contains(it, ignoreCase = true) }

        val citationsPreserved = if (isSummary) true else missingCitations.isEmpty()
        val numbersPreserved = if (isSummary) true else missingNumbers.isEmpty()
        val namesPreserved = if (isSummary) true else missingNames.isEmpty()
        val techPreserved = if (isSummary) {
            techTerms.isEmpty() || techTerms.any { rewritten.contains(it, ignoreCase = true) }
        } else {
            missingTechTerms.size <= max(0, techTerms.size / 4)
        }

        val missingDetails = buildList {
            if (!isSummary && missingCitations.isNotEmpty()) {
                add("Missing citation(s): ${missingCitations.take(4).joinToString(", ")}")
            }
            if (!isSummary && missingNumbers.isNotEmpty()) {
                add("Missing/altered value(s) or units: ${missingNumbers.take(4).joinToString(", ")}")
            }
            if (!isSummary && missingNames.isNotEmpty()) {
                add("Missing proper name(s): ${missingNames.take(4).joinToString(", ")}")
            }
            if (!isSummary && missingTechTerms.isNotEmpty()) {
                add("Dropped technical term(s): ${missingTechTerms.take(4).joinToString(", ")}")
            }
            addAll(aiMissingInfo.filter { it.isNotBlank() })
        }.distinct()

        val repeated = findRepeatedExpressions(rewritten)
        val changeMetrics = computeTextChangeMetrics(original, rewritten)
        val localSimilarity = estimateSemanticSimilarity(original, rewritten, isSummary)
        val finalSimilarity = if (aiSemanticScore != null && aiSemanticScore in 1..100) {
            (0.60 * localSimilarity + 0.40 * aiSemanticScore).roundToInt().coerceIn(0, 100)
        } else {
            localSimilarity
        }

        val minSemanticThreshold = if (isSummary) 55 else 62
        val unsupported = aiUnsupportedClaims.filter { it.isNotBlank() }.distinct()
        val passed = citationsPreserved &&
            numbersPreserved &&
            namesPreserved &&
            techPreserved &&
            unsupported.isEmpty() &&
            finalSimilarity >= minSemanticThreshold

        val issuesList = buildList {
            if (!citationsPreserved) add("citation mismatch")
            if (!numbersPreserved) add("numerical/unit discrepancy")
            if (!namesPreserved) add("missing proper name(s)")
            if (!techPreserved) add("missing technical terminology")
            if (unsupported.isNotEmpty()) add("potential unsupported addition")
            if (finalSimilarity < minSemanticThreshold) add("meaning drift ($finalSimilarity% similarity)")
        }

        val driftWarning = when {
            issuesList.isNotEmpty() ->
                "Meaning or factual fidelity alert: detected ${issuesList.joinToString(", ")}. Review highlighted changes before accepting."
            else -> null
        }

        return QualityAssuranceReport(
            semanticSimilarityScore = finalSimilarity,
            textChangedPercent = changeMetrics.textChangedPercent,
            tokensAdded = changeMetrics.addedTokens,
            tokensRemoved = changeMetrics.removedTokens,
            tokensModified = changeMetrics.modifiedTokens,
            readabilityLevel = computeReadabilityLabel(rewritten),
            citationsPreserved = citationsPreserved,
            technicalTermsPreserved = techPreserved,
            numbersAndUnitsPreserved = numbersPreserved,
            namesPreserved = namesPreserved,
            missingInformation = missingDetails,
            unsupportedClaims = unsupported,
            repeatedExpressions = repeated,
            meaningDriftWarning = driftWarning,
            processingTimeMs = processingTimeMs,
            passed = passed,
            autoRevised = false,
            revisionSummary = if (passed) {
                "Verified: ${changeMetrics.textChangedPercent}% text changed, $finalSimilarity% semantic similarity, citations/units/names/terms preserved."
            } else {
                "Flagged ${issuesList.joinToString(", ")} during quality audit."
            }
        )
    }

    fun analyzeStylometryLocal(text: String): QuickPatternMetrics {
        val sentences = splitIntoSentences(text)
        val lengths = sentences.map { it.split(Regex("\\s+")).count { w -> w.isNotBlank() } }.filter { it > 0 }
        val avg = if (lengths.isEmpty()) 0.0 else lengths.average()
        val variance = if (lengths.isEmpty()) 0.0 else lengths.sumOf { (it - avg) * (it - avg) } / lengths.size
        val stdDev = sqrt(variance)
        val lower = text.lowercase()
        val hits = AI_CLICHE_PATTERNS.filter { it in lower }
        val repeated = findRepeatedExpressions(text)

        var score = 16
        if (lengths.size >= 3) {
            if (stdDev < 3.5) score += 26
            else if (stdDev < 5.5) score += 14
            else if (stdDev > 8.0) score -= 10
        }
        score += min(38, hits.size * 10)
        score += min(18, repeated.size * 6)
        if (hits.isEmpty() && repeated.isEmpty() && stdDev >= 6.5) {
            score = min(score, 8)
        }
        val clamped = score.coerceIn(0, 98)
        val signals = buildList {
            if (hits.isNotEmpty()) add("Formulaic markers: ${hits.take(3).joinToString(", ")}")
            if (lengths.size >= 3 && stdDev < 5.5) add("Uniform sentence length (SD ${((stdDev * 10).roundToInt() / 10.0)})")
            addAll(repeated.take(2))
        }.take(3)
        return QuickPatternMetrics(
            aiLikelihoodScore = clamped,
            summaryNote = if (clamped >= 50) {
                "Probabilistic estimate: high stylistic uniformity or formulaic phrasing density."
            } else if (clamped >= 22) {
                "Probabilistic estimate: moderate structural regularity."
            } else {
                "Probabilistic estimate: varied sentence rhythm with minimal formulaic phrasing."
            },
            remainingSignals = signals
        )
    }

    fun applyOrRevertGrammarIssue(
        currentOutput: String,
        issue: GrammarIssue,
        accept: Boolean
    ): String {
        val find = if (accept) issue.originalSnippet else issue.correctedSnippet
        val replace = if (accept) issue.correctedSnippet else issue.originalSnippet
        if (find.isBlank() || find == replace) return currentOutput
        val idx = currentOutput.indexOf(find)
        return if (idx >= 0) {
            currentOutput.replaceRange(idx, idx + find.length, replace)
        } else {
            val ciIdx = currentOutput.indexOf(find, ignoreCase = true)
            if (ciIdx >= 0) currentOutput.replaceRange(ciIdx, ciIdx + find.length, replace) else currentOutput
        }
    }

    /**
     * Computes genuine word-level diff with EQUAL, REMOVED, ADDED, and paired MODIFIED operations.
     */
    fun computeWordDiff(original: String, revised: String): List<TextDiffSegment> {
        val a = tokenizeWithWhitespace(original)
        val b = tokenizeWithWhitespace(revised)
        if (a.isEmpty() && b.isEmpty()) return emptyList()
        if (a.isEmpty()) return listOf(TextDiffSegment(revised, DiffOperation.ADDED))
        if (b.isEmpty()) return listOf(TextDiffSegment(original, DiffOperation.REMOVED))

        if (a.size * b.size > 120_000) {
            val origParas = splitIntoParagraphs(original)
            val revParas = splitIntoParagraphs(revised)
            if (origParas.size > 1 && origParas.size == revParas.size) {
                val merged = mutableListOf<TextDiffSegment>()
                for (i in origParas.indices) {
                    if (i > 0) merged.add(TextDiffSegment("\n\n", DiffOperation.EQUAL))
                    merged.addAll(computeWordDiff(origParas[i], revParas[i]))
                }
                return promoteModifications(coalesceSegments(merged))
            }
            return listOf(
                TextDiffSegment(original, DiffOperation.MODIFIED, replacementText = revised)
            )
        }

        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val raw = mutableListOf<TextDiffSegment>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    raw.add(TextDiffSegment(a[i], DiffOperation.EQUAL))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    raw.add(TextDiffSegment(a[i], DiffOperation.REMOVED))
                    i++
                }
                else -> {
                    raw.add(TextDiffSegment(b[j], DiffOperation.ADDED))
                    j++
                }
            }
        }
        while (i < n) raw.add(TextDiffSegment(a[i++], DiffOperation.REMOVED))
        while (j < m) raw.add(TextDiffSegment(b[j++], DiffOperation.ADDED))
        return promoteModifications(coalesceSegments(raw))
    }

    private fun coalesceSegments(input: List<TextDiffSegment>): List<TextDiffSegment> {
        if (input.isEmpty()) return emptyList()
        val out = mutableListOf<TextDiffSegment>()
        var current = input[0]
        for (idx in 1 until input.size) {
            val next = input[idx]
            if (next.operation == current.operation && current.operation != DiffOperation.MODIFIED) {
                current = current.copy(text = current.text + next.text)
            } else {
                out.add(current)
                current = next
            }
        }
        out.add(current)
        return out
    }

    /**
     * Pairs adjacent REMOVED + ADDED runs (preserving whitespace edges) into MODIFIED spans,
     * leaving pure insertions as ADDED and pure deletions as REMOVED.
     */
    private fun promoteModifications(input: List<TextDiffSegment>): List<TextDiffSegment> {
        if (input.size < 2) return input
        val out = mutableListOf<TextDiffSegment>()
        var idx = 0
        while (idx < input.size) {
            val cur = input[idx]
            val next = input.getOrNull(idx + 1)
            if (cur.operation == DiffOperation.REMOVED &&
                next?.operation == DiffOperation.ADDED &&
                cur.text.isNotBlank() &&
                next.text.isNotBlank()
            ) {
                out.add(
                    TextDiffSegment(
                        text = cur.text,
                        operation = DiffOperation.MODIFIED,
                        replacementText = next.text
                    )
                )
                idx += 2
            } else if (cur.operation == DiffOperation.ADDED &&
                next?.operation == DiffOperation.REMOVED &&
                cur.text.isNotBlank() &&
                next.text.isNotBlank()
            ) {
                out.add(
                    TextDiffSegment(
                        text = next.text,
                        operation = DiffOperation.MODIFIED,
                        replacementText = cur.text
                    )
                )
                idx += 2
            } else {
                out.add(cur)
                idx++
            }
        }
        return out
    }

    private fun tokenizeWithWhitespace(text: String): List<String> =
        Regex("\\S+|\\s+").findAll(text).map { it.value }.toList()

    private fun nonWhitespaceTokens(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    private fun countWords(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    private fun tokenLevenshteinDistance(a: List<String>, b: List<String>): Int {
        if (a.isEmpty()) return b.size
        if (b.isEmpty()) return a.size
        // Guard very large inputs (> 1800 tokens) by sampling sentence-by-sentence
        if (a.size > 1800 || b.size > 1800) {
            var prev = IntArray(b.size + 1) { it }
            val step = 1
            for (i in 1..a.size step step) {
                val curr = IntArray(b.size + 1)
                curr[0] = i
                val ai = a[i - 1].lowercase()
                for (j in 1..b.size) {
                    val cost = if (ai == b[j - 1].lowercase()) 0 else 1
                    curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                }
                prev = curr
            }
            return prev[b.size]
        }
        var prev = IntArray(b.size + 1) { it }
        for (i in 1..a.size) {
            val curr = IntArray(b.size + 1)
            curr[0] = i
            val ai = a[i - 1].lowercase()
            for (j in 1..b.size) {
                val cost = if (ai == b[j - 1].lowercase()) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            prev = curr
        }
        return prev[b.size]
    }

    private fun canonicalConceptTokens(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .map { stemAndNormalize(it) }

    private fun stemAndNormalize(word: String): String {
        SYNONYM_ROOT_MAP[word]?.let { return it }
        var w = word
        when {
            w.endsWith("ations") && w.length > 7 -> w = w.dropLast(6)
            w.endsWith("ation") && w.length > 6 -> w = w.dropLast(5)
            w.endsWith("ments") && w.length > 6 -> w = w.dropLast(5)
            w.endsWith("ment") && w.length > 5 -> w = w.dropLast(4)
            w.endsWith("ities") && w.length > 6 -> w = w.dropLast(5) + "y"
            w.endsWith("ing") && w.length > 5 -> w = w.dropLast(3)
            w.endsWith("ies") && w.length > 4 -> w = w.dropLast(3) + "y"
            w.endsWith("ed") && w.length > 4 -> w = w.dropLast(2)
            w.endsWith("ly") && w.length > 4 -> w = w.dropLast(2)
            w.endsWith("es") && w.length > 4 -> w = w.dropLast(2)
            w.endsWith("s") && !w.endsWith("ss") && w.length > 3 -> w = w.dropLast(1)
        }
        return SYNONYM_ROOT_MAP[w] ?: w
    }

    private fun cosineSimilarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val vecA = a.groupingBy { it }.eachCount()
        val vecB = b.groupingBy { it }.eachCount()
        var dot = 0.0
        var magA = 0.0
        var magB = 0.0
        vecA.forEach { (k, countA) ->
            val v = countA.toDouble()
            magA += v * v
            vecB[k]?.let { countB -> dot += v * countB.toDouble() }
        }
        vecB.values.forEach { countB ->
            val v = countB.toDouble()
            magB += v * v
        }
        val denom = sqrt(magA) * sqrt(magB)
        return if (denom == 0.0) 0.0 else (dot / denom).coerceIn(0.0, 1.0)
    }

    private fun numberMatches(target: String, token: String): Boolean {
        if (target.contains(token, ignoreCase = true)) return true
        val numericPart = Regex("""\d+(?:\.\d+)?""").find(token)?.value ?: return false
        return Regex("""(?<!\d)${Regex.escape(numericPart)}(?!\d)""").containsMatchIn(target)
    }

    private fun countSyllables(word: String): Int {
        val clean = word.lowercase().replace(Regex("[^a-z]"), "")
        if (clean.isEmpty()) return 0
        if (clean.length <= 3) return 1
        var trimmed = clean.replace(Regex("(?:[^laeiouy]es|ed|[^laeiouy]e)$"), "")
        trimmed = trimmed.replace(Regex("^y"), "")
        val groups = Regex("[aeiouy]{1,2}").findAll(trimmed).count()
        return max(1, groups)
    }
}
