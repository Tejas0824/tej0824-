package com.example.data

import android.content.Context
import com.example.R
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LostFoundRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // --- Real-time Streams (snapshots() + ESTIMATE + structured error logging) ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCampusReports(currentUserId: String): Flow<List<CampusReport>> = flow {
        require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
        val path = "campus_reports"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "CAMPUS")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CampusReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == currentUserId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchCases(userId: String): Flow<List<MatchCase>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "match_cases"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchCase::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotifications(userId: String): Flow<List<UserNotification>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId).collection("notifications")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRecoveryMessages(caseId: String, userId: String): Flow<List<RecoveryMessage>> = flow {
        require(caseId.isNotBlank() && userId.isNotBlank()) { "caseId and userId required" }
        val path = "match_cases/$caseId/messages"
        emitAll(
            db.collection("match_cases").document(caseId).collection("messages")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RecoveryMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- Authenticated Write Mutations (All return Result<T> & validate bounds) ---

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = displayName.trim().take(80).ifBlank { "Campus Student" }
            val safeEmail = email?.trim()?.take(160)?.takeIf { it.length >= 3 }
            if (!snap.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "campusAffiliation" to "Main Campus",
                    "reportsCount" to 0L,
                    "recoveriesCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createReport(
        reporterAlias: String,
        reportType: ReportType,
        title: String,
        description: String,
        category: ItemCategory,
        primaryColor: String,
        secondaryColors: String?,
        distinctiveMarks: String?,
        campusLocation: String,
        buildingZone: String,
        eventTimeLabel: String,
        aiVisualSummary: String?,
        aiTags: List<String>,
        thumbnailBase64: String?
    ): Result<String> {
        var docPath = "campus_reports"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().take(120)
            val safeDesc = description.trim().take(1500)
            val safeLocation = campusLocation.trim().take(140)
            require(safeTitle.length >= 2) { "Title must be at least 2 characters." }
            require(safeDesc.length >= 4) { "Description must be at least 4 characters." }
            require(safeLocation.length >= 2) { "Campus location must be at least 2 characters." }

            val docRef = db.collection("campus_reports").document()
            docPath = docRef.path

            val safeTags = aiTags.map { it.trim().take(40) }.filter { it.isNotBlank() }.take(10)
            val payload = mapOf<String, Any?>(
                "reporterUid" to uid,
                "reporterAlias" to reporterAlias.trim().take(60).ifBlank { "Student" },
                "reportType" to reportType.name,
                "title" to safeTitle,
                "description" to safeDesc,
                "category" to category.name,
                "primaryColor" to primaryColor.trim().take(50).ifBlank { "Unspecified" },
                "secondaryColors" to secondaryColors?.trim()?.take(80)?.ifBlank { null },
                "distinctiveMarks" to distinctiveMarks?.trim()?.take(500)?.ifBlank { null },
                "campusLocation" to safeLocation,
                "buildingZone" to buildingZone.trim().take(80).ifBlank { "Central Campus" },
                "eventTimeLabel" to eventTimeLabel.trim().take(80).ifBlank { "Just now" },
                "aiVisualSummary" to aiVisualSummary?.trim()?.take(1000)?.ifBlank { null },
                "aiTags" to safeTags,
                "thumbnailBase64" to thumbnailBase64?.takeIf { it.length <= 180_000 },
                "status" to ReportStatus.OPEN.name,
                "visibility" to "CAMPUS",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()

            // Increment user report count safely
            try {
                db.collection("users").document(uid).update(
                    mapOf(
                        "reportsCount" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                // Non-fatal counter update
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReportStatus(reportId: String, status: ReportStatus): Result<Unit> {
        val docPath = "campus_reports/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank()) { "reportId required" }
            db.collection("campus_reports").document(reportId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(reportId: String): Result<Unit> {
        val docPath = "campus_reports/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank()) { "reportId required" }
            db.collection("campus_reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createMatchCase(
        lostReport: CampusReport,
        foundReport: CampusReport,
        candidate: AiMatchCandidate
    ): Result<String> {
        var docPath = "match_cases"
        return try {
            val uid = requireUserId()
            val participants = listOf(uid, lostReport.reporterUid, foundReport.reporterUid)
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)
            val docRef = db.collection("match_cases").document()
            docPath = docRef.path

            val payload = mapOf<String, Any>(
                "createdByUid" to uid,
                "participantUids" to participants,
                "lostReportId" to lostReport.id,
                "foundReportId" to foundReport.id,
                "lostItemTitle" to lostReport.title.take(120).ifBlank { "Lost Item" },
                "foundItemTitle" to foundReport.title.take(120).ifBlank { "Found Item" },
                "lostLocation" to lostReport.campusLocation.take(140).ifBlank { "Campus" },
                "foundLocation" to foundReport.campusLocation.take(140).ifBlank { "Campus" },
                "category" to ItemCategory.fromRaw(lostReport.category).name,
                "confidenceScore" to candidate.confidenceScore.coerceIn(0, 100).toLong(),
                "aiMatchReasoning" to candidate.reasoning.take(1200).ifBlank { "AI detected match." },
                "matchedAttributes" to candidate.matchedAttributes.take(10),
                "verificationQuestions" to candidate.verificationQuestions.take(5),
                "verificationAnswers" to emptyList<String>(),
                "verificationVerdict" to VerificationVerdict.PENDING.name,
                "verificationAiScore" to 0L,
                "verificationAiFeedback" to "",
                "status" to MatchCaseStatus.POTENTIAL_MATCH.name,
                "handoffLocation" to "",
                "handoffTimeSlot" to "",
                "handoffCode" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitVerificationOutcome(
        caseId: String,
        answers: List<String>,
        judgment: AiVerificationJudgment,
        handoffCode: String
    ): Result<Unit> {
        val docPath = "match_cases/$caseId"
        return try {
            requireUserId()
            require(caseId.isNotBlank()) { "caseId required" }
            val nextStatus = if (judgment.verdict == VerificationVerdict.VERIFIED) {
                MatchCaseStatus.VERIFIED_OWNERSHIP.name
            } else {
                MatchCaseStatus.VERIFICATION_PENDING.name
            }
            db.collection("match_cases").document(caseId).update(
                mapOf(
                    "verificationAnswers" to answers.take(5).map { it.trim().take(240) },
                    "verificationVerdict" to judgment.verdict.name,
                    "verificationAiScore" to judgment.score.coerceIn(0, 100).toLong(),
                    "verificationAiFeedback" to judgment.feedback.take(1200),
                    "status" to nextStatus,
                    "handoffCode" to handoffCode.take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun scheduleHandoff(
        caseId: String,
        location: String,
        timeSlot: String
    ): Result<Unit> {
        val docPath = "match_cases/$caseId"
        return try {
            requireUserId()
            require(caseId.isNotBlank()) { "caseId required" }
            require(location.trim().isNotEmpty()) { "Handoff location required" }
            db.collection("match_cases").document(caseId).update(
                mapOf(
                    "handoffLocation" to location.trim().take(200),
                    "handoffTimeSlot" to timeSlot.trim().take(100),
                    "status" to MatchCaseStatus.HANDOFF_SCHEDULED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeOrDismissCase(
        caseId: String,
        terminalStatus: MatchCaseStatus
    ): Result<Unit> {
        val docPath = "match_cases/$caseId"
        return try {
            val uid = requireUserId()
            require(terminalStatus == MatchCaseStatus.RECOVERED || terminalStatus == MatchCaseStatus.DISMISSED)
            db.collection("match_cases").document(caseId).update(
                mapOf(
                    "status" to terminalStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (terminalStatus == MatchCaseStatus.RECOVERED) {
                try {
                    db.collection("users").document(uid).update(
                        mapOf(
                            "recoveriesCount" to FieldValue.increment(1),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                    // Non-fatal counter update
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendRecoveryMessage(
        caseId: String,
        participantUids: List<String>,
        senderAlias: String,
        senderRole: String,
        text: String
    ): Result<Unit> {
        var docPath = "match_cases/$caseId/messages"
        return try {
            val uid = requireUserId()
            val safeText = text.trim().take(1200)
            require(safeText.isNotEmpty()) { "Message text cannot be empty." }
            val docRef = db.collection("match_cases").document(caseId)
                .collection("messages").document()
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "senderUid" to uid,
                "senderAlias" to senderAlias.trim().take(60).ifBlank { "Student" },
                "senderRole" to if (senderRole == "AI_AGENT") "AI_AGENT" else "STUDENT",
                "participantUids" to participantUids.distinct().take(2),
                "text" to safeText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createNotification(
        title: String,
        body: String,
        alertType: AlertType,
        relatedCaseId: String? = null
    ): Result<Unit> {
        var docPath = "users/unknown/notifications"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("notifications").document()
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to title.trim().take(120).ifBlank { "Alert" },
                "body" to body.trim().take(500).ifBlank { "New update in Lost & Found Detective." },
                "alertType" to alertType.name,
                "relatedCaseId" to relatedCaseId?.trim()?.take(128)?.ifBlank { null },
                "seen" to false,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationSeen(notificationId: String): Result<Unit> {
        var docPath = "users/unknown/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/notifications/$notificationId"
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update(mapOf("seen" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
