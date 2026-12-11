package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AIAnalysisResult
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.Subscription
import com.example.data.model.SystemSettings
import com.example.data.model.Transaction
import com.example.data.model.UsageRecord
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.example.data.model.WritingDocument
import com.example.data.model.WritingHistory
import com.example.data.model.WritingToolType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentDayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String? = null): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && (expectedUid == null || auth.currentUser?.uid == expectedUid)) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- Real-time Student & Global Streams ---

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        val path = "users/$uid"
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .logAndRethrow(OperationType.GET, path, uid)
            .collect { emit(it) }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "user_profiles/$uid"
        db.collection("user_profiles").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .logAndRethrow(OperationType.GET, path, uid)
            .collect { emit(it) }
    }

    fun observeSubscription(uid: String): Flow<Subscription?> = flow {
        val path = "subscriptions/$uid"
        db.collection("subscriptions").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .logAndRethrow(OperationType.GET, path, uid)
            .collect { emit(it) }
    }

    fun observeSystemSettings(): Flow<SystemSettings> = flow {
        val path = "system_settings/global"
        db.collection("system_settings").document("global")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: SystemSettings()
                } else {
                    SystemSettings()
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(SystemSettings())
            }
            .collect { emit(it) }
    }

    fun observeDocuments(uid: String): Flow<List<WritingDocument>> = flow {
        val path = "documents"
        db.collection("documents")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WritingDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, path, uid)
            .collect { emit(it) }
    }

    fun observeHistory(uid: String): Flow<List<WritingHistory>> = flow {
        val path = "writing_history"
        db.collection("writing_history")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WritingHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, path, uid)
            .collect { emit(it) }
    }

    fun observeAnalysisResults(uid: String): Flow<List<AIAnalysisResult>> = flow {
        val path = "ai_analysis_results"
        db.collection("ai_analysis_results")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AIAnalysisResult::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, path, uid)
            .collect { emit(it) }
    }

    fun observeTransactions(uid: String): Flow<List<Transaction>> = flow {
        val path = "transactions"
        db.collection("transactions")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Transaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, path, uid)
            .collect { emit(it) }
    }

    // --- Account & Onboarding Initialization ---

    suspend fun ensureAccountInitialized(
        uid: String,
        email: String,
        displayName: String,
        isBootstrappedAdmin: Boolean
    ): Result<Unit> {
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user changed." }

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val safeName = displayName.ifBlank { email.substringBefore("@").ifBlank { "Student" } }.take(120)
                val role = if (isBootstrappedAdmin) "admin" else "student"
                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to email.ifBlank { "unknown@humanwrite.ai" }.take(200),
                    "displayName" to safeName,
                    "role" to role,
                    "accountStatus" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(userPayload).await()
            }

            // Ensure default Free subscription exists
            val subRef = db.collection("subscriptions").document(uid)
            val subSnap = subRef.get().await()
            if (!subSnap.exists()) {
                val settingsSnap = try {
                    db.collection("system_settings").document("global").get().await()
                } catch (_: Exception) {
                    null
                }
                val settings = settingsSnap?.toObject(SystemSettings::class.java) ?: SystemSettings()
                val subPayload = mapOf(
                    "userId" to uid,
                    "planTier" to "FREE",
                    "status" to "ACTIVE",
                    "dailyWordLimit" to settings.freeDailyWordLimit,
                    "monthlyWordLimit" to settings.freeMonthlyWordLimit,
                    "maxDocuments" to settings.freeMaxDocuments,
                    "enabledTools" to settings.freeEnabledTools.take(6),
                    "durationDays" to 30L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                subRef.set(subPayload).await()
            }

            if (isBootstrappedAdmin) {
                val settingsRef = db.collection("system_settings").document("global")
                val settingsSnap = settingsRef.get().await()
                if (!settingsSnap.exists()) {
                    settingsRef.set(SystemSettings().toWriteMap(uid)).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveStudentProfile(
        uid: String,
        fullName: String,
        institution: String,
        academicLevel: String,
        bio: String,
        photoUrl: String?,
        existingProfile: UserProfile?
    ): Result<Unit> {
        val path = "user_profiles/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            val cleanName = fullName.trim().take(120).ifBlank { "Student" }
            val cleanInst = institution.trim().take(160)
            val cleanLevel = academicLevel.trim().take(80).ifBlank { "Undergraduate" }
            val cleanBio = bio.trim().take(400)
            val cleanPhoto = photoUrl?.trim()?.take(600)?.takeIf { it.isNotBlank() }

            val profileRef = db.collection("user_profiles").document(uid)
            if (existingProfile == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "institution" to cleanInst,
                    "academicLevel" to cleanLevel,
                    "bio" to cleanBio,
                    "photoUrl" to cleanPhoto,
                    "totalDocumentsProcessed" to 0L,
                    "totalWordsProcessed" to 0L,
                    "dailyWordsUsed" to 0L,
                    "monthlyWordsUsed" to 0L,
                    "lastUsageDate" to currentDayKey(),
                    "lastUsageMonth" to currentMonthKey(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                profileRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "institution" to cleanInst,
                    "academicLevel" to cleanLevel,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhoto != null) {
                    updates["photoUrl"] = cleanPhoto
                }
                profileRef.update(updates).await()
            }

            // Sync displayName on UserAccount
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Writing Document Persistence & Usage Tracking ---

    suspend fun recordToolRun(
        uid: String,
        existingDocumentId: String?,
        title: String,
        toolType: WritingToolType,
        originalText: String,
        improvedText: String,
        wordCount: Long,
        characterCount: Long,
        sourceFormat: DocumentSourceFormat,
        styleOption: String,
        aiLikelihoodScore: Int = -1,
        confidenceExplanation: String = "",
        highlightedPassages: List<String> = emptyList(),
        grammarIssuesCount: Int = 0,
        summaryText: String = "",
        currentProfile: UserProfile?
    ): Result<String> {
        var docPath = "documents"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }

            val safeTitle = title.trim().ifBlank { "${toolType.shortLabel} Draft" }.take(200)
            val safeOriginal = originalText.take(100000)
            val safeImproved = improvedText.take(120000)
            val safeStyle = styleOption.take(80)

            val docsCol = db.collection("documents")
            val docRef = if (!existingDocumentId.isNullOrBlank()) {
                docsCol.document(existingDocumentId)
            } else {
                docsCol.document()
            }
            docPath = docRef.path

            val isNewDoc = existingDocumentId.isNullOrBlank()
            if (isNewDoc) {
                val docPayload = mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "toolType" to toolType.name,
                    "originalText" to safeOriginal,
                    "improvedText" to safeImproved,
                    "wordCount" to wordCount.coerceIn(0L, 50000L),
                    "characterCount" to characterCount.coerceIn(0L, 120000L),
                    "sourceFormat" to sourceFormat.name,
                    "styleOption" to safeStyle,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(docPayload).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "toolType" to toolType.name,
                        "originalText" to safeOriginal,
                        "improvedText" to safeImproved,
                        "wordCount" to wordCount.coerceIn(0L, 50000L),
                        "characterCount" to characterCount.coerceIn(0L, 120000L),
                        "sourceFormat" to sourceFormat.name,
                        "styleOption" to safeStyle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val docId = docRef.id

            // History entry
            val historyRef = db.collection("writing_history").document()
            historyRef.set(
                mapOf(
                    "userId" to uid,
                    "documentId" to docId,
                    "toolType" to toolType.name,
                    "actionSummary" to "${toolType.displayName} ($safeStyle) • $safeTitle".take(300),
                    "wordsProcessed" to wordCount.coerceIn(0L, 50000L),
                    "styleUsed" to safeStyle,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Structured AI analysis result if relevant
            if (aiLikelihoodScore >= 0 || grammarIssuesCount > 0 || summaryText.isNotBlank() || confidenceExplanation.isNotBlank()) {
                val analysisRef = db.collection("ai_analysis_results").document()
                analysisRef.set(
                    mapOf(
                        "userId" to uid,
                        "documentId" to docId,
                        "toolType" to toolType.name,
                        "aiLikelihoodScore" to aiLikelihoodScore.coerceIn(-1, 100),
                        "confidenceExplanation" to confidenceExplanation.take(4000),
                        "highlightedPassages" to highlightedPassages.take(25).map { it.take(400) },
                        "grammarIssuesCount" to grammarIssuesCount.coerceIn(0, 500),
                        "summaryText" to summaryText.take(15000),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Usage record
            val usageRef = db.collection("usage_records").document()
            usageRef.set(
                mapOf(
                    "userId" to uid,
                    "toolType" to toolType.name,
                    "wordsUsed" to wordCount.coerceIn(0L, 50000L),
                    "documentsIncrement" to if (isNewDoc) 1L else 0L,
                    "status" to "SUCCESS",
                    "errorMessage" to "",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update cumulative & period profile usage
            if (currentProfile != null) {
                val today = currentDayKey()
                val thisMonth = currentMonthKey()
                val newDaily = if (currentProfile.lastUsageDate == today) {
                    currentProfile.dailyWordsUsed + wordCount
                } else {
                    wordCount
                }
                val newMonthly = if (currentProfile.lastUsageMonth == thisMonth) {
                    currentProfile.monthlyWordsUsed + wordCount
                } else {
                    wordCount
                }
                db.collection("user_profiles").document(uid).update(
                    mapOf(
                        "totalDocumentsProcessed" to (currentProfile.totalDocumentsProcessed + if (isNewDoc) 1L else 0L),
                        "totalWordsProcessed" to (currentProfile.totalWordsProcessed + wordCount),
                        "dailyWordsUsed" to newDaily,
                        "monthlyWordsUsed" to newMonthly,
                        "lastUsageDate" to today,
                        "lastUsageMonth" to thisMonth,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAiError(
        uid: String,
        toolType: WritingToolType,
        wordsAttempted: Long,
        errorMessage: String
    ) {
        try {
            val activeUid = auth.currentUser?.uid ?: return
            if (activeUid != uid) return
            db.collection("usage_records").document().set(
                mapOf(
                    "userId" to uid,
                    "toolType" to toolType.name,
                    "wordsUsed" to wordsAttempted.coerceIn(0L, 50000L),
                    "documentsIncrement" to 0L,
                    "status" to "ERROR",
                    "errorMessage" to errorMessage.take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "usage_records")
        }
    }

    suspend fun deleteDocument(documentId: String): Result<Unit> {
        val path = "documents/$documentId"
        return try {
            requireUserId()
            require(documentId.isNotBlank()) { "Document ID cannot be blank." }
            db.collection("documents").document(documentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun requestPremiumUpgrade(
        uid: String,
        settings: SystemSettings
    ): Result<String> {
        val path = "transactions"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            val txRef = db.collection("transactions").document()
            val note = if (settings.paymentsEnabled) {
                "Upgrade checkout initiated via ${settings.paymentGatewayLabel}"
            } else {
                "Payment gateway not configured yet. Admin approval required."
            }
            txRef.set(
                mapOf(
                    "userId" to uid,
                    "subscriptionId" to uid,
                    "planTier" to "PREMIUM",
                    "amountCents" to 1900L,
                    "currency" to "USD",
                    "paymentProvider" to settings.paymentGatewayLabel.ifBlank { "Payment Gateway Pending" }.take(60),
                    "status" to "PENDING_CONFIG",
                    "notes" to note.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(
                if (settings.paymentsEnabled) {
                    "Upgrade request logged. Complete checkout with your configured provider."
                } else {
                    "Payment processing is not active yet. Your upgrade request was logged for administrator review."
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Admin Management Streams & Operations ---

    fun observeAllUsers(): Flow<List<UserAccount>> = flow {
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, "users")
            .collect { emit(it) }
    }

    fun observeAllSubscriptions(): Flow<List<Subscription>> = flow {
        db.collection("subscriptions")
            .snapshots()
            .map { snap ->
                snap.toObjects(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logAndRethrow(OperationType.LIST, "subscriptions")
            .collect { emit(it) }
    }

    fun observeAllUsageRecords(): Flow<List<UsageRecord>> = flow {
        db.collection("usage_records")
            .snapshots()
            .map { snap ->
                snap.toObjects(UsageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, "usage_records")
            .collect { emit(it) }
    }

    fun observeAllTransactions(): Flow<List<Transaction>> = flow {
        db.collection("transactions")
            .snapshots()
            .map { snap ->
                snap.toObjects(Transaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(OperationType.LIST, "transactions")
            .collect { emit(it) }
    }

    suspend fun adminUpdateUser(
        targetUserId: String,
        email: String,
        role: String,
        accountStatus: String
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val adminUid = requireUserId()
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "role" to role,
                    "accountStatus" to accountStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val adminGrantRef = db.collection("admins").document(targetUserId)
            if (role == "admin") {
                adminGrantRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "email" to email.take(200),
                        "grantedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val snap = adminGrantRef.get().await()
                if (snap.exists()) {
                    adminGrantRef.delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSubscription(
        targetUserId: String,
        planTier: String,
        status: String,
        dailyWordLimit: Long,
        monthlyWordLimit: Long,
        maxDocuments: Long,
        enabledTools: List<String>,
        durationDays: Long
    ): Result<Unit> {
        val path = "subscriptions/$targetUserId"
        return try {
            requireUserId()
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, durationDays.toInt().coerceAtLeast(1)) }
            val expires = Timestamp(cal.time)
            val docRef = db.collection("subscriptions").document(targetUserId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "planTier" to planTier,
                        "status" to status,
                        "dailyWordLimit" to dailyWordLimit,
                        "monthlyWordLimit" to monthlyWordLimit,
                        "maxDocuments" to maxDocuments,
                        "enabledTools" to enabledTools.take(6),
                        "durationDays" to durationDays,
                        "expiresAt" to expires,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "planTier" to planTier,
                        "status" to status,
                        "dailyWordLimit" to dailyWordLimit,
                        "monthlyWordLimit" to monthlyWordLimit,
                        "maxDocuments" to maxDocuments,
                        "enabledTools" to enabledTools.take(6),
                        "durationDays" to durationDays,
                        "expiresAt" to expires,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateTransactionStatus(
        transactionId: String,
        status: String,
        notes: String
    ): Result<Unit> {
        val path = "transactions/$transactionId"
        return try {
            requireUserId()
            db.collection("transactions").document(transactionId).update(
                mapOf(
                    "status" to status,
                    "notes" to notes.take(500)
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveSystemSettings(settings: SystemSettings): Result<Unit> {
        val path = "system_settings/global"
        return try {
            val adminUid = requireUserId()
            val ref = db.collection("system_settings").document("global")
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(settings.toWriteMap(adminUid)).await()
            } else {
                ref.set(settings.toWriteMap(adminUid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
