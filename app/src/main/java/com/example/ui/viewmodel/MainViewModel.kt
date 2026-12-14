package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DocumentProcessor
import com.example.core.TextQualityValidator
import com.example.data.model.AIAnalysisResult
import com.example.data.model.AcademicImprovementReport
import com.example.data.model.AiAnalysisReport
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.GrammarReport
import com.example.data.model.GrammarSuggestionStatus
import com.example.data.model.ParaphraseScope
import com.example.data.model.QualityAssuranceReport
import com.example.data.model.QuickPatternMetrics
import com.example.data.model.RewritingIntensity
import com.example.data.model.Subscription
import com.example.data.model.SummaryReport
import com.example.data.model.SystemSettings
import com.example.data.model.Transaction
import com.example.data.model.UiState
import com.example.data.model.UsageRecord
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.example.data.model.WritingDocument
import com.example.data.model.WritingHistory
import com.example.data.model.WritingToolType
import com.example.data.repository.AiWritingRepository
import com.example.data.repository.FirestoreRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "MainViewModel"
private const val BOOTSTRAPPED_ADMIN_EMAIL = "cephasamuyao@gmail.com"
private const val STOP_TIMEOUT_MS = 5000L
private const val MIN_AI_REQUEST_INTERVAL_MS = 1200L

data class WorkspaceUiState(
    val activeDocumentId: String? = null,
    val title: String = "Untitled Academic Draft",
    val inputText: String = "",
    val outputText: String = "",
    val sourceFormat: DocumentSourceFormat = DocumentSourceFormat.TEXT,
    val selectedTool: WritingToolType = WritingToolType.HUMANIZER,
    val selectedStyle: String = WritingToolType.HUMANIZER.styleOptions.first(),
    val selectedIntensity: RewritingIntensity = RewritingIntensity.MODERATE,
    val paraphraseScope: ParaphraseScope = ParaphraseScope.FULL_DOCUMENT,
    val selectedSegmentIndex: Int = 0,
    val paraphraseAlternatives: List<String> = emptyList(),
    val activeAlternativeIndex: Int = 0,
    val showDiffHighlights: Boolean = true,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val isProcessing: Boolean = false,
    val isImporting: Boolean = false,
    val isVerifyingScore: Boolean = false,
    val autoVerifyNaturalness: Boolean = true,
    val autoDeepPolish: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val beforePatternMetrics: QuickPatternMetrics? = null,
    val afterPatternMetrics: QuickPatternMetrics? = null,
    val qualityReport: QualityAssuranceReport? = null,
    val lastLatencySeconds: Double? = null,
    val analysisReport: AiAnalysisReport? = null,
    val grammarReport: GrammarReport? = null,
    val academicReport: AcademicImprovementReport? = null,
    val summaryReport: SummaryReport? = null
) {
    val wordCount: Int
        get() = inputText.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    val characterCount: Int
        get() = inputText.length

    val outputWordCount: Int
        get() = outputText.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    val outputCharacterCount: Int
        get() = outputText.length

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
}

