package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.DetectiveAiService
import com.example.data.LostFoundRepository
import com.example.data.MatchCaseStatus
import com.example.data.ReportType
import com.example.security.configureAppCheck
import com.example.ui.AlertsScreen
import com.example.ui.AuthScreen
import com.example.ui.CaseDetailScreen
import com.example.ui.MatchesScreen
import com.example.ui.ProfileScreen
import com.example.ui.RadarScreen
import com.example.ui.ReportComposerScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.LostFoundDetectiveTheme
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyMidnight
import com.example.viewmodel.DetectiveViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            LostFoundDetectiveTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot()
                }
            }
        }
    }
}

private enum class DetectiveTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    RADAR("Radar", Icons.Filled.Radar, Icons.Outlined.Radar, "nav_tab_radar"),
    MATCHES("Matches", Icons.Filled.CompareArrows, Icons.Outlined.CompareArrows, "nav_tab_matches"),
    ALERTS("Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_tab_alerts"),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_tab_profile")
}

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Campus Student"
        val email = user.email
        key(uid) {
            DetectiveAppShell(
                currentUserId = uid,
                userDisplayName = displayName,
                userEmail = email
            )
        }
    }
}

@Composable
private fun DetectiveAppShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DetectiveViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                DetectiveViewModel(
                    repository = LostFoundRepository(db),
                    aiService = DetectiveAiService(),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val campusReportsState by viewModel.campusReportsState.collectAsStateWithLifecycle()
    val matchCasesState by viewModel.matchCasesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val selectedCaseId by viewModel.selectedCaseId.collectAsStateWithLifecycle()
    val recoveryMessagesState by viewModel.recoveryMessagesState.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val lastVisionResult by viewModel.lastVisionResult.collectAsStateWithLifecycle()
    val matchScanState by viewModel.matchScanState.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val coordinatorState by viewModel.coordinatorState.collectAsStateWithLifecycle()
    val coordinatorAdvice by viewModel.coordinatorAdvice.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(DetectiveTab.RADAR) }
    var composerReportType by remember { mutableStateOf<ReportType?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    val activeMatchesCount = (matchCasesState as? UiState.Success)?.data
        .orEmpty()
        .count { it.status != MatchCaseStatus.DISMISSED.name && it.status != MatchCaseStatus.RECOVERED.name }

    val unreadAlertsCount = (notificationsState as? UiState.Success)?.data
        .orEmpty()
        .count { !it.seen }

    val selectedCase = (matchCasesState as? UiState.Success)?.data
        ?.firstOrNull { it.id == selectedCaseId }

    // Sub-screen 1: Report Composer
    val composingType = composerReportType
    if (composingType != null) {
        ReportComposerScreen(
            initialReportType = composingType,
            visionState = visionState,
            lastVisionResult = lastVisionResult,
            onAnalyzePhoto = { bmp, notes, type ->
                viewModel.analyzePhotoWithVisionAi(bmp, notes, type)
            },
            onSubmitReport = { type, title, desc, cat, color, secColor, marks, loc, zone, time, summary, tags, thumb ->
                viewModel.submitReportAndAutoScan(
                    reportType = type,
                    title = title,
                    description = desc,
                    category = cat,
                    primaryColor = color,
                    secondaryColors = secColor,
                    distinctiveMarks = marks,
                    campusLocation = loc,
                    buildingZone = zone,
                    eventTimeLabel = time,
                    aiVisualSummary = summary,
                    aiTags = tags,
                    thumbnailBase64 = thumb,
                    onSubmitted = {
                        viewModel.resetVisionAnalysis()
                        composerReportType = null
                    }
                )
            },
            onBack = {
                viewModel.resetVisionAnalysis()
                composerReportType = null
            }
        )
        return
    }

    // Sub-screen 2: Match Investigation & Coordinated Recovery Hub
    if (selectedCase != null) {
        CaseDetailScreen(
            matchCase = selectedCase,
            messagesState = recoveryMessagesState,
            verificationState = verificationState,
            coordinatorState = coordinatorState,
            coordinatorAdvice = coordinatorAdvice,
            currentUserId = currentUserId,
            onSubmitVerification = { answers ->
                viewModel.submitVerificationAnswers(selectedCase, answers)
            },
            onRequestAiPlan = { viewModel.requestAiHandoffPlan(selectedCase) },
            onShareAiPlan = { plan -> viewModel.shareAiPlanToThread(selectedCase, plan) },
            onScheduleHandoff = { spot, slot ->
                viewModel.scheduleSafeHandoff(selectedCase, spot, slot)
            },
            onSendMessage = { text -> viewModel.sendChatMessage(selectedCase, text) },
            onConfirmRecovered = { viewModel.confirmItemRecovered(selectedCase) },
            onDismissCase = { viewModel.dismissMatchCase(selectedCase) },
            onBack = { viewModel.selectCase(null) }
        )
        return
    }

    // Primary Adaptive Shell (NavigationBar on Compact, NavigationRail on Medium/Expanded)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = NavyAbyss,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = NavyMidnight) {
                        DetectiveTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val badgeCount = when (tab) {
                                DetectiveTab.MATCHES -> activeMatchesCount
                                DetectiveTab.ALERTS -> unreadAlertsCount
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    BadgedTabIcon(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        label = tab.label,
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = NavyMidnight,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        DetectiveTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val badgeCount = when (tab) {
                                DetectiveTab.MATCHES -> activeMatchesCount
                                DetectiveTab.ALERTS -> unreadAlertsCount
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    BadgedTabIcon(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        label = tab.label,
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        when (activeTab) {
                            DetectiveTab.RADAR -> RadarScreen(
                                reportsState = campusReportsState,
                                matchCasesState = matchCasesState,
                                matchScanState = matchScanState,
                                currentUserId = currentUserId,
                                userAlias = viewModel.userAlias,
                                onOpenComposer = { type ->
                                    viewModel.resetVisionAnalysis()
                                    composerReportType = type
                                },
                                onRunAiScan = { report -> viewModel.runAiMatchScan(report) },
                                onOpenMatchesTab = { activeTab = DetectiveTab.MATCHES },
                                onDismissScanBanner = { viewModel.resetMatchScanState() }
                            )

                            DetectiveTab.MATCHES -> MatchesScreen(
                                matchCasesState = matchCasesState,
                                onOpenCase = { matchCase -> viewModel.selectCase(matchCase.id) }
                            )

                            DetectiveTab.ALERTS -> AlertsScreen(
                                notificationsState = notificationsState,
                                onNotificationClick = { notif ->
                                    if (!notif.seen) viewModel.markNotificationRead(notif.id)
                                    val caseId = notif.relatedCaseId
                                    if (!caseId.isNullOrBlank()) {
                                        activeTab = DetectiveTab.MATCHES
                                        viewModel.selectCase(caseId)
                                    }
                                },
                                onMarkAllRead = { list -> viewModel.markAllNotificationsRead(list) }
                            )

                            DetectiveTab.PROFILE -> ProfileScreen(
                                userProfileState = userProfileState,
                                campusReportsState = campusReportsState,
                                currentUserId = currentUserId,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                onDeleteReport = { reportId -> viewModel.deleteOwnReport(reportId) },
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgedTabIcon(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = CyanElectric, contentColor = NavyAbyss) {
                    Text(text = if (badgeCount > 9) "9+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
