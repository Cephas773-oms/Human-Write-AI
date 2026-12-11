package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DocumentProcessor
import com.example.data.model.AIAnalysisResult
import com.example.data.model.AcademicImprovementReport
import com.example.data.model.AiAnalysisReport
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.GrammarReport
import com.example.data.model.QuickPatternMetrics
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

data class WorkspaceUiState(
    val activeDocumentId: String? = null,
    val title: String = "Untitled Academic Draft",
    val inputText: String = "",
    val outputText: String = "",
    val sourceFormat: DocumentSourceFormat = DocumentSourceFormat.TEXT,
    val selectedTool: WritingToolType = WritingToolType.HUMANIZER,
    val selectedStyle: String = WritingToolType.HUMANIZER.styleOptions.first(),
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
                undoStack = updatedUndo,
                redoStack = emptyList(),
                errorMessage = null,
                statusMessage = null,
                beforePatternMetrics = null,
                afterPatternMetrics = null,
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
        val style = doc.styleOption.takeIf { it in tool.styleOptions } ?: tool.styleOptions.first()
        _workspace.update {
            WorkspaceUiState(
                activeDocumentId = doc.id,
                title = doc.title,
                inputText = doc.originalText,
                outputText = doc.improvedText,
                sourceFormat = DocumentSourceFormat.fromRaw(doc.sourceFormat),
                selectedTool = tool,
                selectedStyle = style,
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

    fun runActiveTool() {
        val currentState = _workspace.value
        val text = currentState.inputText.trim()
        val settings = systemSettings.value
        val account = (userAccountState.value as? UiState.Success)?.data
        val profile = (userProfileState.value as? UiState.Success)?.data
        val subscription = (subscriptionState.value as? UiState.Success)?.data
        val docsList = (documentsState.value as? UiState.Success)?.data.orEmpty()

        // 1. Account status & validation checks
        if (account?.accountStatus == "suspended") {
            _workspace.update { it.copy(errorMessage = "Your account is suspended. Contact an administrator.") }
            return
        }
        if (text.isBlank()) {
            _workspace.update { it.copy(errorMessage = "Enter or upload text before running ${currentState.selectedTool.displayName}.") }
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

        viewModelScope.launch {
            val startedAtMs = System.currentTimeMillis()
            val shouldVerify = currentState.autoVerifyNaturalness &&
                (tool == WritingToolType.HUMANIZER || tool == WritingToolType.PARAPHRASER)

            _workspace.update {
                it.copy(
                    isProcessing = true,
                    isVerifyingScore = shouldVerify,
                    errorMessage = null,
                    statusMessage = "Running ${tool.displayName}...",
                    outputText = "",
                    beforePatternMetrics = null,
                    afterPatternMetrics = null,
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

                when (tool) {
                    WritingToolType.HUMANIZER, WritingToolType.PARAPHRASER -> {
                        coroutineScope {
                            val beforeDeferred = if (shouldVerify) {
                                async { aiRepository.quickPatternScore(text) }
                            } else null

                            finalOutput = if (tool == WritingToolType.HUMANIZER) {
                                aiRepository.humanizeText(text, style) { partial ->
                                    _workspace.update { it.copy(outputText = partial) }
                                }
                            } else {
                                aiRepository.paraphraseText(text, style) { partial ->
                                    _workspace.update { it.copy(outputText = partial) }
                                }
                            }

                            if (shouldVerify) {
                                _workspace.update {
                                    it.copy(statusMessage = "Verifying naturalness & AI-pattern drop...")
                                }
                                beforeMetrics = beforeDeferred?.await()
                                afterMetrics = aiRepository.quickPatternScore(finalOutput)
                                _workspace.update {
                                    it.copy(
                                        beforePatternMetrics = beforeMetrics,
                                        afterPatternMetrics = afterMetrics
                                    )
                                }
                            }

                            // Optional 2-pass Deep Polish when enabled and residual score > 12%
                            if (currentState.autoDeepPolish &&
                                (afterMetrics == null || afterMetrics!!.aiLikelihoodScore > 12)
                            ) {
                                val currentScoreLabel = afterMetrics?.aiLikelihoodScore?.let { "$it%" } ?: "initial pass"
                                _workspace.update {
                                    it.copy(statusMessage = "Running Deep Polish pass (from $currentScoreLabel)...")
                                }
                                finalOutput = if (tool == WritingToolType.HUMANIZER) {
                                    aiRepository.humanizeText(
                                        text = finalOutput,
                                        style = style,
                                        targetedSignals = afterMetrics?.remainingSignals.orEmpty(),
                                        isDeepPass = true
                                    ) { partial ->
                                        _workspace.update { it.copy(outputText = partial) }
                                    }
                                } else {
                                    aiRepository.paraphraseText(
                                        text = finalOutput,
                                        style = style,
                                        targetedSignals = afterMetrics?.remainingSignals.orEmpty(),
                                        isDeepPass = true
                                    ) { partial ->
                                        _workspace.update { it.copy(outputText = partial) }
                                    }
                                }
                                if (shouldVerify) {
                                    afterMetrics = aiRepository.quickPatternScore(finalOutput)
                                }
                            }
                        }
                        if (afterMetrics != null) {
                            aiScore = afterMetrics!!.aiLikelihoodScore
                            confidenceExp = afterMetrics!!.summaryNote
                            passages = afterMetrics!!.remainingSignals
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
                        grammarCount = report.issues.size
                        summarySnippet = report.overallSummary
                        finalOutput = report.correctedText
                        _workspace.update { it.copy(grammarReport = report, outputText = finalOutput) }
                    }

                    WritingToolType.ACADEMIC -> {
                        val report = aiRepository.improveAcademicWriting(text, style)
                        summarySnippet = report.citationPreservationNote
                        finalOutput = report.improvedText
                        _workspace.update { it.copy(academicReport = report, outputText = finalOutput) }
                    }

                    WritingToolType.SUMMARIZER -> {
                        val report = aiRepository.summarizeText(text, style)
                        summarySnippet = report.summaryText
                        finalOutput = buildString {
                            appendLine(report.summaryText)
                            if (report.keyArguments.isNotEmpty()) {
                                appendLine()
                                appendLine("Key Arguments:")
                                report.keyArguments.forEach { arg -> appendLine("• $arg") }
                            }
                        }.trim()
                        _workspace.update { it.copy(summaryReport = report, outputText = finalOutput) }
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
                    styleOption = style,
                    aiLikelihoodScore = aiScore,
                    confidenceExplanation = confidenceExp,
                    highlightedPassages = passages,
                    grammarIssuesCount = grammarCount,
                    summaryText = summarySnippet,
                    currentProfile = profile
                )

                val savedId = saveRes.getOrNull()
                val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 100.0).toInt() / 10.0
                _workspace.update {
                    it.copy(
                        activeDocumentId = savedId ?: it.activeDocumentId,
                        outputText = finalOutput,
                        isProcessing = false,
                        isVerifyingScore = false,
                        beforePatternMetrics = beforeMetrics ?: it.beforePatternMetrics,
                        afterPatternMetrics = afterMetrics ?: it.afterPatternMetrics,
                        lastLatencySeconds = elapsedSec,
                        statusMessage = if (saveRes.isSuccess) {
                            "${tool.displayName} complete in ${elapsedSec}s & saved to History."
                        } else {
                            "${tool.displayName} complete in ${elapsedSec}s (cloud sync warning: ${saveRes.exceptionOrNull()?.localizedMessage})."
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

        viewModelScope.launch {
            val startedAtMs = System.currentTimeMillis()
            val signals = currentState.afterPatternMetrics?.remainingSignals.orEmpty()
            val style = currentState.selectedStyle
            _workspace.update {
                it.copy(
                    isProcessing = true,
                    isVerifyingScore = currentState.autoVerifyNaturalness,
                    errorMessage = null,
                    statusMessage = "Deep-refining output to remove residual AI patterns..."
                )
            }
            try {
                val refined = if (tool == WritingToolType.HUMANIZER) {
                    aiRepository.humanizeText(
                        text = currentOutput,
                        style = style,
                        targetedSignals = signals,
                        isDeepPass = true
                    ) { partial ->
                        _workspace.update { it.copy(outputText = partial) }
                    }
                } else {
                    aiRepository.paraphraseText(
                        text = currentOutput,
                        style = style,
                        targetedSignals = signals,
                        isDeepPass = true
                    ) { partial ->
                        _workspace.update { it.copy(outputText = partial) }
                    }
                }

                val afterMetrics = if (currentState.autoVerifyNaturalness) {
                    _workspace.update { it.copy(statusMessage = "Re-checking AI-pattern level...") }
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
                    styleOption = "$style (Deep)",
                    aiLikelihoodScore = afterMetrics?.aiLikelihoodScore ?: -1,
                    confidenceExplanation = afterMetrics?.summaryNote.orEmpty(),
                    highlightedPassages = afterMetrics?.remainingSignals.orEmpty(),
                    currentProfile = profile
                )

                val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 100.0).toInt() / 10.0
                _workspace.update {
                    it.copy(
                        activeDocumentId = saveRes.getOrNull() ?: it.activeDocumentId,
                        outputText = refined,
                        isProcessing = false,
                        isVerifyingScore = false,
                        afterPatternMetrics = afterMetrics ?: it.afterPatternMetrics,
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
