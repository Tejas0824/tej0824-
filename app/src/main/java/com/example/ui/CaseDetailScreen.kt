package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MatchCase
import com.example.data.MatchCaseStatus
import com.example.data.RecoveryMessage
import com.example.data.VerificationVerdict
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralLost
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.UiState

private val SAFE_HANDOFF_SPOTS = listOf(
    "Campus Security Front Desk",
    "Main Library Info Counter",
    "Student Union Welcome Desk",
    "Engineering Hall Atrium"
)

private val HANDOFF_TIME_SLOTS = listOf(
    "Today, Next 30 mins",
    "Today, 4:00 PM - 5:00 PM",
    "Tomorrow, 10:00 AM",
    "Tomorrow, 1:30 PM"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CaseDetailScreen(
    matchCase: MatchCase,
    messagesState: UiState<List<RecoveryMessage>>,
    verificationState: AiTaskState,
    coordinatorState: AiTaskState,
    coordinatorAdvice: String,
    currentUserId: String,
    onSubmitVerification: (List<String>) -> Unit,
    onRequestAiPlan: () -> Unit,
    onShareAiPlan: (String) -> Unit,
    onScheduleHandoff: (String, String) -> Unit,
    onSendMessage: (String) -> Unit,
    onConfirmRecovered: () -> Unit,
    onDismissCase: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val status = MatchCaseStatus.fromRaw(matchCase.status)
    val verdict = VerificationVerdict.fromRaw(matchCase.verificationVerdict)
    val isTerminal = status == MatchCaseStatus.RECOVERED || status == MatchCaseStatus.DISMISSED

    val questions = matchCase.verificationQuestions.ifEmpty {
        listOf(
            "Describe a specific mark, scratch, or sticker on this item.",
            "Where and roughly when did you last see this item?"
        )
    }

    val answersState = remember(matchCase.id, questions.size) {
        mutableStateListOf<String>().apply {
            questions.forEachIndexed { idx, _ ->
                add(matchCase.verificationAnswers.getOrNull(idx).orEmpty())
            }
        }
    }

    var selectedSpot by remember(matchCase.id) {
        mutableStateOf(matchCase.handoffLocation.ifBlank { SAFE_HANDOFF_SPOTS.first() })
    }
    var selectedTime by remember(matchCase.id) {
        mutableStateOf(matchCase.handoffTimeSlot.ifBlank { HANDOFF_TIME_SLOTS.first() })
    }
    var chatDraft by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = NavyMidnight,
        unfocusedContainerColor = NavyMidnight,
        focusedBorderColor = CyanElectric,
        unfocusedBorderColor = NavyOutline
    )

    Scaffold(
        containerColor = NavyAbyss,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Case Investigation",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "ID: ${matchCase.id.take(10).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanElectric
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("case_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to matches"
                        )
                    }
                },
                actions = {
                    if (!isTerminal) {
                        TextButton(onClick = onDismissCase) {
                            Text("Not a Match", color = CoralLost)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyMidnight,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- STAGE 1: AI FORENSIC MATCH EVIDENCE ---
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NavySurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConfidenceScoreRing(score = matchCase.confidenceScore.toInt(), size = 64.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            MatchStatusPill(status)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Stage 1 • AI Match Evidence",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanElectric
                            )
                            Text(
                                text = "${matchCase.lostItemTitle} ↔ ${matchCase.foundItemTitle}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = matchCase.aiMatchReasoning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LocationCompareBox("LOST AT", matchCase.lostLocation, CoralLost, Modifier.weight(1f))
                        LocationCompareBox("FOUND AT", matchCase.foundLocation, EmeraldBright, Modifier.weight(1f))
                    }

                    if (matchCase.matchedAttributes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchCase.matchedAttributes.forEach { attr ->
                                Surface(
                                    color = CyanContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = attr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnCyanContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- STAGE 2: ZERO-TRUST OWNERSHIP VERIFICATION ---
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NavySurface,
                border = BorderStroke(
                    1.dp,
                    if (verdict == VerificationVerdict.VERIFIED) EmeraldBright.copy(alpha = 0.55f)
                    else NavyOutline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = if (verdict == VerificationVerdict.VERIFIED) EmeraldBright else CyanElectric,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Stage 2 • Ownership Verification Judge",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Answer the AI-generated ownership questions to unlock your recovery PIN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (matchCase.handoffCode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EmeraldContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, EmeraldBright),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = EmeraldBright,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "OWNERSHIP VERIFIED (${matchCase.verificationAiScore}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldBright
                                    )
                                    Text(
                                        text = "Recovery PIN: ${matchCase.handoffCode}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = OnEmeraldContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (matchCase.verificationAiFeedback.isNotBlank()) {
                                        Text(
                                            text = matchCase.verificationAiFeedback,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnEmeraldContainer.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }
                        }
                    } else if (matchCase.verificationAiFeedback.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, AmberAlert.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${verdict.label.uppercase()} • AI Score ${matchCase.verificationAiScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnAmberContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = matchCase.verificationAiFeedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnAmberContainer
                                )
                            }
                        }
                    }

                    questions.forEachIndexed { idx, question ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Q${idx + 1}. $question",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = answersState.getOrElse(idx) { "" },
                                onValueChange = { updated ->
                                    if (idx < answersState.size) answersState[idx] = updated
                                },
                                enabled = !isTerminal && verificationState !is AiTaskState.Running,
                                placeholder = { Text("Enter your answer...") },
                                singleLine = false,
                                maxLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verification_answer_$idx")
                            )
                        }
                    }

                    AiStatusBanner(state = verificationState)

                    if (!isTerminal) {
                        Button(
                            onClick = { onSubmitVerification(answersState.toList()) },
                            enabled = verificationState !is AiTaskState.Running,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanElectric,
                                contentColor = NavyAbyss
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_verification_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (verdict == VerificationVerdict.VERIFIED) {
                                    "Re-Verify Ownership Answers"
                                } else {
                                    "Verify Ownership with AI Judge"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // --- STAGE 3: COORDINATED RECOVERY & AI AGENT HUB ---
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NavySurface,
                border = BorderStroke(1.dp, IndigoSoft.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.EventAvailable,
                            contentDescription = null,
                            tint = IndigoSoft,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Stage 3 • Coordinated Safe Recovery Hub",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Use the AI Recovery Coordinator and live thread to schedule a safe handoff.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // AI Recovery Coordinator Streaming Advisor
                    OutlinedButton(
                        onClick = onRequestAiPlan,
                        enabled = coordinatorState !is AiTaskState.Running,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, IndigoSoft.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoSoft),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_recovery_plan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask AI Coordinator for Safe Handoff Plan")
                    }

                    AiStatusBanner(state = coordinatorState)

                    if (coordinatorAdvice.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IndigoContainer.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, IndigoSoft.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "AI RECOVERY COORDINATOR BRIEF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnIndigoContainer
                                )
                                Text(
                                    text = coordinatorAdvice,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OnIndigoContainer
                                )
                                if (!isTerminal) {
                                    TextButton(
                                        onClick = { onShareAiPlan(coordinatorAdvice) },
                                        contentPadding = ButtonDefaults.TextButtonContentPadding
                                    ) {
                                        Text("Post Brief to Recovery Thread", color = CyanElectric)
                                    }
                                }
                            }
                        }
                    }

                    // Safe Campus Meetup Picker
                    if (!isTerminal) {
                        Text(
                            text = "Select Safe Campus Meetup Point",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SAFE_HANDOFF_SPOTS.forEach { spot ->
                                FilterChip(
                                    selected = selectedSpot == spot,
                                    onClick = { selectedSpot = spot },
                                    label = { Text(spot, style = MaterialTheme.typography.bodySmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanContainer,
                                        selectedLabelColor = OnCyanContainer
                                    )
                                )
                            }
                        }

                        Text(
                            text = "Preferred Time Window",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HANDOFF_TIME_SLOTS.forEach { slot ->
                                FilterChip(
                                    selected = selectedTime == slot,
                                    onClick = { selectedTime = slot },
                                    label = { Text(slot, style = MaterialTheme.typography.bodySmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = IndigoContainer,
                                        selectedLabelColor = OnIndigoContainer
                                    )
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onScheduleHandoff(selectedSpot, selectedTime) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("schedule_handoff_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Schedule Handoff at Selected Spot")
                        }
                    } else if (matchCase.handoffLocation.isNotBlank()) {
                        Text(
                            text = "Handoff Point: ${matchCase.handoffLocation} (${matchCase.handoffTimeSlot})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldBright
                        )
                    }

                    // Live Recovery Chat Thread
                    Text(
                        text = "Live Recovery Coordination Thread",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
                    if (messages.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NavyMidnight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No coordination messages yet. Schedule a safe pickup or ask the AI Coordinator to start.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            messages.forEach { msg ->
                                val isAi = msg.senderRole == "AI_AGENT"
                                val isMine = msg.senderUid == currentUserId && !isAi
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        isAi -> IndigoContainer.copy(alpha = 0.7f)
                                        isMine -> CyanContainer.copy(alpha = 0.7f)
                                        else -> NavyMidnight
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isAi) IndigoSoft.copy(alpha = 0.5f) else NavyOutline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isAi) "AI RECOVERY COORDINATOR" else msg.senderAlias,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isAi) IndigoSoft else CyanElectric
                                            )
                                            Text(
                                                text = formatTimestampShort(msg.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isTerminal) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatDraft,
                                onValueChange = { chatDraft = it },
                                placeholder = { Text("Coordinate meetup details...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recovery_chat_input")
                            )
                            Surface(
                                shape = CircleShape,
                                color = CyanElectric,
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (chatDraft.isNotBlank()) {
                                            onSendMessage(chatDraft.trim())
                                            chatDraft = ""
                                        }
                                    },
                                    modifier = Modifier.testTag("send_chat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        tint = NavyAbyss
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = onConfirmRecovered,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldBright,
                                contentColor = NavyAbyss
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("confirm_recovered_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Confirm Item Recovered & Close Case",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (status == MatchCaseStatus.RECOVERED) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldBright,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Case Closed — Item Successfully Reunited!",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OnEmeraldContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LocationCompareBox(
    label: String,
    location: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = NavyMidnight,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = location,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
