package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WritingToolType(
    val displayName: String,
    val shortLabel: String,
    val tagline: String,
    val styleOptions: List<String>
) {
    HUMANIZER(
        displayName = "AI Humanizer",
        shortLabel = "Humanize",
        tagline = "Eliminate mechanical phrasing and repetitive patterns with natural rhythm while keeping facts, numbers, and citations intact.",
        styleOptions = listOf(
            "Natural",
            "Academic",
            "Formal",
            "Professional",
            "Simple",
            "Conversational",
            "Technical",
            "Creative"
        )
    ),
    ANALYZER(
        displayName = "AI Content Analyzer",
        shortLabel = "AI Check",
        tagline = "Inspect linguistic patterns with probabilistic pattern scoring, burstiness metrics, and passage highlights.",
        styleOptions = listOf("Standard Audit", "Academic Rigor")
    ),
    PARAPHRASER(
        displayName = "Paraphrasing Tool",
        shortLabel = "Paraphrase",
        tagline = "Restructure sentences, paragraphs, or full drafts with alternative versions while preserving terminology and citations.",
        styleOptions = listOf("Natural", "Academic", "Fluency", "Formal", "Concise", "Expand")
    ),
    GRAMMAR(
        displayName = "Grammar Checker",
        shortLabel = "Grammar",
        tagline = "Fix grammar, spelling, punctuation, clarity, vocabulary, coherence, and voice with accept/reject controls.",
        styleOptions = listOf("Academic US", "Academic UK", "General")
    ),
    ACADEMIC(
        displayName = "Academic Improver",
        shortLabel = "Academic",
        tagline = "Elevate scholarly prose, distinguish findings from interpretations, flag uncited claims, and preserve all citations.",
        styleOptions = listOf("Full Academic Polish", "Structure & Flow", "Clarity & Coherence", "Formal Tone")
    ),
    SUMMARIZER(
        displayName = "Summarizer",
        shortLabel = "Summarize",
        tagline = "Distill papers and reports into Short, Medium, Detailed, Bullet-Point, Academic, or Executive summaries.",
        styleOptions = listOf("Short", "Medium", "Detailed", "Bullet-Point", "Academic", "Executive")
    );

    companion object {
        fun fromRaw(raw: String?): WritingToolType =
            entries.firstOrNull { it.name == raw } ?: HUMANIZER

        fun resolveStyleCompat(tool: WritingToolType, rawStyle: String?): String {
            val candidate = rawStyle?.trim().orEmpty()
            if (candidate in tool.styleOptions) return candidate
            return when (candidate) {
                "Deep Natural", "Deep Rewrite", "Standard" -> "Natural"
                "Academic Human" -> "Academic"
                else -> tool.styleOptions.first()
            }
        }
    }
}

enum class RewritingIntensity(val label: String, val description: String) {
    LIGHT("Light", "Minimal editing — preserves original structure closely while smoothing rough spots"),
    MODERATE("Moderate", "Balanced wording and sentence-structure refinement"),
    EXTENSIVE("Extensive", "Substantial syntactic restructuring and tone shift while keeping exact meaning")
}

enum class ParaphraseScope(val label: String) {
    FULL_DOCUMENT("Full Text"),
    PARAGRAPH("Selected Paragraph"),
    SENTENCES("Selected Sentences")
}

enum class GrammarSuggestionStatus {
    ACCEPTED,
    REJECTED
}

enum class DocumentSourceFormat {
    TEXT, TXT, DOCX, PDF;