class MainViewModel(
    private val repository: FirestoreRepository,
    private val aiRepository: AiWritingRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentDisplayName: String,
    val currentPhotoUrl: String?
) : ViewModel() {

    private var lastRequestTimestampMs: Long = 0L

    private val isBootstrappedAdmin: Boolean =
        currentUserEmail.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    val userAccountState: StateFlow<UiState<UserAccount?>> =
        repository.observeUserAccount(currentUserId).toUiStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow()

    val subscriptionState: StateFlow<UiState<Subscription?>> =
        repository.observeSubscription(currentUserId).toUiStateFlow()

    val systemSettings: StateFlow<SystemSettings> =
        repository.observeSystemSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SystemSettings())

    val documentsState: StateFlow<UiState<List<WritingDocument>>> =
        repository.observeDocuments(currentUserId).toUiStateFlow()

    val historyState: StateFlow<UiState<List<WritingHistory>>> =
        repository.observeHistory(currentUserId).toUiStateFlow()

    val analysisResultsState: StateFlow<UiState<List<AIAnalysisResult>>> =
        repository.observeAnalysisResults(currentUserId).toUiStateFlow()

    val transactionsState: StateFlow<UiState<List<Transaction>>> =
        repository.observeTransactions(currentUserId).toUiStateFlow()

    // Admin streams only activate when current user is confirmed admin
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val isAdminFlow: Flow<Boolean> = repository.observeUserAccount(currentUserId)
        .map { account -> isBootstrappedAdmin || account?.role == "admin" }
        .catch { emit(isBootstrappedAdmin) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val adminUsersState: StateFlow<UiState<List<UserAccount>>> = isAdminFlow
        .flatMapLatest { isAdmin -> if (isAdmin) repository.observeAllUsers() else flowOf(emptyList()) }
        .toUiStateFlow(UiState.Success(emptyList()))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val adminSubscriptionsState: StateFlow<UiState<List<Subscription>>> = isAdminFlow
        .flatMapLatest { isAdmin -> if (isAdmin) repository.observeAllSubscriptions() else flowOf(emptyList()) }
        .toUiStateFlow(UiState.Success(emptyList()))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val adminUsageRecordsState: StateFlow<UiState<List<UsageRecord>>> = isAdminFlow
        .flatMapLatest { isAdmin -> if (isAdmin) repository.observeAllUsageRecords() else flowOf(emptyList()) }
        .toUiStateFlow(UiState.Success(emptyList()))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val adminTransactionsState: StateFlow<UiState<List<Transaction>>> = isAdminFlow
        .flatMapLatest { isAdmin -> if (isAdmin) repository.observeAllTransactions() else flowOf(emptyList()) }
        .toUiStateFlow(UiState.Success(emptyList()))

    private val _workspace = MutableStateFlow(WorkspaceUiState())
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _isSavingOnboarding = MutableStateFlow(false)
    val isSavingOnboarding: StateFlow<Boolean> = _isSavingOnboarding.asStateFlow()

    private val _onboardingError = MutableStateFlow<String?>(null)
    val onboardingError: StateFlow<String?> = _onboardingError.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureAccountInitialized(
                uid = currentUserId,
                email = currentUserEmail,
                displayName = currentDisplayName,
                isBootstrappedAdmin = isBootstrappedAdmin
            )
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun completeOnboarding(
        fullName: String,
        institution: String,
        academicLevel: String,
        bio: String
    ) {
        viewModelScope.launch {
            _isSavingOnboarding.value = true
            _onboardingError.value = null
            val existing = (userProfileState.value as? UiState.Success)?.data
            val res = repository.saveStudentProfile(
                uid = currentUserId,
                fullName = fullName,
                institution = institution,
                academicLevel = academicLevel,
                bio = bio,
                photoUrl = currentPhotoUrl,
                existingProfile = existing
            )
            _isSavingOnboarding.value = false
            res.onFailure { e ->
                _onboardingError.value = e.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    fun updateProfile(
        fullName: String,
        institution: String,
        academicLevel: String,
        bio: String
    ) {
        viewModelScope.launch {
            val existing = (userProfileState.value as? UiState.Success)?.data
            val res = repository.saveStudentProfile(
                uid = currentUserId,
                fullName = fullName,
                institution = institution,
                academicLevel = academicLevel,
                bio = bio,
                photoUrl = currentPhotoUrl,
                existingProfile = existing
            )
            res.onSuccess {
                _bannerMessage.value = "Profile updated successfully."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not update profile."
            }
        }
    }

    // --- Workspace Editor Controls ---

    fun selectTool(tool: WritingToolType) {
        _workspace.update { current ->
            current.copy(
                selectedTool = tool,
                selectedStyle = tool.styleOptions.first(),
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun selectStyle(style: String) {
        _workspace.update { it.copy(selectedStyle = style, errorMessage = null) }
    }

    fun selectIntensity(intensity: RewritingIntensity) {
        _workspace.update { it.copy(selectedIntensity = intensity, errorMessage = null) }
    }

    fun selectParaphraseScope(scope: ParaphraseScope) {
        _workspace.update { it.copy(paraphraseScope = scope, selectedSegmentIndex = 0, errorMessage = null) }
    }

    fun selectSegmentIndex(index: Int) {
        _workspace.update { it.copy(selectedSegmentIndex = index.coerceAtLeast(0), errorMessage = null) }
    }

    fun toggleDiffHighlights(enabled: Boolean) {
        _workspace.update { it.copy(showDiffHighlights = enabled) }
    }

    fun updateOutputText(newText: String) {
        _workspace.update { current ->
            val refreshedQa = if (current.inputText.isNotBlank() &&
                newText.isNotBlank() &&
                current.selectedTool != WritingToolType.ANALYZER
            ) {
                TextQualityValidator.evaluateLocalQuality(
                    original = current.inputText.trim(),
                    rewritten = newText,
                    toolType = current.selectedTool
                )
            } else {
                current.qualityReport
            }
            current.copy(outputText = newText, qualityReport = refreshedQa)
        }
    }

    fun setGrammarIssueAccepted(issueId: String, accept: Boolean) {
        _workspace.update { current ->
            val report = current.grammarReport ?: return@update current
            val target = report.issues.firstOrNull { it.id == issueId } ?: return@update current
            val desiredStatus = if (accept) GrammarSuggestionStatus.ACCEPTED else GrammarSuggestionStatus.REJECTED
            if (target.status == desiredStatus) return@update current

            val updatedOutput = TextQualityValidator.applyOrRevertGrammarIssue(
                currentOutput = current.outputText,
                issue = target,
                accept = accept
            )
            val updatedIssues = report.issues.map { issue ->
                if (issue.id == issueId) issue.copy(status = desiredStatus) else issue
            }
            val updatedReport = report.copy(correctedText = updatedOutput, issues = updatedIssues)
            val refreshedQa = if (current.inputText.isNotBlank() && updatedOutput.isNotBlank()) {
                TextQualityValidator.evaluateLocalQuality(
                    original = current.inputText.trim(),
                    rewritten = updatedOutput,
                    toolType = WritingToolType.GRAMMAR
                )
            } else current.qualityReport
            current.copy(
                outputText = updatedOutput,
                grammarReport = updatedReport,
                qualityReport = refreshedQa,
                statusMessage = if (accept) "Applied ${target.category.lowercase()} suggestion." else "Reverted ${target.category.lowercase()} suggestion."
            )
        }
    }

    fun setAllGrammarIssuesAccepted(accept: Boolean) {
        _workspace.update { current ->
            val report = current.grammarReport ?: return@update current
            val desired = if (accept) GrammarSuggestionStatus.ACCEPTED else GrammarSuggestionStatus.REJECTED
            var text = current.outputText
            val updatedIssues = report.issues.map { issue ->
                if (issue.status != desired) {
                    text = TextQualityValidator.applyOrRevertGrammarIssue(text, issue, accept)
                }
                issue.copy(status = desired)
            }
            val refreshedQa = if (current.inputText.isNotBlank() && text.isNotBlank()) {
                TextQualityValidator.evaluateLocalQuality(
                    original = current.inputText.trim(),
                    rewritten = text,
                    toolType = WritingToolType.GRAMMAR
                )
            } else current.qualityReport
            current.copy(
                outputText = text,
                grammarReport = report.copy(correctedText = text, issues = updatedIssues),
                qualityReport = refreshedQa,
                statusMessage = if (accept) "All grammar & style suggestions accepted." else "All grammar & style suggestions reverted."
            )
        }
    }

    fun selectParaphraseAlternative(index: Int) {
        _workspace.update { current ->
            val alt = current.paraphraseAlternatives.getOrNull(index) ?: return@update current
            current.copy(
                outputText = alt,
                activeAlternativeIndex = index,
                qualityReport = TextQualityValidator.evaluateLocalQuality(
                    original = current.inputText.trim(),
                    rewritten = alt,
                    toolType = WritingToolType.PARAPHRASER
                ),
                statusMessage = "Viewing alternative version ${index + 1} of ${current.paraphraseAlternatives.size}."
            )
        }
    }

    fun chainToTool(targetTool: WritingToolType, useOutputAsInput: Boolean) {
        val current = _workspace.value
        val nextInput = if (useOutputAsInput &&
            current.outputText.isNotBlank() &&
            current.selectedTool != WritingToolType.ANALYZER
        ) {
            current.outputText.trim()
        } else {
            current.inputText.trim()
        }
        if (nextInput.isBlank()) return

        _workspace.update { state ->
            val updatedUndo = if (state.inputText != nextInput && state.inputText.isNotBlank()) {
                (state.undoStack + state.inputText).takeLast(30)
            } else {
                state.undoStack
            }
            state.copy(
                inputText = nextInput,
                undoStack = updatedUndo,
                redoStack = emptyList(),
                selectedTool = targetTool,
                selectedStyle = targetTool.styleOptions.first(),
                paraphraseScope = ParaphraseScope.FULL_DOCUMENT,
                selectedSegmentIndex = 0,
                errorMessage = null,
                statusMessage = null
            )
        }
        runActiveTool()
    }

    fun toggleAutoVerifyNaturalness(enabled: Boolean) {
        _workspace.update { it.copy(autoVerifyNaturalness = enabled) }
    }

    fun toggleAutoDeepPolish(enabled: Boolean) {
        _workspace.update { it.copy(autoDeepPolish = enabled) }
    }

    fun updateTitle(newTitle: String) {
        _workspace.update { it.copy(title = newTitle.take(200)) }
    }

    fun updateInputText(newText: String) {
        _workspace.update { current ->
            if (current.inputText == newText) current
            else {
                val updatedUndo = (current.undoStack + current.inputText).takeLast(30)
                current.copy(
                    inputText = newText,
                    undoStack = updatedUndo,
                    redoStack = emptyList(),
                    errorMessage = null
                )
            }
        }
    }

    fun undo() {
        _workspace.update { current ->
            val prev = current.undoStack.lastOrNull() ?: return@update current
            current.copy(
                inputText = prev,
                undoStack = current.undoStack.dropLast(1),
                redoStack = (current.redoStack + current.inputText).takeLast(30)
            )
        }
    }

    fun redo() {
        _workspace.update { current ->
            val next = current.redoStack.lastOrNull() ?: return@update current
            current.copy(
                inputText = next,
                undoStack = (current.undoStack + current.inputText).takeLast(30),
                redoStack = current.redoStack.dropLast(1)
            )
        }
    }

    fun clearWorkspace() {
        _workspace.update { current ->
            val updatedUndo = if (current.inputText.isNotBlank()) {
                (current.undoStack + current.inputText).takeLast(30)
            } else {
                current.undoStack
            }
            current.copy(
                activeDocumentId = null,
                title = "Untitled Academic Draft",
                inputText = "",
                outputText = "",
                sourceFormat = DocumentSourceFormat.TEXT,
                paraphraseAlternatives = emptyList(),
                activeAlternativeIndex = 0,
                selectedSegmentIndex = 0,
                undoStack = updatedUndo,
                redoStack = emptyList(),
                errorMessage = null,
                statusMessage = if (updatedUndo.isNotEmpty()) "Workspace cleared (tap Undo to restore draft)." else null,
                beforePatternMetrics = null,
                afterPatternMetrics = null,
                qualityReport = null,
                lastLatencySeconds = null,
                isVerifyingScore = false,
                analysisReport = null,
                grammarReport = null,
                academicReport = null,
                summaryReport = null
            )
        }
    }

    fun openSavedDocument(doc: WritingDocument) {
        val tool = WritingToolType.fromRaw(doc.toolType)
        val rawStyle = doc.styleOption.substringBefore(" • ").substringBefore(" (").trim()
        val style = WritingToolType.resolveStyleCompat(tool, rawStyle)
        _workspace.update {
            WorkspaceUiState(
                activeDocumentId = doc.id,
                title = doc.title,
                inputText = doc.originalText,
                outputText = doc.improvedText,
                sourceFormat = DocumentSourceFormat.fromRaw(doc.sourceFormat),
                selectedTool = tool,
                selectedStyle = style,
                qualityReport = if (doc.improvedText.isNotBlank() && tool != WritingToolType.ANALYZER) {
                    TextQualityValidator.evaluateLocalQuality(doc.originalText, doc.improvedText, tool)
                } else null,
                statusMessage = "Loaded saved document."
            )
        }
    }

    fun importFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _workspace.update { it.copy(isImporting = true, errorMessage = null, statusMessage = null) }
            try {
                val imported = DocumentProcessor.importDocument(
                    context = context,
                    uri = uri,
                    pdfAiFallbackExtractor = { bytes -> aiRepository.extractTextFromPdfBytes(bytes) }
                )
                val maxChars = systemSettings.value.maxDocumentChars.toInt().coerceAtLeast(1000)
                val clipped = imported.text.take(maxChars)
                _workspace.update { current ->
                    current.copy(
                        activeDocumentId = null,
                        title = imported.title,
                        inputText = clipped,
                        outputText = "",
                        sourceFormat = imported.format,
                        undoStack = (current.undoStack + current.inputText).takeLast(30),
                        redoStack = emptyList(),
                        isImporting = false,
                        statusMessage = "Imported ${imported.format.name} (${clipped.length} chars)."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _workspace.update {
                    it.copy(
                        isImporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to import document."
                    )
                }
            }
        }
    }

    fun exportDocument(context: Context, uri: Uri, format: DocumentSourceFormat) {
        val state = _workspace.value
        if (state.inputText.isBlank() && state.outputText.isBlank()) {
            _bannerMessage.value = "Nothing to export yet."
            return
        }
        viewModelScope.launch {
            try {
                when (format) {
                    DocumentSourceFormat.TXT, DocumentSourceFormat.TEXT -> {
                        val content = state.outputText.ifBlank { state.inputText }
                        DocumentProcessor.exportTxt(context, uri, content)
                    }
                    DocumentSourceFormat.DOCX -> {
                        DocumentProcessor.exportDocx(
                            context = context,
                            uri = uri,
                            title = state.title,
                            originalText = state.inputText,
                            improvedText = state.outputText
                        )
                    }
                    DocumentSourceFormat.PDF -> {
                        DocumentProcessor.exportPdf(
                            context = context,
                            uri = uri,
                            title = state.title,
                            toolLabel = state.selectedTool.displayName,
                            originalText = state.inputText,
                            improvedText = state.outputText
                        )
                    }
                }
                _workspace.update { it.copy(statusMessage = "Exported as ${format.name} successfully.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _workspace.update { it.copy(errorMessage = e.localizedMessage ?: "Export failed.") }
            }
        }
    }

    // --- Execute Active AI Writing Tool ---

    private fun extractScopedTarget(text: String, scope: ParaphraseScope, index: Int): Triple<String, List<String>, Int> {
        if (scope == ParaphraseScope.FULL_DOCUMENT) return Triple(text, emptyList(), 0)
        val units = when (scope) {
            ParaphraseScope.PARAGRAPH -> TextQualityValidator.splitIntoParagraphs(text)
            ParaphraseScope.SENTENCES -> TextQualityValidator.splitIntoSentences(text)
            ParaphraseScope.FULL_DOCUMENT -> emptyList()
        }
        if (units.isEmpty()) return Triple(text, emptyList(), 0)
        val safeIdx = index.coerceIn(0, units.lastIndex)
        return Triple(units[safeIdx], units, safeIdx)
    }

    private fun reassembleScopedResult(
        scope: ParaphraseScope,
        units: List<String>,
        targetIdx: Int,
        rewrittenUnit: String
    ): String {
        if (units.isEmpty()) return rewrittenUnit
        val mutable = units.toMutableList()
        mutable[targetIdx] = rewrittenUnit
        return when (scope) {
            ParaphraseScope.PARAGRAPH -> mutable.joinToString("\n\n")
            ParaphraseScope.SENTENCES -> mutable.joinToString(" ")
            ParaphraseScope.FULL_DOCUMENT -> rewrittenUnit
        }
    }

    fun runActiveTool() {
        val currentState = _workspace.value
        if (currentState.isProcessing) return

        val nowMs = System.currentTimeMillis()
        if (lastRequestTimestampMs > 0L && nowMs - lastRequestTimestampMs < MIN_AI_REQUEST_INTERVAL_MS) {
            _workspace.update { it.copy(errorMessage = "Please wait a moment before starting another AI request.") }
            return
        }

        val text = currentState.inputText.trim()
        val settings = systemSettings.value
        val account = (userAccountState.value as? UiState.Success)?.data
        val profile = (userProfileState.value as? UiState.Success)?.data
        val subscription = (subscriptionState.value as? UiState.Success)?.data
        val docsList = (documentsState.value as? UiState.Success)?.data.orEmpty()

        // 1. Account status & input validation checks
        if (account?.accountStatus == "suspended") {
            _workspace.update { it.copy(errorMessage = "Your account is suspended. Contact an administrator.") }
            return
        }
        if (text.isBlank() || text.length < 10 || currentState.wordCount < 2) {
            _workspace.update {
                it.copy(errorMessage = "Enter at least 2 words (10+ characters) before running ${currentState.selectedTool.displayName}.")
            }
            return
        }
        if (text.length > settings.maxDocumentChars) {
            _workspace.update {
                it.copy(errorMessage = "Document exceeds the ${settings.maxDocumentChars} character maximum.")
            }
            return
        }

        val wordCount = currentState.wordCount.toLong()
        val tool = currentState.selectedTool
        val style = currentState.selectedStyle
        val intensity = currentState.selectedIntensity
        val styleLabelForHistory = if (tool == WritingToolType.HUMANIZER || tool == WritingToolType.PARAPHRASER) {
            "$style • ${intensity.label}".take(80)
        } else {
            style.take(80)
        }

        // 2. Subscription & quota checks (skip for admin, enforce for students)
        val isAdmin = isBootstrappedAdmin || account?.role == "admin"
        if (!isAdmin && subscription != null) {
            if (subscription.status != "ACTIVE") {
                _workspace.update { it.copy(errorMessage = "Your subscription is ${subscription.status.lowercase()}. Please renew or contact admin.") }
                return
            }
            if (tool.name !in subscription.enabledTools) {
                _workspace.update { it.copy(errorMessage = "${tool.displayName} is not enabled on your current plan.") }
                return
            }
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val dailyUsed = if (profile?.lastUsageDate == today) profile.dailyWordsUsed else 0L
            val monthlyUsed = if (profile?.lastUsageMonth == month) profile.monthlyWordsUsed else 0L

            if (dailyUsed + wordCount > subscription.dailyWordLimit) {
                _workspace.update {
                    it.copy(errorMessage = "Daily word limit reached ($dailyUsed / ${subscription.dailyWordLimit} words). Upgrade or wait until tomorrow.")
                }
                return
            }
            if (monthlyUsed + wordCount > subscription.monthlyWordLimit) {
                _workspace.update {
                    it.copy(errorMessage = "Monthly word limit reached ($monthlyUsed / ${subscription.monthlyWordLimit} words).")
                }
                return
            }
            if (currentState.activeDocumentId == null && docsList.size >= subscription.maxDocuments) {
                _workspace.update {
                    it.copy(errorMessage = "Document limit reached (${docsList.size} / ${subscription.maxDocuments}). Delete older documents or upgrade.")
                }
                return
            }
        }

        lastRequestTimestampMs = nowMs
        viewModelScope.launch {
            val startedAtNs = System.nanoTime()
            val shouldVerify = currentState.autoVerifyNaturalness &&
                (tool == WritingToolType.HUMANIZER || tool == WritingToolType.PARAPHRASER)

            _workspace.update {
                it.copy(
                    isProcessing = true,
                    isVerifyingScore = shouldVerify,
                    errorMessage = null,
                    statusMessage = "Running ${tool.displayName}...",
                    outputText = "",
                    paraphraseAlternatives = emptyList(),
                    activeAlternativeIndex = 0,
                    beforePatternMetrics = null,
                    afterPatternMetrics = null,
                    qualityReport = null,
                    lastLatencySeconds = null,
                    analysisReport = null,
                    grammarReport = null,
                    academicReport = null,
                    summaryReport = null
                )
            }

            try {
                var finalOutput = ""
                var aiScore = -1
                var confidenceExp = ""
                var passages = emptyList<String>()
                var grammarCount = 0
                var summarySnippet = ""
                var beforeMetrics: QuickPatternMetrics? = null
                var afterMetrics: QuickPatternMetrics? = null
                var qaReport: QualityAssuranceReport? = null

                when (tool) {
                    WritingToolType.HUMANIZER, WritingToolType.PARAPHRASER -> {
                        val (targetChunk, scopeUnits, targetIdx) = if (tool == WritingToolType.PARAPHRASER) {
                            extractScopedTarget(text, currentState.paraphraseScope, currentState.selectedSegmentIndex)
                        } else {
                            Triple(text, emptyList(), 0)
                        }

                        coroutineScope {
                            val beforeDeferred = if (shouldVerify) {
                                async { aiRepository.quickPatternScore(targetChunk) }
                            } else null

                            var generatedChunk = if (tool == WritingToolType.HUMANIZER) {
                                aiRepository.humanizeText(targetChunk, style, intensity) { partial ->
                                    _workspace.update { it.copy(outputText = partial) }
                                }
                            } else {
                                aiRepository.paraphraseText(targetChunk, style, intensity) { partial ->
                                    val preview = reassembleScopedResult(currentState.paraphraseScope, scopeUnits, targetIdx, partial)
                                    _workspace.update { it.copy(outputText = preview) }
                                }
                            }

                            if (shouldVerify) {
                                _workspace.update { it.copy(statusMessage = "Checking cadence & naturalness...") }
                                beforeMetrics = beforeDeferred?.await()
                                afterMetrics = aiRepository.quickPatternScore(generatedChunk)
                                _workspace.update {
                                    it.copy(
                                        beforePatternMetrics = beforeMetrics,
                                        afterPatternMetrics = afterMetrics
                                    )
                                }
                            }

                            // Optional 2-pass Deep Polish when enabled and residual score > 12%
                            val initialAfter = afterMetrics
                            if (currentState.autoDeepPolish &&
                                (initialAfter == null || initialAfter.aiLikelihoodScore > 12)
                            ) {
                                val currentScoreLabel = initialAfter?.aiLikelihoodScore?.let { "$it%" } ?: "initial pass"
                                _workspace.update {
                                    it.copy(statusMessage = "Running Deep Polish pass (from $currentScoreLabel)...")
                                }
                                generatedChunk = if (tool == WritingToolType.HUMANIZER) {
                                    aiRepository.humanizeText(
                                        text = generatedChunk,
                                        style = style,
                                        intensity = intensity,
                                        targetedSignals = initialAfter?.remainingSignals.orEmpty(),
                                        isDeepPass = true
                                    ) { partial ->
                                        _workspace.update { it.copy(outputText = partial) }
                                    }
                                } else {
                                    aiRepository.paraphraseText(
                                        text = generatedChunk,
                                        style = style,
                                        intensity = intensity,
                                        targetedSignals = initialAfter?.remainingSignals.orEmpty(),
                                        isDeepPass = true
                                    ) { partial ->
                                        val preview = reassembleScopedResult(currentState.paraphraseScope, scopeUnits, targetIdx, partial)
                                        _workspace.update { it.copy(outputText = preview) }
                                    }
                                }
                                if (shouldVerify) {
                                    afterMetrics = aiRepository.quickPatternScore(generatedChunk)
                                }
                            }

                            // Mandatory Second-Pass Quality Assurance Engine
                            _workspace.update { it.copy(statusMessage = "Running Quality Assurance verification...") }
                            val (verifiedChunk, evaluatedQa) = aiRepository.evaluateAndReviseIfNeeded(
                                originalText = targetChunk,
                                candidateOutput = generatedChunk,
                                toolType = tool,
                                style = style
                            )
                            qaReport = evaluatedQa
                            finalOutput = reassembleScopedResult(currentState.paraphraseScope, scopeUnits, targetIdx, verifiedChunk)

                            if (evaluatedQa.autoRevised && shouldVerify) {
                                afterMetrics = aiRepository.quickPatternScore(verifiedChunk)
                            }
                        }

                        if (tool == WritingToolType.PARAPHRASER) {
                            _workspace.update {
                                it.copy(
                                    paraphraseAlternatives = listOf(finalOutput),
                                    activeAlternativeIndex = 0
                                )
                            }
                        }
                        afterMetrics?.let { metrics ->
                            aiScore = metrics.aiLikelihoodScore
                            confidenceExp = metrics.summaryNote
                            passages = metrics.remainingSignals
                        }
                    }

                    WritingToolType.ANALYZER -> {
                        val report = aiRepository.analyzeAiContent(text, style)
                        aiScore = report.aiLikelihoodScore
                        confidenceExp = "${report.confidenceLevel}: ${report.uncertaintyExplanation}"
                        passages = report.highlightedPassages.map { "[${it.patternCategory}] ${it.excerpt}" }
                        summarySnippet = report.overallAssessment
                        finalOutput = ""
                        _workspace.update { it.copy(analysisReport = report, outputText = "") }
                    }

                    WritingToolType.GRAMMAR -> {
                        val report = aiRepository.checkGrammar(text, style)
                        _workspace.update { it.copy(statusMessage = "Verifying editorial fidelity...") }
                        val (verifiedText, evaluatedQa) = aiRepository.evaluateAndReviseIfNeeded(
                            originalText = text,
                            candidateOutput = report.correctedText,
                            toolType = tool,
                            style = style
                        )
                        qaReport = evaluatedQa
                        val finalReport = if (evaluatedQa.autoRevised) report.copy(correctedText = verifiedText) else report
                        grammarCount = finalReport.issues.size
                        summarySnippet = finalReport.overallSummary
                        finalOutput = finalReport.correctedText
                        _workspace.update { it.copy(grammarReport = finalReport, outputText = finalOutput) }
                    }

                    WritingToolType.ACADEMIC -> {
                        val report = aiRepository.improveAcademicWriting(text, style)
                        _workspace.update { it.copy(statusMessage = "Running Quality Assurance & citation audit...") }
                        val (verifiedText, evaluatedQa) = aiRepository.evaluateAndReviseIfNeeded(
                            originalText = text,
                            candidateOutput = report.improvedText,
                            toolType = tool,
                            style = style
                        )
                        qaReport = evaluatedQa
                        val finalReport = if (evaluatedQa.autoRevised) report.copy(improvedText = verifiedText) else report
                        summarySnippet = finalReport.citationPreservationNote
                        finalOutput = finalReport.improvedText
                        _workspace.update { it.copy(academicReport = finalReport, outputText = finalOutput) }
                    }

                    WritingToolType.SUMMARIZER -> {
                        val report = aiRepository.summarizeText(text, style)
                        _workspace.update { it.copy(statusMessage = "Auditing summary against source...") }
                        val (verifiedSummary, evaluatedQa) = aiRepository.evaluateAndReviseIfNeeded(
                            originalText = text,
                            candidateOutput = report.summaryText,
                            toolType = tool,
                            style = style
                        )
                        qaReport = evaluatedQa
                        val finalReport = if (evaluatedQa.autoRevised) report.copy(summaryText = verifiedSummary) else report
                        summarySnippet = finalReport.summaryText
                        finalOutput = buildString {
                            appendLine(finalReport.summaryText)
                            if (finalReport.keyArguments.isNotEmpty()) {
                                appendLine()
                                appendLine("Key Arguments & Findings:")
                                finalReport.keyArguments.forEach { arg -> appendLine("• $arg") }
                            }
                        }.trim()
                        _workspace.update { it.copy(summaryReport = finalReport, outputText = finalOutput) }
                    }
                }

                // Persist to Firestore
                val saveRes = repository.recordToolRun(
                    uid = currentUserId,
                    existingDocumentId = currentState.activeDocumentId,
                    title = currentState.title,
                    toolType = tool,
                    originalText = text,
                    improvedText = finalOutput,
                    wordCount = wordCount,
                    characterCount = text.length.toLong(),
                    sourceFormat = currentState.sourceFormat,
                    styleOption = styleLabelForHistory,
                    aiLikelihoodScore = aiScore,
                    confidenceExplanation = confidenceExp,
                    highlightedPassages = passages,
                    grammarIssuesCount = grammarCount,
                    summaryText = summarySnippet,
                    currentProfile = profile
                )

                val savedId = saveRes.getOrNull()
                val elapsedMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(1L)
                val elapsedSec = ((elapsedMs / 10.0).toInt() / 100.0)
                val qaWithTiming = qaReport?.copy(processingTimeMs = elapsedMs)
                val qaNote = if (qaWithTiming?.autoRevised == true) " (QA auto-revised for fidelity)" else ""
                _workspace.update {
                    it.copy(
                        activeDocumentId = savedId ?: it.activeDocumentId,
                        outputText = finalOutput,
                        isProcessing = false,
                        isVerifyingScore = false,
                        beforePatternMetrics = beforeMetrics ?: it.beforePatternMetrics,
                        afterPatternMetrics = afterMetrics ?: it.afterPatternMetrics,
                        qualityReport = qaWithTiming,
                        lastLatencySeconds = elapsedSec,
                        statusMessage = if (saveRes.isSuccess) {
                            "${tool.displayName} complete in ${elapsedSec}s$qaNote & saved."
                        } else {
                            "${tool.displayName} complete in ${elapsedSec}s$qaNote (cloud sync warning: ${saveRes.exceptionOrNull()?.localizedMessage})."
                        }
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI processing timed out", e)
                val msg = "AI request timed out. Please try again with a shorter passage."
                repository.recordAiError(currentUserId, tool, wordCount, msg)
                _workspace.update { it.copy(isProcessing = false, isVerifyingScore = false, errorMessage = msg, statusMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI processing failed", e)
                val msg = e.localizedMessage ?: "AI processing failed."
                repository.recordAiError(currentUserId, tool, wordCount, msg)
                _workspace.update { it.copy(isProcessing = false, isVerifyingScore = false, errorMessage = msg, statusMessage = null) }
            }
        }
    }

    fun generateAlternativeParaphrase() {
        val currentState = _workspace.value
        val text = currentState.inputText.trim()
        if (currentState.isProcessing || text.isBlank() || currentState.selectedTool != WritingToolType.PARAPHRASER) return

        val nowMs = System.currentTimeMillis()
        if (nowMs - lastRequestTimestampMs < MIN_AI_REQUEST_INTERVAL_MS) {
            _workspace.update { it.copy(errorMessage = "Please wait a moment before generating another alternative.") }
            return
        }

        val profile = (userProfileState.value as? UiState.Success)?.data
        val subscription = (subscriptionState.value as? UiState.Success)?.data
        val account = (userAccountState.value as? UiState.Success)?.data
        val isAdmin = isBootstrappedAdmin || account?.role == "admin"
        val wordCount = currentState.wordCount.toLong()
        if (!isAdmin && subscription != null) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val dailyUsed = if (profile?.lastUsageDate == today) profile.dailyWordsUsed else 0L
            if (dailyUsed + wordCount > subscription.dailyWordLimit) {
                _workspace.update { it.copy(errorMessage = "Daily word limit reached ($dailyUsed / ${subscription.dailyWordLimit} words).") }
                return
            }
        }

        lastRequestTimestampMs = nowMs
        viewModelScope.launch {
            val startedAtNs = System.nanoTime()
            val (targetChunk, scopeUnits, targetIdx) = extractScopedTarget(
                text,
                currentState.paraphraseScope,
                currentState.selectedSegmentIndex
            )
            val prevAlt = currentState.outputText.trim()
            val style = currentState.selectedStyle
            val intensity = currentState.selectedIntensity

            _workspace.update {
                it.copy(
                    isProcessing = true,
                    errorMessage = null,
                    statusMessage = "Generating an alternative paraphrase version..."
                )
            }
            try {
                val rawAlt = aiRepository.paraphraseText(
                    text = targetChunk,
                    style = style,
                    intensity = intensity,
                    previousAlternative = prevAlt
                ) { partial ->
                    val preview = reassembleScopedResult(currentState.paraphraseScope, scopeUnits, targetIdx, partial)
                    _workspace.update { it.copy(outputText = preview) }
                }
                _workspace.update { it.copy(statusMessage = "Auditing alternative version with QA pass...") }
                val (verifiedChunk, qaReport) = aiRepository.evaluateAndReviseIfNeeded(
                    originalText = targetChunk,
                    candidateOutput = rawAlt,
                    toolType = WritingToolType.PARAPHRASER,
                    style = style
                )
                val fullAlt = reassembleScopedResult(currentState.paraphraseScope, scopeUnits, targetIdx, verifiedChunk)
                val nextAlternatives = (currentState.paraphraseAlternatives + fullAlt).distinct()
                val newIdx = nextAlternatives.indexOf(fullAlt).coerceAtLeast(0)
                val elapsedMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(1L)
                val elapsedSec = ((elapsedMs / 10.0).toInt() / 100.0)

                val afterMetrics = if (currentState.autoVerifyNaturalness) {
                    aiRepository.quickPatternScore(verifiedChunk)
                } else null

                repository.recordToolRun(
                    uid = currentUserId,
                    existingDocumentId = currentState.activeDocumentId,
                    title = currentState.title,
                    toolType = WritingToolType.PARAPHRASER,
                    originalText = text,
                    improvedText = fullAlt,
                    wordCount = wordCount,
                    characterCount = text.length.toLong(),
                    sourceFormat = currentState.sourceFormat,
                    styleOption = "$style • Alt ${newIdx + 1}".take(80),
                    aiLikelihoodScore = afterMetrics?.aiLikelihoodScore ?: -1,
                    confidenceExplanation = afterMetrics?.summaryNote.orEmpty(),
                    highlightedPassages = afterMetrics?.remainingSignals.orEmpty(),
                    currentProfile = profile
                )

                _workspace.update {
                    it.copy(
                        outputText = fullAlt,
                        paraphraseAlternatives = nextAlternatives,
                        activeAlternativeIndex = newIdx,
                        afterPatternMetrics = afterMetrics ?: it.afterPatternMetrics,
                        qualityReport = qaReport.copy(processingTimeMs = elapsedMs),
                        isProcessing = false,
                        lastLatencySeconds = elapsedSec,
                        statusMessage = "Alternative version ${newIdx + 1} ready in ${elapsedSec}s."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Alternative paraphrase failed", e)
                _workspace.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to generate alternative paraphrase.",
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun refineOutputDeeper() {
        val currentState = _workspace.value
        val currentOutput = currentState.outputText.trim()
        val tool = currentState.selectedTool
        if (currentOutput.isBlank() || currentState.isProcessing) return
        if (tool != WritingToolType.HUMANIZER && tool != WritingToolType.PARAPHRASER) return

        val profile = (userProfileState.value as? UiState.Success)?.data
        val subscription = (subscriptionState.value as? UiState.Success)?.data
        val account = (userAccountState.value as? UiState.Success)?.data
        val isAdmin = isBootstrappedAdmin || account?.role == "admin"
        val wordCount = currentOutput.split(Regex("\\s+")).count { it.isNotBlank() }.toLong()

        if (!isAdmin && subscription != null) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val dailyUsed = if (profile?.lastUsageDate == today) profile.dailyWordsUsed else 0L
            if (dailyUsed + wordCount > subscription.dailyWordLimit) {
                _workspace.update {
                    it.copy(errorMessage = "Daily word limit reached ($dailyUsed / ${subscription.dailyWordLimit} words).")
                }
                return
            }
        }

        lastRequestTimestampMs = System.nanoTime() / 1_000_000L
        viewModelScope.launch {
            val startedAtNs = System.nanoTime()
            val signals = currentState.afterPatternMetrics?.remainingSignals.orEmpty()
            val style = currentState.selectedStyle
            val intensity = currentState.selectedIntensity
            _workspace.update {
                it.copy(
                    isProcessing = true,
                    isVerifyingScore = currentState.autoVerifyNaturalness,
                    errorMessage = null,
                    statusMessage = "Deep-refining output to remove residual mechanical patterns..."
                )
            }
            try {
                val rawRefined = if (tool == WritingToolType.HUMANIZER) {
                    aiRepository.humanizeText(
                        text = currentOutput,
                        style = style,
                        intensity = intensity,
                        targetedSignals = signals,
                        isDeepPass = true
                    ) { partial ->
                        _workspace.update { it.copy(outputText = partial) }
                    }
                } else {
                    aiRepository.paraphraseText(
                        text = currentOutput,
                        style = style,
                        intensity = intensity,
                        targetedSignals = signals,
                        isDeepPass = true
                    ) { partial ->
                        _workspace.update { it.copy(outputText = partial) }
                    }
                }

                _workspace.update { it.copy(statusMessage = "Running Quality Assurance verification...") }
                val (refined, qaReport) = aiRepository.evaluateAndReviseIfNeeded(
                    originalText = currentState.inputText.trim(),
                    candidateOutput = rawRefined,
                    toolType = tool,
                    style = style
                )

                val afterMetrics = if (currentState.autoVerifyNaturalness) {
                    _workspace.update { it.copy(statusMessage = "Re-checking linguistic pattern level...") }
                    aiRepository.quickPatternScore(refined)
                } else {
                    null
                }

                val saveRes = repository.recordToolRun(
                    uid = currentUserId,
                    existingDocumentId = currentState.activeDocumentId,
                    title = currentState.title,
                    toolType = tool,
                    originalText = currentState.inputText.trim(),
                    improvedText = refined,
                    wordCount = wordCount,
                    characterCount = currentState.inputText.length.toLong(),
                    sourceFormat = currentState.sourceFormat,
                    styleOption = "$style • Deep".take(80),
                    aiLikelihoodScore = afterMetrics?.aiLikelihoodScore ?: -1,
                    confidenceExplanation = afterMetrics?.summaryNote.orEmpty(),
                    highlightedPassages = afterMetrics?.remainingSignals.orEmpty(),
                    currentProfile = profile
                )

                val elapsedMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(1L)
                val elapsedSec = ((elapsedMs / 10.0).toInt() / 100.0)
                _workspace.update {
                    it.copy(
                        activeDocumentId = saveRes.getOrNull() ?: it.activeDocumentId,
                        outputText = refined,
                        isProcessing = false,
                        isVerifyingScore = false,
                        afterPatternMetrics = afterMetrics ?: it.afterPatternMetrics,
                        qualityReport = qaReport.copy(processingTimeMs = elapsedMs),
                        lastLatencySeconds = elapsedSec,
                        statusMessage = "Deep refinement complete in ${elapsedSec}s."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep refinement failed", e)
                val msg = e.localizedMessage ?: "Deep refinement failed."
                _workspace.update { it.copy(isProcessing = false, isVerifyingScore = false, errorMessage = msg, statusMessage = null) }
            }
        }
    }

    // --- History & Subscriptions ---

    fun deleteDocument(documentId: String) {
        viewModelScope.launch {
            val res = repository.deleteDocument(documentId)
            res.onSuccess {
                if (_workspace.value.activeDocumentId == documentId) {
                    _workspace.update { it.copy(activeDocumentId = null) }
                }
                _bannerMessage.value = "Document deleted."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to delete document."
            }
        }
    }

    fun requestUpgradeToPremium() {
        viewModelScope.launch {
            val res = repository.requestPremiumUpgrade(currentUserId, systemSettings.value)
            res.onSuccess { msg ->
                _bannerMessage.value = msg
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not submit upgrade request."
            }
        }
    }

    // --- Admin Actions ---

    fun adminUpdateUser(user: UserAccount, newRole: String, newStatus: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateUser(user.userId, user.email, newRole, newStatus)
            res.onSuccess {
                _bannerMessage.value = "Updated ${user.displayName} ($newRole / $newStatus)."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to update user."
            }
        }
    }

    fun adminUpdateSubscription(
        targetUserId: String,
        planTier: String,
        status: String,
        dailyLimit: Long,
        monthlyLimit: Long,
        maxDocs: Long,
        enabledTools: List<String>,
        durationDays: Long
    ) {
        viewModelScope.launch {
            val res = repository.adminUpdateSubscription(
                targetUserId, planTier, status, dailyLimit, monthlyLimit, maxDocs, enabledTools, durationDays
            )
            res.onSuccess {
                _bannerMessage.value = "Subscription updated to $planTier."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to update subscription."
            }
        }
    }

    fun adminUpdateTransactionStatus(txId: String, newStatus: String, notes: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateTransactionStatus(txId, newStatus, notes)
            res.onSuccess {
                _bannerMessage.value = "Transaction marked $newStatus."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to update transaction."
            }
        }
    }

    fun adminSaveSystemSettings(newSettings: SystemSettings) {
        viewModelScope.launch {
            val res = repository.adminSaveSystemSettings(newSettings)
            res.onSuccess {
                _bannerMessage.value = "System settings saved."
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to save system settings."
            }
        }
    }
}
