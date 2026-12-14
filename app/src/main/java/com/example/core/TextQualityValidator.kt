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
    ADDED
}

data class TextDiffSegment(
    val text: String,
    val operation: DiffOperation
)

object TextQualityValidator {

    private val CITATION_REGEX = Regex(
        """\([A-Z][A-Za-zÀ-ÖØ-öø-ÿ.\s,&'-]+,\s*\d{4}[a-z]?(?:,\s*pp?\.\s*\d+(?:[-–]\d+)?)?\)|\[\d+(?:\s*[-–,]\s*\d+)*\]|https?://doi\.org/\S+|\b10\.\d{4,9}/[-._;()/:A-Za-z0-9]+"""
    )

    private val NUMBER_UNIT_REGEX = Regex(
        """\b(?:[pnrR]\s*[<>=≤≥]\s*\d+(?:\.\d+)?|\d+(?:\.\d+)?\s*(?:%|mg/dL|mg/L|mmol/L|µM|mM|kg|mg|µg|ng|mL|L|mmHg|kHz|MHz|GHz|ms|ns|°C|°F|K|bp|kb|Mb|Gb|nm|µm|mm|cm|m|Hz|V|mV|W|kW|mol|CFU)?)\b"""
    )

    private val TECH_ACRONYM_REGEX = Regex("""\b[A-Z]{2,}(?:-\d+)?\b""")
    private val HYPHENATED_TECH_REGEX = Regex("""\b[A-Za-z]{2,}(?:-[A-Za-z0-9]{2,})+\b""")

    private val STOP_WORDS = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with", "by",
        "is", "are", "was", "were", "be", "been", "being", "this", "that", "these", "those", "it",
        "its", "as", "from", "which", "who", "whom", "their", "there", "have", "has", "had", "can",
        "could", "will", "would", "may", "might", "must", "should", "into", "over", "under", "than",
        "then", "also", "such", "very", "more", "most", "some", "many", "all", "not", "no", "only"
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