    companion object {
        fun fromRaw(raw: String?): DocumentSourceFormat =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class AdminGrant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "student",
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val institution: String = "",
    val academicLevel: String = "Undergraduate",
    val bio: String = "",
    val photoUrl: String? = null,
    val totalDocumentsProcessed: Long = 0L,
    val totalWordsProcessed: Long = 0L,
    val dailyWordsUsed: Long = 0L,
    val monthlyWordsUsed: Long = 0L,
    val lastUsageDate: String = "",
    val lastUsageMonth: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WritingDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val toolType: String = WritingToolType.HUMANIZER.name,
    val originalText: String = "",
    val improvedText: String = "",
    val wordCount: Long = 0L,
    val characterCount: Long = 0L,
    val sourceFormat: String = DocumentSourceFormat.TEXT.name,
    val styleOption: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WritingHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val toolType: String = WritingToolType.HUMANIZER.name,
    val actionSummary: String = "",
    val wordsProcessed: Long = 0L,
    val styleUsed: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AIAnalysisResult(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val toolType: String = WritingToolType.ANALYZER.name,
    val aiLikelihoodScore: Long = -1L,
    val confidenceExplanation: String = "",
    val highlightedPassages: List<String> = emptyList(),
    val grammarIssuesCount: Long = 0L,
    val summaryText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val toolType: String = WritingToolType.HUMANIZER.name,
    val wordsUsed: Long = 0L,
    val documentsIncrement: Long = 1L,
    val status: String = "SUCCESS",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planTier: String = "FREE",
    val status: String = "ACTIVE",
    val dailyWordLimit: Long = 1500L,
    val monthlyWordLimit: Long = 25000L,
    val maxDocuments: Long = 25L,
    val enabledTools: List<String> = WritingToolType.entries.map { it.name },
    val durationDays: Long = 30L,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Transaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subscriptionId: String = "",
    val planTier: String = "PREMIUM",
    val amountCents: Long = 1900L,
    val currency: String = "USD",
    val paymentProvider: String = "Stripe (Pending Setup)",
    val status: String = "PENDING_CONFIG",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "",
    val freeDailyWordLimit: Long = 1500L,
    val freeMonthlyWordLimit: Long = 25000L,
    val freeMaxDocuments: Long = 25L,
    val freeEnabledTools: List<String> = WritingToolType.entries.map { it.name },
    val premiumDailyWordLimit: Long = 25000L,
    val premiumMonthlyWordLimit: Long = 400000L,
    val premiumMaxDocuments: Long = 1000L,
    val premiumEnabledTools: List<String> = WritingToolType.entries.map { it.name },
    val premiumDurationDays: Long = 30L,
    val maxDocumentChars: Long = 50000L,
    val paymentsEnabled: Boolean = false,
    val paymentGatewayLabel: String = "Payment Gateway Not Configured",
    val maintenanceNotice: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(adminUid: String): Map<String, Any> = mapOf(
        "freeDailyWordLimit" to freeDailyWordLimit,
        "freeMonthlyWordLimit" to freeMonthlyWordLimit,
        "freeMaxDocuments" to freeMaxDocuments,
        "freeEnabledTools" to freeEnabledTools.take(6),
        "premiumDailyWordLimit" to premiumDailyWordLimit,
        "premiumMonthlyWordLimit" to premiumMonthlyWordLimit,
        "premiumMaxDocuments" to premiumMaxDocuments,
        "premiumEnabledTools" to premiumEnabledTools.take(6),
        "premiumDurationDays" to premiumDurationDays,
        "maxDocumentChars" to maxDocumentChars,
        "paymentsEnabled" to paymentsEnabled,
        "paymentGatewayLabel" to paymentGatewayLabel.take(100),
        "maintenanceNotice" to maintenanceNotice.take(500),
        "updatedBy" to adminUid.take(128),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

// Structured AI output models for rich UI rendering

data class HighlightedPassage(
    val excerpt: String,
    val reason: String,
    val patternCategory: String
)

data class AiAnalysisReport(
    val aiLikelihoodScore: Int,
    val confidenceLevel: String,
    val uncertaintyExplanation: String,
    val overallAssessment: String,
    val highlightedPassages: List<HighlightedPassage>
)

data class GrammarIssue(
    val id: String = "",
    val originalSnippet: String,
    val correctedSnippet: String,
    val category: String,
    val explanation: String,
    val status: GrammarSuggestionStatus = GrammarSuggestionStatus.ACCEPTED
)

data class GrammarReport(
    val correctedText: String,
    val overallSummary: String,
    val issues: List<GrammarIssue>
)

data class AcademicImprovementReport(
    val improvedText: String,
    val structuralNotes: List<String>,
    val citationPreservationNote: String,
    val findingsVsInterpretationsNote: String = "",
    val flaggedClaims: List<String> = emptyList()
)

data class SummaryReport(
    val summaryText: String,
    val keyArguments: List<String>,
    val reductionSummary: String
)

data class QuickPatternMetrics(
    val aiLikelihoodScore: Int,
    val summaryNote: String,
    val remainingSignals: List<String> = emptyList()
)

data class QualityAssuranceReport(
    val semanticSimilarityScore: Int,
    val textChangedPercent: Int = 0,
    val tokensAdded: Int = 0,
    val tokensRemoved: Int = 0,
    val tokensModified: Int = 0,
    val readabilityLevel: String,
    val citationsPreserved: Boolean,
    val technicalTermsPreserved: Boolean,
    val numbersAndUnitsPreserved: Boolean,
    val namesPreserved: Boolean = true,
    val missingInformation: List<String> = emptyList(),
    val unsupportedClaims: List<String> = emptyList(),
    val repeatedExpressions: List<String> = emptyList(),
    val meaningDriftWarning: String? = null,
    val algorithmNote: String = "Text Changed % = token Levenshtein edits / max(tokens); Semantic Preservation = stemmed TF cosine + concept F1 + length & anchor retention.",
    val processingTimeMs: Long = 0L,
    val passed: Boolean,
    val autoRevised: Boolean = false,
    val revisionSummary: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
