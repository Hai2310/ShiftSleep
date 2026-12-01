package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiRosterScanner
import com.example.data.ShiftNotificationHelper
import com.example.data.ShiftSleepRepository
import com.example.data.authStateFlow
import com.example.data.configureAppCheck
import com.example.ui.PendingOnboardingImport
import com.example.ui.ShiftSleepViewModel
import com.example.ui.screens.BuddiesScreen
import com.example.ui.screens.DaySleepScreen
import com.example.ui.screens.DrowsySafetyScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NapScreen
import com.example.ui.screens.OnboardingAuthScreen
import com.example.ui.screens.PaywallScreen
import com.example.ui.screens.RecoveryScreen
import com.example.ui.screens.RosterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftSleepTheme
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            ShiftSleepTheme {
                ShiftSleepRoot()
            }
        }
    }
}

private enum class MainTab(
    val route: String,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
) {
    TODAY("today", "Today", Icons.Filled.Today, Icons.Outlined.Today),
    ROSTER("roster", "Roster", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    NAP("nap", "Nap", Icons.Filled.Bedtime, Icons.Outlined.Bedtime),
    RECOVERY("recovery", "Flip", Icons.Filled.BatteryChargingFull, Icons.Outlined.BatteryChargingFull),
    LIBRARY("library", "Audio", Icons.Filled.Headphones, Icons.Outlined.Headphones)
}

private enum class OverlayPage { NONE, BUDDIES, SETTINGS }

@Composable
private fun ShiftSleepRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var pendingOnboarding by remember { mutableStateOf<PendingOnboardingImport?>(null) }

    val user = currentUser
    if (user == null) {
        // Unauthenticated: 4-step Roster-First Onboarding (in-memory Aha preview) + Google Sign-In
        // Zero Firestore queries or listeners attach here!
        OnboardingAuthScreen(
            onAuthenticatedWithImport = { pending ->
                pendingOnboarding = pending
            }
        )
    } else {
        // Authenticated: key composition and ViewModel strictly by uid
        key(user.uid) {
            AuthenticatedShiftSleepApp(
                currentUserId = user.uid,
                pendingImport = pendingOnboarding,
                onImportConsumed = { pendingOnboarding = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedShiftSleepApp(
    currentUserId: String,
    pendingImport: PendingOnboardingImport?,
    onImportConsumed: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: ShiftSleepViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShiftSleepViewModel(
                    repository = ShiftSleepRepository(db),
                    aiScanner = AiRosterScanner(),
                    currentUserId = currentUserId,
                    pendingImport = pendingImport
                )
            }
        }
    )

    LaunchedEffect(Unit) {
        ShiftNotificationHelper.ensureChannels(context)
        if (pendingImport != null) onImportConsumed()
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val napState by viewModel.napState.collectAsStateWithLifecycle()
    val daySleepState by viewModel.daySleepState.collectAsStateWithLifecycle()
    val scanState by viewModel.rosterScanState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.TODAY) }
    var overlayPage by remember { mutableStateOf(OverlayPage.NONE) }
    var showDaySleepMode by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Proper Android system Back handling for sub-screens and non-Home tabs
    BackHandler(enabled = !showDaySleepMode && !uiState.showPaywall && !uiState.showDrowsyGuardrail && (overlayPage != OverlayPage.NONE || currentTab != MainTab.TODAY)) {
        if (overlayPage != OverlayPage.NONE) {
            overlayPage = OverlayPage.NONE
        } else {
            currentTab = MainTab.TODAY
        }
    }

    // 1. HIGHEST PRIORITY: Drowsy Driving Safety Guardrail (zero ads, zero paywall, zero share)
    if (uiState.showDrowsyGuardrail) {
        DrowsySafetyScreen(
            onStart20MinCarRest = {
                viewModel.dismissDrowsyGuardrail()
                viewModel.selectNapDuration(20)
                viewModel.startPreShiftNap(playSound = false)
                showDaySleepMode = false
                overlayPage = OverlayPage.NONE
                currentTab = MainTab.NAP
            },
            onConfirmSafeAcknowledge = {
                viewModel.dismissDrowsyGuardrail()
            }
        )
        return
    }

    // 2. Full-Screen Transparent 7-Day Trial Paywall
    if (uiState.showPaywall) {
        PaywallScreen(
            variant = uiState.profile.paywallVariant,
            onStartTrial = { plan -> viewModel.startProTrial(plan) },
            onRestorePurchases = { viewModel.restorePurchases() },
            onClose = { viewModel.dismissPaywall() }
        )
        return
    }

    // 3. Full-Screen OLED True-Black Day Sleep Mode
    if (showDaySleepMode) {
        ShiftSleepTheme(oledMode = true) {
            DaySleepScreen(
                state = uiState,
                daySleepState = daySleepState,
                soundEngine = viewModel.soundEngine,
                onToggleChecklist = viewModel::toggleChecklistItem,
                onStartDaySleep = viewModel::startDaySleepMode,
                onEndDaySleep = { rating, drowsy ->
                    viewModel.endDaySleepMode(rating, drowsy)
                    showDaySleepMode = false
                },
                onBack = { showDaySleepMode = false }
            )
        }
        return
    }

    // 4. Main ShiftSleep Scaffold (Edge-to-edge notch-safe topBar + M3 5-tab NavigationBar)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = NightSlate,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = NightSlate) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (overlayPage != OverlayPage.NONE) {
                            IconButton(
                                onClick = { overlayPage = OverlayPage.NONE },
                                modifier = Modifier.testTag("top_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(SleepIce.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bedtime,
                                    contentDescription = "ShiftSleep",
                                    tint = SleepIce,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (overlayPage) {
                                    OverlayPage.SETTINGS -> "Settings"
                                    OverlayPage.BUDDIES -> "Shift Buddies"
                                    OverlayPage.NONE -> "ShiftSleep"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = uiState.profile.role,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }

                        // Shift Buddies / Crew Quick Pill
                        Surface(
                            onClick = {
                                overlayPage = if (overlayPage == OverlayPage.BUDDIES) OverlayPage.NONE else OverlayPage.BUDDIES
                            },
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("nav_tab_buddies"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (overlayPage == OverlayPage.BUDDIES) SleepTeal.copy(alpha = 0.2f) else CardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (overlayPage == OverlayPage.BUDDIES) SleepTeal else BorderHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = "Shift Buddies Crew",
                                    tint = if (overlayPage == OverlayPage.BUDDIES) SleepTeal else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (uiState.buddyGroups.isNotEmpty()) "Crew (${uiState.buddyGroups.size})" else "Crew",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (overlayPage == OverlayPage.BUDDIES) SleepTeal else TextPrimary
                                )
                            }
                        }

                        Spacer(Modifier.width(4.dp))

                        IconButton(
                            onClick = {
                                overlayPage = if (overlayPage == OverlayPage.SETTINGS) OverlayPage.NONE else OverlayPage.SETTINGS
                            },
                            modifier = Modifier.testTag("top_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = if (overlayPage == OverlayPage.SETTINGS) SleepIce else TextSecondary
                            )
                        }
                    }
                    HorizontalDivider(color = BorderHairline.copy(alpha = 0.65f))
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = BorderHairline.copy(alpha = 0.65f))
                NavigationBar(
                    containerColor = CardSurface,
                    contentColor = TextPrimary,
                    tonalElevation = 0.dp
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = overlayPage == OverlayPage.NONE && currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                overlayPage = OverlayPage.NONE
                                currentTab = tab
                            },
                            modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NightSlate,
                                selectedTextColor = SleepIce,
                                indicatorColor = SleepIce,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NightSlate)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                if (uiState.loading && uiState.shifts.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = SleepIce)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Syncing your shift roster...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    val activeKey = if (overlayPage != OverlayPage.NONE) overlayPage.name else currentTab.route
                    Crossfade(
                        targetState = activeKey,
                        animationSpec = tween(durationMillis = 180),
                        label = "main_nav_crossfade"
                    ) { key ->
                        when (key) {
                            OverlayPage.SETTINGS.name -> SettingsScreen(
                                state = uiState,
                                onUpdateSetting = viewModel::updateSetting,
                                onOpenPaywall = viewModel::openPaywall,
                                onRestorePurchases = viewModel::restorePurchases,
                                onExportJson = { viewModel.exportJson() },
                                onDeleteAccount = { viewModel.deleteAccount {} }
                            )

                            OverlayPage.BUDDIES.name -> BuddiesScreen(
                                state = uiState,
                                onCreateGroup = viewModel::createBuddyGroup,
                                onJoinGroup = viewModel::joinBuddyGroup,
                                onCheckInStreak = viewModel::checkInBuddyStreak,
                                onClaimReferralReward = viewModel::claimColleagueReferralReward
                            )

                            MainTab.TODAY.route -> HomeScreen(
                                state = uiState,
                                onOpenDaySleep = { showDaySleepMode = true },
                                onOpenPreShiftNap = { currentTab = MainTab.NAP },
                                onOpenRecovery = { currentTab = MainTab.RECOVERY },
                                onOpenRoster = { currentTab = MainTab.ROSTER },
                                onOpenPaywall = viewModel::openPaywall
                            )

                            MainTab.ROSTER.route -> RosterScreen(
                                state = uiState,
                                scanState = scanState,
                                onScanPhotoBitmap = viewModel::scanRosterPhoto,
                                onParsePastedText = viewModel::parsePastedRoster,
                                onConfirmScanned = {
                                    viewModel.confirmScannedRoster { summary ->
                                        ShiftNotificationHelper.notifyRosterRotated(context, summary)
                                    }
                                },
                                onDismissScanned = viewModel::dismissScannedRoster,
                                onApplyTemplate = { template ->
                                    viewModel.applyTemplate(template) { summary ->
                                        ShiftNotificationHelper.notifyRosterRotated(context, summary)
                                    }
                                },
                                onSaveSingleShift = viewModel::saveSingleShift,
                                onDeleteShift = viewModel::deleteSingleShift
                            )

                            MainTab.NAP.route -> NapScreen(
                                state = uiState,
                                napState = napState,
                                soundEngine = viewModel.soundEngine,
                                onSelectDuration = viewModel::selectNapDuration,
                                onSelectSound = viewModel::selectNapSound,
                                onStartNap = viewModel::startPreShiftNap,
                                onFinishNapEarly = viewModel::finishNapEarly,
                                onSubmitAlertness = { rating ->
                                    viewModel.submitNapAlertness(rating)
                                }
                            )

                            MainTab.RECOVERY.route -> RecoveryScreen(
                                state = uiState,
                                onLogSleep = viewModel::logManualSleep,
                                onFlipPlanViewed = viewModel::onFlipPlanUsed
                            )

                            MainTab.LIBRARY.route -> LibraryScreen(
                                state = uiState,
                                soundEngine = viewModel.soundEngine,
                                onOpenPaywall = viewModel::openPaywall
                            )
                        }
                    }
                }
            }
        }
    }
}
