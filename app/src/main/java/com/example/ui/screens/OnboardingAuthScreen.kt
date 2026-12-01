package com.example.ui.screens

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.AiRosterScanner
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.domain.AnalyticsTracker
import kotlinx.coroutines.launch
import com.example.domain.ParsedShiftDraft
import com.example.domain.RosterParser
import com.example.domain.Shift
import com.example.domain.ShiftTemplateType
import com.example.domain.SleepAlgorithm
import com.example.domain.UserProfile
import com.example.ui.PendingOnboardingImport
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.OneLineWhyCallout
import com.example.ui.components.ResponsiveHeroTimeText
import com.example.ui.components.ShiftCard
import com.example.ui.components.UnifiedShiftTimelineBar
import com.example.ui.components.shiftTextFieldColors
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.TimeZone

/**
 * 4-Step Roster-First Onboarding (<90s) culminating in the Aha Moment (exact sleep window +
 * projected debt BEFORE account creation or paywall), paired with Jetpack Credential Manager
 * Google Sign-In (`GetSignInWithGoogleOption`). Zero Firestore queries run here while unauthenticated.
 */
@Composable
fun OnboardingAuthScreen(
    onAuthenticatedWithImport: (PendingOnboardingImport?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val tz = remember { TimeZone.getDefault() }

    var step by remember { mutableIntStateOf(1) }
    BackHandler(enabled = step > 1) { step-- }
    var selectedRole by remember { mutableStateOf("Registered Nurse (12h)") }
    var selectedTemplate by remember { mutableStateOf(ShiftTemplateType.RN_12H_NIGHTS) }
    var pastedRosterText by remember { mutableStateOf("") }
    var previewDrafts by remember {
        mutableStateOf<List<ParsedShiftDraft>>(RosterParser.generateSampleThreeNightNurseSchedule(tz.id))
    }
    var importSource by remember { mutableStateOf("template") }
    var isScanningPhoto by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val aiScanner = remember { AiRosterScanner() }

    val onboardingPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isScanningPhoto = true
                scanError = null
                try {
                    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                            decoder.isMutableRequired = true
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    aiScanner.scanRosterBitmap(bitmap, tz.id).onSuccess { parsed ->
                        if (parsed.drafts.isNotEmpty()) {
                            previewDrafts = parsed.drafts
                            importSource = "ocr"
                            AnalyticsTracker.track("onboarding_aha_reached", mapOf("source" to "ocr"))
                            step = 4
                        } else {
                            scanError = "No shifts detected in photo — try pasting text or loading the 3-night sample."
                        }
                    }.onFailure { err ->
                        scanError = err.localizedMessage ?: "Could not scan photo. Try pasting text or the 3-night sample."
                    }
                } catch (_: Exception) {
                    scanError = "Could not load selected image."
                } finally {
                    isScanningPhoto = false
                }
            }
        }
    }

    // Silent startup auto-sign-in for returning users (single GetGoogleIdOption request)
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { onAuthenticatedWithImport(null) },
            onUnauthenticated = { /* Stay in interactive onboarding/sign-in flow */ },
            scope = scope
        )
    }

    val roles = listOf(
        "Registered Nurse (12h)",
        "Healthcare / EMS",
        "Warehouse / Logistics",
        "First Responder (Fire / Police)",
        "Manufacturing",
        "Hospitality",
        "Other Shift Work"
    )

    fun triggerGoogleSignIn(includeDrafts: Boolean) {
        isSigningIn = true
        authError = null
        val pending = if (includeDrafts) {
            PendingOnboardingImport(
                role = selectedRole,
                shiftPattern = selectedTemplate.label,
                drafts = previewDrafts,
                source = importSource
            )
        } else null

        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isSigningIn = false
                onAuthenticatedWithImport(pending)
            },
            onAuthError = { msg ->
                isSigningIn = false
                authError = msg
            },
            scope = scope,
            onAuthCancelled = {
                isSigningIn = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Top bar: progress indicator + returning user sign-in
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (step > 1) {
                        IconButton(
                            onClick = { step-- },
                            modifier = Modifier.testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Previous step",
                                tint = TextPrimary
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "ShiftSleep emblem",
                            tint = SleepIce,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = "ShiftSleep",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }

                Text(
                    text = "STEP $step / 4",
                    style = TabularSmallStyle,
                    color = SleepIce
                )
            }

            // Step Progress Bar
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..4).forEach { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(
                                color = if (idx <= step) SleepIce else BorderHairline,
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "onboarding_step_transition"
            ) { currentStep ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (currentStep) {
                1 -> {
                    Text(
                        text = "Your sleep plan should rotate when your roster does.",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.positioning_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SleepTeal
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "What is your shift role?",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(12.dp))

                    roles.forEachIndexed { idx, role ->
                        val selected = selectedRole == role
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("role_option_$idx")
                                .clickable { selectedRole = role },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SleepIce.copy(alpha = 0.14f) else CardSurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) SleepIce else BorderHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (idx == 0) {
                                        Icon(
                                            imageVector = Icons.Default.LocalHospital,
                                            contentDescription = "Nurse shift icon",
                                            tint = ShiftAmber,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column {
                                        Text(
                                            text = role,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        if (idx == 0) {
                                            Text(
                                                text = "Built first for 12h RN / LPN night & rotating stretches",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected role",
                                        tint = SleepIce
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { step = 2 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("onboarding_step1_next"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Continue", style = MaterialTheme.typography.titleMedium)
                    }

                    Spacer(Modifier.height(12.dp))
                    // Visible interactive Google Sign-In for returning nurses right on Step 1
                    OutlinedButton(
                        onClick = { triggerGoogleSignIn(includeDrafts = false) },
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("returning_google_sign_in_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = SleepIce)
                        } else {
                            Text(
                                text = "Already have a roster? Sign in with Google",
                                color = TextPrimary
                            )
                        }
                    }
                }

                2 -> {
                    Text(
                        text = "Pick your shift pattern",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "We never tell you to sleep at 10 PM. Every window builds directly off your shift sign-out.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(18.dp))

                    ShiftTemplateType.entries.forEach { template ->
                        val selected = selectedTemplate == template
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("pattern_${template.name}")
                                .clickable { selectedTemplate = template },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SleepIce.copy(alpha = 0.14f) else CardSurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) SleepIce else BorderHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(template.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(template.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                if (selected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = SleepIce)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            previewDrafts = RosterParser.generateFromTemplate(selectedTemplate, tz.id)
                            importSource = "template"
                            step = 3
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("onboarding_step2_next"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Next: Add This Week's Roster", style = MaterialTheme.typography.titleMedium)
                    }
                }

                3 -> {
                    Text(
                        text = "Import this week's roster",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Snap a photo of your Kronos / UKG roster, paste messy shift text, or try our sample 3-night nurse schedule.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = {
                            onboardingPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isScanningPhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_snap_roster_photo_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SleepIce, contentColor = NightSlate)
                    ) {
                        if (isScanningPhoto) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = NightSlate, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Scanning roster photo...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Snap / Pick Roster Photo (4s AI Scan)", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (scanError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(scanError ?: "", style = MaterialTheme.typography.labelSmall, color = AlertCoral)
                    }

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = pastedRosterText,
                        onValueChange = { pastedRosterText = it },
                        label = { Text("Or paste shifts (e.g. Mon 19:00-07:00, Tue 7p-7a, Wed Night, Thu OFF)") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_roster_paste_input"),
                        colors = shiftTextFieldColors()
                    )

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (pastedRosterText.isNotBlank()) {
                                val parsed = RosterParser.parseMessyTextRoster(pastedRosterText, tz.id)
                                if (parsed.drafts.isNotEmpty()) {
                                    previewDrafts = parsed.drafts
                                    importSource = "paste"
                                }
                            } else {
                                previewDrafts = RosterParser.generateFromTemplate(selectedTemplate, tz.id)
                                importSource = "template"
                            }
                            AnalyticsTracker.track("onboarding_aha_reached", mapOf("source" to importSource))
                            step = 4
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("onboarding_calculate_plan_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (pastedRosterText.isNotBlank()) "Calculate Plan from Pasted Roster" else "Calculate Plan from ${selectedTemplate.label}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            selectedTemplate = ShiftTemplateType.RN_12H_NIGHTS
                            previewDrafts = RosterParser.generateSampleThreeNightNurseSchedule(tz.id)
                            importSource = "template"
                            AnalyticsTracker.track("onboarding_sample_3nights_tapped")
                            step = 4
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("try_sample_3night_schedule_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SleepTeal.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = SleepTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.try_sample_schedule),
                            color = SleepTeal,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                4 -> {
                    // STEP 4: AHA MOMENT BEFORE SIGN-IN OR PAYWALL
                    val previewShifts = remember(previewDrafts) {
                        previewDrafts.mapIndexed { i, d ->
                            Shift(
                                id = "preview_$i",
                                userId = "preview",
                                startEpochMs = d.startEpochMs,
                                endEpochMs = d.endEpochMs,
                                shiftType = d.shiftType,
                                source = importSource,
                                timezone = tz.id,
                                unitLabel = d.unitLabel
                            )
                        }
                    }
                    val previewProfile = remember(selectedRole, tz) {
                        UserProfile(role = selectedRole, timezone = tz.id)
                    }
                    val previewLogs = remember { RosterParser.generateSampleSleepLogs("preview") }
                    val previewPlan = remember(previewShifts) {
                        SleepAlgorithm.computePlan(previewShifts, previewProfile, previewLogs)
                    }
                    val previewMetrics = remember(previewShifts) {
                        SleepAlgorithm.computeRecoveryMetrics(previewLogs, previewShifts, previewProfile)
                    }

                    ShiftCard(
                        borderColor = SleepIce.copy(alpha = 0.45f),
                        glowColor = SleepIce
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "YOUR NEXT SLEEP WINDOW",
                                style = MaterialTheme.typography.labelMedium,
                                color = SleepIce
                            )
                            Spacer(Modifier.height(6.dp))
                            ResponsiveHeroTimeText(
                                text = "${SleepAlgorithm.formatTime(previewPlan.mainSleep.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(previewPlan.mainSleep.endEpochMs, tz)}",
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(10.dp))
                            OneLineWhyCallout(
                                text = previewPlan.mainSleep.oneLineWhy,
                                accentColor = SleepIce
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    ShiftCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("24-HOUR SHIFT TIMELINE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Spacer(Modifier.height(10.dp))
                            UnifiedShiftTimelineBar(plan = previewPlan, tz = tz)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShiftCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("CAFFEINE CUTOFF", style = MaterialTheme.typography.labelSmall, color = AlertCoral)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = SleepAlgorithm.formatTime(previewPlan.caffeineCutoff.cutoffEpochMs, tz),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                            }
                        }
                        ShiftCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("PROJECTED DEBT", style = MaterialTheme.typography.labelSmall, color = ShiftAmber)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${previewMetrics.sleepDebtHours}h",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                            }
                        }
                    }

                    if (previewPlan.preShiftNap != null) {
                        Spacer(Modifier.height(12.dp))
                        ShiftCard(containerColor = CardElevated) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "PRE-SHIFT NAP • ${previewPlan.preShiftNap.durationMin} MIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SleepTeal
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${SleepAlgorithm.formatTime(previewPlan.preShiftNap.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(previewPlan.preShiftNap.endEpochMs, tz)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = previewPlan.preShiftNap.oneLineWhy,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = { triggerGoogleSignIn(includeDrafts = true) },
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("start_with_plan_google_signin_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SleepIce,
                            contentColor = NightSlate
                        )
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = NightSlate,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Start with this plan • Sign in with Google",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Syncs your roster, sleep logs, AI Roster Scan, and Shift Buddies safely to your account. Free to start — no card needed.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    TextButton(
                        onClick = { step = 3 },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Edit roster before starting", color = TextSecondary)
                    }

                    MedicalDisclaimerFooter()
                }
            }
                }
            }

            if (authError != null) {
                Spacer(Modifier.height(12.dp))
                ShiftCard(
                    containerColor = AlertCoral.copy(alpha = 0.14f),
                    borderColor = AlertCoral
                ) {
                    Text(
                        text = authError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