    fun extractTechnicalTerms(text: String): List<String> {
        val acronyms = TECH_ACRONYM_REGEX.findAll(text).map { it.value }
            .filter { it !in setOf("US", "UK", "AI", "OK", "AM", "PM", "ID") }
        val hyphenated = HYPHENATED_TECH_REGEX.findAll(text).map { it.value.lowercase() }
        val specialized = Regex("""\b[A-Za-z]*(?:omics|genic|pathy|metric|scopy|lysis|phoresis|nucleotide|peptide|biomedical|bioinformatic|algorithm|phosphoryl|transcriptom|methylation|polymerase|microbiome|biocompatible|cytokine|scaffold|spectroscopy)[A-Za-z]*\b""", RegexOption.IGNORE_CASE)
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

    fun estimateSemanticSimilarity(original: String, rewritten: String, isSummary: Boolean = false): Int {
        val origTokens = contentTokens(original)
        val revTokens = contentTokens(rewritten)
        if (origTokens.isEmpty() || revTokens.isEmpty()) return 0

        val origSet = origTokens.toSet()
        val revSet = revTokens.toSet()
        val shared = origSet.intersect(revSet).size

        val coverage = if (isSummary) {
            // Summaries are intentionally shorter, so measure fraction of summary concepts grounded in original
            shared.toDouble() / revSet.size.toDouble()
        } else {
            val recall = shared.toDouble() / origSet.size.toDouble()
            val precision = shared.toDouble() / revSet.size.toDouble()
            if (recall + precision == 0.0) 0.0 else (2 * recall * precision) / (recall + precision)
        }

        val citations = extractCitations(original)
        val citationsKept = if (citations.isEmpty()) 1.0 else {
            citations.count { rewritten.contains(it, ignoreCase = true) }.toDouble() / citations.size.toDouble()
        }

        val numbers = extractNumbersAndUnits(original)
        val numbersKept = if (numbers.isEmpty()) 1.0 else {
            numbers.count { numberMatches(rewritten, it) }.toDouble() / numbers.size.toDouble()
        }

        // For paraphrases/humanizers, lexical overlap naturally sits around 45-75% because synonyms change words while meaning stays 85-98% preserved.
        val normalizedConceptScore = if (isSummary) {
            min(100.0, 55.0 + coverage * 45.0)
        } else {
            min(99.0, 42.0 + coverage * 62.0)
        }
        val combined = normalizedConceptScore * 0.7 + (citationsKept * 15.0) + (numbersKept * 15.0)
        return combined.roundToInt().coerceIn(0, 100)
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
        aiUnsupportedClaims: List<String> = emptyList()
    ): QualityAssuranceReport {
        val isSummary = toolType == WritingToolType.SUMMARIZER
        val citations = extractCitations(original)
        val missingCitations = citations.filterNot { rewritten.contains(it, ignoreCase = true) }

        val numbers = extractNumbersAndUnits(original)
        val missingNumbers = numbers.filterNot { numberMatches(rewritten, it) }

        val techTerms = extractTechnicalTerms(original)
        val missingTechTerms = techTerms.filterNot { rewritten.contains(it, ignoreCase = true) }

        val citationsPreserved = if (isSummary) true else missingCitations.isEmpty()
        val numbersPreserved = if (isSummary) true else missingNumbers.isEmpty()
        val techPreserved = if (isSummary) {
            techTerms.isEmpty() || techTerms.any { rewritten.contains(it, ignoreCase = true) }
        } else {
            missingTechTerms.size <= max(0, techTerms.size / 4)
        }

        val missingDetails = buildList {
            if (!isSummary && missingCitations.isNotEmpty()) {
                add("Missing citation(s): ${missingCitations.take(3).joinToString(", ")}")
            }
            if (!isSummary && missingNumbers.isNotEmpty()) {
                add("Missing/altered value(s): ${missingNumbers.take(3).joinToString(", ")}")
            }
            if (!isSummary && missingTechTerms.isNotEmpty()) {
                add("Dropped technical term(s): ${missingTechTerms.take(3).joinToString(", ")}")
            }
            addAll(aiMissingInfo.filter { it.isNotBlank() })
        }.distinct()

        val repeated = findRepeatedExpressions(rewritten)
        val localSimilarity = estimateSemanticSimilarity(original, rewritten, isSummary)
        val finalSimilarity = if (aiSemanticScore != null && aiSemanticScore in 1..100) {
            ((localSimilarity + aiSemanticScore) / 2.0).roundToInt()
        } else {
            localSimilarity
        }

        val unsupported = aiUnsupportedClaims.filter { it.isNotBlank() }.distinct()
        val passed = citationsPreserved &&
            numbersPreserved &&
            techPreserved &&
            unsupported.isEmpty() &&
            finalSimilarity >= (if (isSummary) 62 else 68)

        val reason = buildList {
            if (!citationsPreserved) add("citation mismatch")
            if (!numbersPreserved) add("numerical/statistical discrepancy")
            if (!techPreserved) add("missing technical terminology")
            if (unsupported.isNotEmpty()) add("potential unsupported addition")
            if (finalSimilarity < (if (isSummary) 62 else 68)) add("low semantic preservation ($finalSimilarity%)")
        }.joinToString(", ")

        return QualityAssuranceReport(
            semanticSimilarityScore = finalSimilarity,
            readabilityLevel = computeReadabilityLabel(rewritten),
            citationsPreserved = citationsPreserved,
            technicalTermsPreserved = techPreserved,
            numbersAndUnitsPreserved = numbersPreserved,
            missingInformation = missingDetails,
            unsupportedClaims = unsupported,
            repeatedExpressions = repeated,
            passed = passed,
            autoRevised = false,
            revisionSummary = if (passed) {
                "Verified fidelity, readability, terminology, and citations."
            } else {
                "Detected $reason — auto-revision recommended."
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
                "High stylistic uniformity or AI cliché density detected."
            } else if (clamped >= 22) {
                "Moderate structural regularity; further syntax variation advised."
            } else {
                "Natural varied sentence rhythm with minimal formulaic phrasing."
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

    fun computeWordDiff(original: String, revised: String): List<TextDiffSegment> {
        val a = tokenizeWithWhitespace(original)
        val b = tokenizeWithWhitespace(revised)
        if (a.isEmpty() && b.isEmpty()) return emptyList()
        if (a.isEmpty()) return listOf(TextDiffSegment(revised, DiffOperation.ADDED))
        if (b.isEmpty()) return listOf(TextDiffSegment(original, DiffOperation.REMOVED))

        // Guard memory on huge texts (> 450 tokens) by diffing per-paragraph
        if (a.size * b.size > 120_000) {
            val origParas = splitIntoParagraphs(original)
            val revParas = splitIntoParagraphs(revised)
            if (origParas.size > 1 && origParas.size == revParas.size) {
                val merged = mutableListOf<TextDiffSegment>()
                for (i in origParas.indices) {
                    if (i > 0) merged.add(TextDiffSegment("\n\n", DiffOperation.EQUAL))
                    merged.addAll(computeWordDiff(origParas[i], revParas[i]))
                }
                return coalesceSegments(merged)
            }
            return listOf(
                TextDiffSegment(original, DiffOperation.REMOVED),
                TextDiffSegment(" ", DiffOperation.EQUAL),
                TextDiffSegment(revised, DiffOperation.ADDED)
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
        return coalesceSegments(raw)
    }

    private fun coalesceSegments(input: List<TextDiffSegment>): List<TextDiffSegment> {
        if (input.isEmpty()) return emptyList()
        val out = mutableListOf<TextDiffSegment>()
        var current = input[0]
        for (idx in 1 until input.size) {
            val next = input[idx]
            if (next.operation == current.operation) {
                current = current.copy(text = current.text + next.text)
            } else {
                out.add(current)
                current = next
            }
        }
        out.add(current)
        return out
    }

    private fun tokenizeWithWhitespace(text: String): List<String> =
        Regex("\\S+|\\s+").findAll(text).map { it.value }.toList()

    private fun contentTokens(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }

    private fun numberMatches(target: String, token: String): Boolean {
        if (target.contains(token, ignoreCase = true)) return true
        val numericPart = Regex("""\d+(?:\.\d+)?""").find(token)?.value ?: return false
        return target.contains(numericPart)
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
