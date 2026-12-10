package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiVisionAnalysis
import com.example.data.AlertType
import com.example.data.CampusReport
import com.example.data.DetectiveAiService
import com.example.data.ItemCategory
import com.example.data.LostFoundRepository
import com.example.data.MatchCase
import com.example.data.MatchCaseStatus
import com.example.data.RecoveryMessage
import com.example.data.ReportStatus
import com.example.data.ReportType
import com.example.data.UserNotification
import com.example.data.UserProfile
import com.example.data.VerificationVerdict
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

private const val TAG = "DetectiveViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val statusLabel: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetectiveViewModel(
    private val repository: LostFoundRepository,
    private val aiService: DetectiveAiService,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String?
) : ViewModel() {

    val userAlias: String = userDisplayName
        .trim()
        .split(" ")
        .firstOrNull()
        ?.take(30)
        ?.ifBlank { "Student" } ?: "Student"

    // --- Real-time Firestore StateFlows with Two-Tier Error Unwrapping ---

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val campusReportsState: StateFlow<UiState<List<CampusReport>>> =
        repository.observeCampusReports(currentUserId)
            .map<List<CampusReport>, UiState<List<CampusReport>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load campus reports"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val matchCasesState: StateFlow<UiState<List<MatchCase>>> =
        repository.observeMatchCases(currentUserId)
            .map<List<MatchCase>, UiState<List<MatchCase>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load match cases"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<UserNotification>>> =
        repository.observeNotifications(currentUserId)
            .map<List<UserNotification>, UiState<List<UserNotification>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load alerts"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _selectedCaseId = MutableStateFlow<String?>(null)
    val selectedCaseId: StateFlow<String?> = _selectedCaseId.asStateFlow()

    val recoveryMessagesState: StateFlow<UiState<List<RecoveryMessage>>> = _selectedCaseId
        .flatMapLatest { caseId ->
            if (caseId.isNullOrBlank()) {
                flowOf<UiState<List<RecoveryMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeRecoveryMessages(caseId, currentUserId)
                    .map<List<RecoveryMessage>, UiState<List<RecoveryMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsErr = unwrapFirestoreError(error)
                        if (fsErr == null && error is CancellationException) throw error
                        emit(UiState.Error((fsErr ?: error).message ?: "Failed to load recovery thread"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    // --- Interactive AI & Action States ---

    private val _visionState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val visionState: StateFlow<AiTaskState> = _visionState.asStateFlow()

    private val _lastVisionResult = MutableStateFlow<AiVisionAnalysis?>(null)
    val lastVisionResult: StateFlow<AiVisionAnalysis?> = _lastVisionResult.asStateFlow()

    private val _matchScanState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val matchScanState: StateFlow<AiTaskState> = _matchScanState.asStateFlow()

    private val _verificationState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val verificationState: StateFlow<AiTaskState> = _verificationState.asStateFlow()

    private val _coordinatorAdvice = MutableStateFlow("")
    val coordinatorAdvice: StateFlow<String> = _coordinatorAdvice.asStateFlow()

    private val _coordinatorState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val coordinatorState: StateFlow<AiTaskState> = _coordinatorState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName, userEmail)
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun selectCase(caseId: String?) {
        _selectedCaseId.value = caseId
        _verificationState.value = AiTaskState.Idle
        _coordinatorAdvice.value = ""
        _coordinatorState.value = AiTaskState.Idle
    }

    fun resetVisionAnalysis() {
        _visionState.value = AiTaskState.Idle
        _lastVisionResult.value = null
    }

    fun resetMatchScanState() {
        _matchScanState.value = AiTaskState.Idle
    }

    fun analyzePhotoWithVisionAi(
        bitmap: Bitmap?,
        userNotes: String,
        reportType: ReportType
    ) {
        viewModelScope.launch {
            _visionState.value = AiTaskState.Running("Vision Detective scanning item traits...")
            try {
                val analysis = aiService.analyzeItemPhoto(bitmap, userNotes, reportType)
                _lastVisionResult.value = analysis
                _visionState.value = AiTaskState.Success("AI extracted category, colors & forensic cues.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision AI timed out", e)
                _visionState.value = AiTaskState.Error("Vision scan timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision AI failed", e)
                _visionState.value = AiTaskState.Error(e.localizedMessage ?: "Vision AI analysis failed.")
            }
        }
    }

    fun submitReportAndAutoScan(
        reportType: ReportType,
        title: String,
        description: String,
        category: ItemCategory,
        primaryColor: String,
        secondaryColors: String,
        distinctiveMarks: String,
        campusLocation: String,
        buildingZone: String,
        eventTimeLabel: String,
        aiVisualSummary: String,
        aiTags: List<String>,
        thumbnailBase64: String?,
        onSubmitted: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.createReport(
                reporterAlias = userAlias,
                reportType = reportType,
                title = title,
                description = description,
                category = category,
                primaryColor = primaryColor,
                secondaryColors = secondaryColors.ifBlank { null },
                distinctiveMarks = distinctiveMarks.ifBlank { null },
                campusLocation = campusLocation,
                buildingZone = buildingZone,
                eventTimeLabel = eventTimeLabel,
                aiVisualSummary = aiVisualSummary.ifBlank { null },
                aiTags = aiTags,
                thumbnailBase64 = thumbnailBase64
            )

            result.fold(
                onSuccess = { newReportId ->
                    onSubmitted()
                    _bannerMessage.value = "${reportType.label} report posted. Running AI Match Scan..."
                    val createdReport = CampusReport(
                        id = newReportId,
                        reporterUid = currentUserId,
                        reporterAlias = userAlias,
                        reportType = reportType.name,
                        title = title.trim(),
                        description = description.trim(),
                        category = category.name,
                        primaryColor = primaryColor.trim(),
                        secondaryColors = secondaryColors.ifBlank { null },
                        distinctiveMarks = distinctiveMarks.ifBlank { null },
                        campusLocation = campusLocation.trim(),
                        buildingZone = buildingZone.trim(),
                        eventTimeLabel = eventTimeLabel.trim(),
                        aiVisualSummary = aiVisualSummary.ifBlank { null },
                        aiTags = aiTags,
                        thumbnailBase64 = thumbnailBase64,
                        status = ReportStatus.OPEN.name
                    )
                    runAiMatchScan(createdReport)
                },
                onFailure = { error ->
                    _bannerMessage.value = error.localizedMessage ?: "Could not submit report."
                }
            )
        }
    }

    fun runAiMatchScan(sourceReport: CampusReport) {
        viewModelScope.launch {
            val allReports = (campusReportsState.value as? UiState.Success)?.data.orEmpty()
            val oppositeType = if (ReportType.fromRaw(sourceReport.reportType) == ReportType.LOST) {
                ReportType.FOUND.name
            } else {
                ReportType.LOST.name
            }

            val candidates = allReports.filter {
                it.id != sourceReport.id &&
                    it.reportType == oppositeType &&
                    it.status != ReportStatus.RECOVERED.name
            }

            if (candidates.isEmpty()) {
                _matchScanState.value = AiTaskState.Success(
                    "No open ${oppositeType.lowercase()} items to compare yet. We'll match as soon as one arrives."
                )
                return@launch
            }

            _matchScanState.value = AiTaskState.Running(
                "AI Matchmaker analyzing ${candidates.size} ${oppositeType.lowercase()} campus report(s)..."
            )

            try {
                val existingCases = (matchCasesState.value as? UiState.Success)?.data.orEmpty()
                val matches = aiService.discoverMatches(sourceReport, candidates)
                if (matches.isEmpty()) {
                    _matchScanState.value = AiTaskState.Success(
                        "AI scan complete across ${candidates.size} items — no high-confidence match yet."
                    )
                    return@launch
                }

                var createdCount = 0
                var firstCreatedCaseId: String? = null
                val candidateById = candidates.associateBy { it.id }

                for (match in matches) {
                    val target = candidateById[match.candidateReportId] ?: continue
                    val lost = if (sourceReport.reportType == ReportType.LOST.name) sourceReport else target
                    val found = if (sourceReport.reportType == ReportType.FOUND.name) sourceReport else target

                    val alreadyExists = existingCases.any {
                        it.lostReportId == lost.id && it.foundReportId == found.id &&
                            it.status != MatchCaseStatus.DISMISSED.name
                    }
                    if (alreadyExists) continue

                    val createRes = repository.createMatchCase(lost, found, match)
                    createRes.onSuccess { caseId ->
                        createdCount++
                        if (firstCreatedCaseId == null) firstCreatedCaseId = caseId
                        if (sourceReport.reporterUid == currentUserId && sourceReport.status == ReportStatus.OPEN.name) {
                            repository.updateReportStatus(sourceReport.id, ReportStatus.MATCHED)
                        }
                        repository.createNotification(
                            title = "AI Match Found (${match.confidenceScore}% Confidence)",
                            body = "\"${lost.title}\" matches \"${found.title}\" near ${found.campusLocation}. Tap to verify ownership.",
                            alertType = AlertType.MATCH_FOUND,
                            relatedCaseId = caseId
                        )
                    }
                }

                if (createdCount > 0) {
                    _matchScanState.value = AiTaskState.Success(
                        "Detective discovered $createdCount potential match(es)! Check the Matches tab to verify ownership."
                    )
                    _bannerMessage.value = "$createdCount AI match case(s) created!"
                } else {
                    _matchScanState.value = AiTaskState.Success(
                        "Match already tracked in your active cases."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Matchmaker AI timed out", e)
                _matchScanState.value = AiTaskState.Error("AI match scan timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Matchmaker AI failed", e)
                _matchScanState.value = AiTaskState.Error(e.localizedMessage ?: "AI match scan failed.")
            }
        }
    }

    fun submitVerificationAnswers(matchCase: MatchCase, answers: List<String>) {
        viewModelScope.launch {
            if (answers.all { it.isBlank() }) {
                _verificationState.value = AiTaskState.Error("Please answer at least one verification question.")
                return@launch
            }
            _verificationState.value = AiTaskState.Running("AI Verification Judge evaluating ownership answers...")
            try {
                val reports = (campusReportsState.value as? UiState.Success)?.data.orEmpty()
                val lostReport = reports.firstOrNull { it.id == matchCase.lostReportId }
                val foundReport = reports.firstOrNull { it.id == matchCase.foundReportId }

                val judgment = aiService.judgeOwnership(lostReport, foundReport, matchCase, answers)
                val pinCode = if (judgment.verdict == VerificationVerdict.VERIFIED) {
                    "LFD-${Random.nextInt(100000, 999999)}"
                } else {
                    matchCase.handoffCode
                }

                val updateRes = repository.submitVerificationOutcome(
                    caseId = matchCase.id,
                    answers = answers,
                    judgment = judgment,
                    handoffCode = pinCode
                )

                updateRes.fold(
                    onSuccess = {
                        val notifTitle = when (judgment.verdict) {
                            VerificationVerdict.VERIFIED -> "Ownership Verified (${judgment.score}%)"
                            VerificationVerdict.NEEDS_REVIEW -> "Verification Needs Quick Check"
                            else -> "Ownership Check Did Not Pass"
                        }
                        repository.createNotification(
                            title = notifTitle,
                            body = if (judgment.verdict == VerificationVerdict.VERIFIED) {
                                "Handoff PIN $pinCode unlocked for \"${matchCase.lostItemTitle}\". Schedule a safe campus pickup!"
                            } else {
                                judgment.feedback
                            },
                            alertType = AlertType.VERIFICATION_UPDATE,
                            relatedCaseId = matchCase.id
                        )
                        _verificationState.value = AiTaskState.Success(
                            "${judgment.verdict.label} (${judgment.score}%): ${judgment.feedback}"
                        )
                    },
                    onFailure = { error ->
                        _verificationState.value = AiTaskState.Error(
                            error.localizedMessage ?: "Failed to save verification verdict."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Verification judge timed out", e)
                _verificationState.value = AiTaskState.Error("Verification timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verification judge failed", e)
                _verificationState.value = AiTaskState.Error(
                    e.localizedMessage ?: "AI ownership verification failed."
                )
            }
        }
    }

    fun requestAiHandoffPlan(matchCase: MatchCase) {
        viewModelScope.launch {
            _coordinatorAdvice.value = ""
            _coordinatorState.value = AiTaskState.Running("AI Recovery Coordinator drafting safe handoff plan...")
            try {
                var latest = ""
                aiService.streamRecoveryPlan(matchCase).collect { text ->
                    latest = text
                    _coordinatorAdvice.value = text
                }
                if (latest.isNotBlank()) {
                    _coordinatorState.value = AiTaskState.Success("Safe handoff brief ready.")
                } else {
                    _coordinatorState.value = AiTaskState.Error("Coordinator returned an empty brief.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Coordinator timed out", e)
                _coordinatorState.value = AiTaskState.Error("Recovery coordinator timed out. Retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coordinator failed", e)
                _coordinatorState.value = AiTaskState.Error(e.localizedMessage ?: "Could not generate handoff plan.")
            }
        }
    }

    fun shareAiPlanToThread(matchCase: MatchCase, planText: String) {
        if (planText.isBlank()) return
        viewModelScope.launch {
            repository.sendRecoveryMessage(
                caseId = matchCase.id,
                participantUids = matchCase.participantUids,
                senderAlias = "AI Recovery Coordinator",
                senderRole = "AI_AGENT",
                text = planText
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not post AI brief."
            }
        }
    }

    fun scheduleSafeHandoff(matchCase: MatchCase, location: String, timeSlot: String) {
        viewModelScope.launch {
            repository.scheduleHandoff(matchCase.id, location, timeSlot).fold(
                onSuccess = {
                    repository.sendRecoveryMessage(
                        caseId = matchCase.id,
                        participantUids = matchCase.participantUids,
                        senderAlias = userAlias,
                        senderRole = "STUDENT",
                        text = "Scheduled safe campus handoff at $location ($timeSlot). Recovery PIN: ${matchCase.handoffCode.ifBlank { "Pending" }}"
                    )
                    repository.createNotification(
                        title = "Handoff Scheduled",
                        body = "Meet at $location ($timeSlot) for \"${matchCase.lostItemTitle}\".",
                        alertType = AlertType.HANDOFF_UPDATE,
                        relatedCaseId = matchCase.id
                    )
                    _bannerMessage.value = "Safe handoff scheduled at $location!"
                },
                onFailure = { error ->
                    _bannerMessage.value = error.localizedMessage ?: "Could not schedule handoff."
                }
            )
        }
    }

    fun sendChatMessage(matchCase: MatchCase, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.sendRecoveryMessage(
                caseId = matchCase.id,
                participantUids = matchCase.participantUids,
                senderAlias = userAlias,
                senderRole = "STUDENT",
                text = text
            ).onFailure { error ->
                _bannerMessage.value = error.localizedMessage ?: "Could not send message."
            }
        }
    }

    fun confirmItemRecovered(matchCase: MatchCase) {
        viewModelScope.launch {
            repository.completeOrDismissCase(matchCase.id, MatchCaseStatus.RECOVERED).fold(
                onSuccess = {
                    val reports = (campusReportsState.value as? UiState.Success)?.data.orEmpty()
                    reports.firstOrNull { it.id == matchCase.lostReportId && it.reporterUid == currentUserId }
                        ?.let { repository.updateReportStatus(it.id, ReportStatus.RECOVERED) }
                    reports.firstOrNull { it.id == matchCase.foundReportId && it.reporterUid == currentUserId }
                        ?.let { repository.updateReportStatus(it.id, ReportStatus.RECOVERED) }

                    repository.createNotification(
                        title = "Item Successfully Recovered!",
                        body = "\"${matchCase.lostItemTitle}\" has been marked recovered and closed.",
                        alertType = AlertType.HANDOFF_UPDATE,
                        relatedCaseId = matchCase.id
                    )
                    _bannerMessage.value = "Recovery confirmed! Case closed."
                },
                onFailure = { error ->
                    _bannerMessage.value = error.localizedMessage ?: "Could not complete recovery."
                }
            )
        }
    }

    fun dismissMatchCase(matchCase: MatchCase) {
        viewModelScope.launch {
            repository.completeOrDismissCase(matchCase.id, MatchCaseStatus.DISMISSED).fold(
                onSuccess = {
                    _bannerMessage.value = "Match dismissed."
                    selectCase(null)
                },
                onFailure = { error ->
                    _bannerMessage.value = error.localizedMessage ?: "Could not dismiss match."
                }
            )
        }
    }

    fun deleteOwnReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteReport(reportId).fold(
                onSuccess = { _bannerMessage.value = "Report removed." },
                onFailure = { err -> _bannerMessage.value = err.localizedMessage ?: "Could not delete report." }
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationSeen(notificationId)
        }
    }

    fun markAllNotificationsRead(notifications: List<UserNotification>) {
        viewModelScope.launch {
            notifications.filter { !it.seen }.forEach { notif ->
                repository.markNotificationSeen(notif.id)
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
