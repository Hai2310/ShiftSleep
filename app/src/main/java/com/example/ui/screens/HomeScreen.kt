package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ShiftNotificationHelper
import com.example.domain.LightAction
import com.example.domain.NextMilestoneType
import com.example.domain.SleepAlgorithm
import com.example.domain.SleepPlanMode
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.CaffeineCutoffRow
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.OneLineWhyCallout
import com.example.ui.components.ResponsiveHeroTimeText
import com.example.ui.components.ShiftCard
import com.example.ui.components.TightTurnaroundBanner
import com.example.ui.components.UnifiedShiftTimelineBar
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMediumStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.TimeZone

/**
 * Zero-clutter Home / Today Screen (<10s to value):
 * - Header: Active/Next Shift + live countdown to next milestone
 * - 2 large 1-tap actions: Start Day Sleep & Pre-Shift Nap
 * - Unified 24h Shift Timeline + Caffeine Cutoff + Light Guidance (each with 1-Line Why)
 * - Minimal 1-line Sleep Debt & Recovery Score summary card
 */
@Composable
fun HomeScreen(
    state: ShiftSleepUiState,
    onOpenDaySleep: () -> Unit,
    onOpenPreShiftNap: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenRoster: () -> Unit,
    onOpenPaywall: (String) -> Unit
) {
    val context = LocalContext.current
    val plan = state.plan
    val tz = remember { TimeZone.getDefault() }

    var hasNotifPermission by remember {
        mutableStateOf(ShiftNotificationHelper.hasNotificationPermission(context))
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) ShiftNotificationHelper.ensureChannels(context)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Unobtrusive notification banner if disabled (per Prompt 5 anti-annoyance rule)
        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                ShiftCard(
                    containerColor = CardElevated,
                    borderColor = BorderHairline
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = "Notifications muted",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Alerts muted — check times here, or allow only 4 shift cues (zero spam).",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        TextButton(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.testTag("enable_notifications_button")
                        ) {
                            Text("Enable", color = SleepIce)
                        }
                    }
                }
            }
        }

        if (plan != null) {
            // 1. HEADER: TODAY'S SHIFT + NEXT CHRONOLOGICAL EVENT COUNTDOWN
            item {
                val shift = plan.activeOrNextShift
                val modeBadge = when (plan.mode) {
                    SleepPlanMode.NIGHT_STRETCH -> "CONSECUTIVE NIGHTS"
                    SleepPlanMode.PRE_FIRST_NIGHT -> "PRE-NIGHT 1 PREP"
                    SleepPlanMode.FLIP_DAY_48H -> "48H FLIP DAY"
                    SleepPlanMode.SINGLE_OFF_BRIDGE -> "1-DAY OFF BRIDGE"
                    SleepPlanMode.SHIFT_24H_RECOVERY -> "24H TOUR RECOVERY"
                    SleepPlanMode.DAY_SHIFT_STANDARD -> "12H DAY SHIFT"
                    SleepPlanMode.OFF_DAY_NORMAL -> "OFF-DAY RECOVERY"
                }

                // Chronological next milestone across: Pre-Shift Nap -> Caffeine Cutoff -> Main Sleep -> Wake
                val nextMilestone = SleepAlgorithm.computeNextChronologicalMilestone(
                    plan = plan,
                    nowEpochMs = state.nowEpochMs,
                    tz = tz
                )
                val milestoneColor = when (nextMilestone.type) {
                    NextMilestoneType.PRE_SHIFT_NAP -> SleepTeal
                    NextMilestoneType.CAFFEINE_CUTOFF -> AlertCoral
                    NextMilestoneType.MAIN_SLEEP -> SleepIce
                    NextMilestoneType.WAKE -> ShiftAmber
                }
                val isNapNextAction = nextMilestone.type == NextMilestoneType.PRE_SHIFT_NAP && plan.preShiftNap != null

                ShiftCard(
                    borderColor = if (isNapNextAction) SleepTeal.copy(alpha = 0.55f) else SleepIce.copy(alpha = 0.42f),
                    glowColor = if (isNapNextAction) SleepTeal else SleepIce
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ShiftAmber.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = modeBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ShiftAmber,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (shift != null) {
                                Text(
                                    text = "${SleepAlgorithm.formatTime(shift.startEpochMs, tz)}–${SleepAlgorithm.formatTime(shift.endEpochMs, tz)}",
                                    style = TabularSmallStyle,
                                    color = TextSecondary,
                                    modifier = Modifier
                                        .testTag("home_shift_chip")
                                        .clickable { onOpenRoster() }
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        if (isNapNextAction) {
                            val nap = plan.preShiftNap!!
                            Text(
                                text = "NEXT ACTION • PRE-SHIFT NAP (${nap.durationMin}M)",
                                style = MaterialTheme.typography.labelMedium,
                                color = SleepTeal
                            )
                            Spacer(Modifier.height(4.dp))
                            ResponsiveHeroTimeText(
                                text = "${SleepAlgorithm.formatTime(nap.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(nap.endEpochMs, tz)}",
                                color = TextPrimary,
                                modifier = Modifier
                                    .testTag("home_next_nap_window")
                                    .clickable { onOpenPreShiftNap() }
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${nextMilestone.label}: ${SleepAlgorithm.formatCountdown(nextMilestone.targetEpochMs, state.nowEpochMs)}",
                                    style = TabularSmallStyle,
                                    color = milestoneColor,
                                    modifier = Modifier.testTag("home_next_countdown")
                                )
                                Text(
                                    text = "${nap.durationMin}m",
                                    style = TabularSmallStyle,
                                    color = SleepTeal
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            OneLineWhyCallout(
                                text = nap.oneLineWhy,
                                accentColor = SleepTeal
                            )
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CardElevated,
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "POST-SHIFT MAIN SLEEP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SleepIce
                                    )
                                    Text(
                                        text = "${SleepAlgorithm.formatTime(plan.mainSleep.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(plan.mainSleep.endEpochMs, tz)}",
                                        style = TabularSmallStyle.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        modifier = Modifier.testTag("home_main_sleep_window")
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (plan.mainSleep.isAnchorSleep) "NEXT ANCHOR SLEEP WINDOW" else "NEXT MAIN SLEEP WINDOW",
                                style = MaterialTheme.typography.labelMedium,
                                color = SleepIce
                            )
                            Spacer(Modifier.height(4.dp))
                            ResponsiveHeroTimeText(
                                text = "${SleepAlgorithm.formatTime(plan.mainSleep.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(plan.mainSleep.endEpochMs, tz)}",
                                color = TextPrimary,
                                modifier = Modifier.testTag("home_main_sleep_window")
                            )

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${nextMilestone.label}: ${SleepAlgorithm.formatCountdown(nextMilestone.targetEpochMs, state.nowEpochMs)}",
                                    style = TabularSmallStyle,
                                    color = milestoneColor,
                                    modifier = Modifier.testTag("home_next_countdown")
                                )
                                Text(
                                    text = SleepAlgorithm.formatHours(plan.mainSleep.durationMin / 60.0),
                                    style = TabularSmallStyle,
                                    color = SleepIce
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            OneLineWhyCallout(
                                text = plan.mainSleep.oneLineWhy,
                                accentColor = SleepIce
                            )
                        }
                    }
                }
            }

            // Tight Turnaround Warning if < 5h (strictly honest, never "Optimal")
            if (plan.mainSleep.tightTurnaroundWarning && plan.mainSleep.warningMessage != null) {
                item {
                    TightTurnaroundBanner(message = plan.mainSleep.warningMessage)
                }
            }

            // 2. TWO LARGE 1-TAP ACTION BUTTONS: START DAY SLEEP & PRE-SHIFT NAP
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onOpenDaySleep,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("start_day_sleep_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SleepIce,
                            contentColor = NightSlate
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Day Sleep",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "OLED Black + DND",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onOpenPreShiftNap,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("start_pre_shift_nap_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SleepTeal.copy(alpha = 0.16f),
                            contentColor = SleepTeal
                        ),
                        border = BorderStroke(1.dp, SleepTeal.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Pre-Shift Nap",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${plan.preShiftNap?.durationMin ?: 90}m Timer + Alarms",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. TWO SEPARATE METRIC CHIPS: SLEEP DEBT & RECOVERY SCORE (zero text overlap)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_recovery_summary_card"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val debtColor = if (state.recovery.sleepDebtHours >= 4.0) AlertCoral else TextPrimary
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_sleep_debt_chip")
                            .clickable { onOpenRecovery() },
                        shape = RoundedCornerShape(14.dp),
                        color = CardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (state.recovery.sleepDebtHours >= 4.0) AlertCoral.copy(alpha = 0.45f) else BorderHairline
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "SLEEP DEBT",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.recovery.sleepDebtHours}h",
                                style = TabularMediumStyle.copy(fontWeight = FontWeight.Bold),
                                color = debtColor,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_recovery_score_chip")
                            .clickable { onOpenRecovery() },
                        shape = RoundedCornerShape(14.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, SleepIce.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.BatteryChargingFull,
                                    contentDescription = "Recovery score",
                                    tint = if (state.recovery.recoveryScore >= 70) SafeEmerald else ShiftAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "RECOVERY SCORE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${state.recovery.recoveryScore}/100",
                                style = TabularMediumStyle.copy(fontWeight = FontWeight.Bold),
                                color = SleepIce,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 4. UNIFIED 24H SHIFT TIMELINE
            item {
                ShiftCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("UNIFIED 24H SHIFT TIMELINE", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Text(
                                text = "Edit Roster",
                                style = MaterialTheme.typography.labelMedium,
                                color = SleepIce,
                                modifier = Modifier.clickable { onOpenRoster() }
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        UnifiedShiftTimelineBar(
                            plan = plan,
                            tz = tz,
                            nowEpochMs = state.nowEpochMs
                        )
                    }
                }
            }

            // 5. CAFFEINE CUTOFF (DERIVED FROM MAIN SLEEP START)
            item {
                CaffeineCutoffRow(
                    cutoffEpochMs = plan.caffeineCutoff.cutoffEpochMs,
                    oneLineWhy = plan.caffeineCutoff.oneLineWhy,
                    tz = tz
                )
            }

            // 6. LIGHT EXPOSURE & SUNGLASSES GUIDANCE
            item {
                ShiftCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.WbSunny,
                                contentDescription = "Light timing",
                                tint = ShiftAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Shift Light Timing", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        plan.lightGuidance.forEach { cue ->
                            val cueColor = when (cue.action) {
                                LightAction.SEEK_BRIGHT_LIGHT -> ShiftAmber
                                LightAction.BLOCK_LIGHT_SUNGLASSES -> SleepIce
                                LightAction.DIM_WIND_DOWN -> SleepTeal
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cue.headline, style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${SleepAlgorithm.formatTime(cue.startEpochMs, tz)}–${SleepAlgorithm.formatTime(cue.endEpochMs, tz)}",
                                        style = TabularSmallStyle,
                                        color = cueColor
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                OneLineWhyCallout(text = cue.oneLineWhy, accentColor = cueColor)
                            }
                        }
                    }
                }
            }

            // 48h Flip Plan status card: strictly unlocked ONLY after last night ends
            item {
                val flipStatus = SleepAlgorithm.evaluateFlipUnlockStatus(state.shifts, state.nowEpochMs, tz)
                if (flipStatus.unlocked && plan.flipPlan48h != null) {
                    ShiftCard(
                        borderColor = SleepTeal.copy(alpha = 0.5f),
                        modifier = Modifier.clickable { onOpenRecovery() }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("48-HOUR FLIP PLAN READY", style = MaterialTheme.typography.labelMedium, color = SleepTeal)
                            Spacer(Modifier.height(4.dp))
                            Text(plan.flipPlan48h.summaryLine, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text("Tap to open step-by-step Flip Plan & 9:16 Receipt ->", style = MaterialTheme.typography.labelMedium, color = SleepIce)
                        }
                    }
                } else if (flipStatus.lastNightShift != null) {
                    ShiftCard(
                        containerColor = CardElevated,
                        borderColor = BorderHairline,
                        modifier = Modifier.clickable { onOpenRecovery() }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("48-HOUR FLIP PLAN & RECEIPT", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(
                                text = flipStatus.lockMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.testTag("home_flip_locked_text")
                            )
                        }
                    }
                }
            }

            // Subtle Pro upgrade card only AFTER user has completed a core action
            if (state.profile.planTier == "free" && state.completedCoreAction) {
                item {
                    ShiftCard(
                        containerColor = CardElevated,
                        borderColor = SleepIce.copy(alpha = 0.3f),
                        modifier = Modifier.clickable { onOpenPaywall("home_card") }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ShiftSleep Pro • 7-Day Free Trial", style = MaterialTheme.typography.labelLarge, color = SleepIce)
                                Text("40% less than Calm. Unlock unlimited AI Roster Scan & 48h Flip Plans.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Text("View", style = TabularMediumStyle.copy(fontSize = 14.sp), color = SleepIce)
                        }
                    }
                }
            }

            item { MedicalDisclaimerFooter() }
        }
    }
}
