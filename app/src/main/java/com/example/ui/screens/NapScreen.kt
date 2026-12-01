package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AmbientSoundEngine
import com.example.data.ReceiptCardGenerator
import com.example.data.ShiftNotificationHelper
import com.example.domain.AmbientSoundType
import com.example.domain.SleepAlgorithm
import com.example.ui.ActiveNapTimerState
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.AlertnessRatingSelector
import com.example.ui.components.LockScreenLivePreview
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.NapCountdownRing
import com.example.ui.components.OneLineWhyCallout
import com.example.ui.components.ShiftCard
import com.example.ui.components.ShiftFilterChip
import com.example.ui.components.shiftSliderColors
import com.example.ui.components.shiftSwitchColors
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import java.util.TimeZone

/**
 * Pre-Shift Nap Optimizer:
 * - 20m Power Nap / 90m Full Cycle / Custom 45m selector (learns from past alertness scores)
 * - Dual Alarms: Wake Alarm + "Start Shift Prep" alarm
 * - 1-tap Start Pre-Shift Nap + real procedural audio + Ongoing Lock-Screen Timer Notification
 * - Post-nap 1-5 Alertness rating (1/5 triggers Drowsy Driving Guardrail)
 */
@Composable
fun NapScreen(
    state: ShiftSleepUiState,
    napState: ActiveNapTimerState,
    soundEngine: AmbientSoundEngine,
    onSelectDuration: (Int) -> Unit,
    onSelectSound: (AmbientSoundType) -> Unit,
    onStartNap: (Boolean) -> Unit,
    onFinishNapEarly: () -> Unit,
    onSubmitAlertness: (Int) -> Unit
) {
    val context = LocalContext.current
    val tz = remember { TimeZone.getDefault() }
    var playAmbientSound by remember { mutableStateOf(true) }
    var selectedAlertness by remember { mutableIntStateOf(4) }
    val soundPlaying by soundEngine.isPlaying.collectAsState()
    val soundVolume by soundEngine.volume.collectAsState()
    val warmPadEnabled by soundEngine.warmPadEnabled.collectAsState()

    val formattedTimer = remember(napState.remainingSec) {
        val m = napState.remainingSec / 60
        val s = napState.remainingSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    // Update Android Ongoing Lock-Screen Notification while timer runs
    LaunchedEffect(napState.running, napState.remainingSec / 15) {
        if (napState.running) {
            ShiftNotificationHelper.showOngoingTimerNotification(
                context = context,
                title = "Pre-Shift Nap • $formattedTimer left",
                body = "Wake alarm at ${SleepAlgorithm.formatTime(napState.wakeAlarmEpochMs, tz)} • Prep at ${SleepAlgorithm.formatTime(napState.prepAlarmEpochMs, tz)}"
            )
        } else {
            ShiftNotificationHelper.dismissOngoingTimerNotification(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!napState.running) {
                ShiftNotificationHelper.dismissOngoingTimerNotification(context)
            }
        }
    }

    val recommendedNap = state.plan?.preShiftNap

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Pre-Shift Nap", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Bank rest before your 19:00 handoff so 03:00 hits softer.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Shift-Anchored Suggested Pre-Shift Nap Window (when before first night)
        if (recommendedNap != null) {
            item {
                ShiftCard(
                    containerColor = CardElevated,
                    borderColor = SleepTeal.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SUGGESTED SHIFT-ANCHORED NAP",
                                style = MaterialTheme.typography.labelSmall,
                                color = SleepTeal
                            )
                            Text(
                                text = "${recommendedNap.durationMin}m",
                                style = TabularSmallStyle,
                                color = SleepTeal
                            )
                        }
                        Text(
                            text = "${SleepAlgorithm.formatTime(recommendedNap.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(recommendedNap.endEpochMs, tz)}",
                            style = TabularHeroStyle,
                            color = TextPrimary,
                            modifier = Modifier.testTag("suggested_nap_window_text")
                        )
                        Text(
                            text = "Ends 30m before shift prep (${SleepAlgorithm.formatTime(recommendedNap.prepAlarmEpochMs, tz)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Lock Screen / Live Activity Timer Preview
        item {
            val previewWake = if (napState.running) {
                napState.wakeAlarmEpochMs
            } else {
                SleepAlgorithm.computeNapWakeAlarmEpochMs(state.nowEpochMs, napState.plannedMin)
            }
            LockScreenLivePreview(
                badgeLabel = if (napState.running) "LOCK SCREEN TIMER LIVE" else "LIVE ACTIVITY PREVIEW",
                countdownText = formattedTimer,
                subtext = if (napState.running) {
                    "Wake ${SleepAlgorithm.formatTime(napState.wakeAlarmEpochMs, tz)} • Prep ${SleepAlgorithm.formatTime(napState.prepAlarmEpochMs, tz)}"
                } else {
                    "If started now (${SleepAlgorithm.formatTime(state.nowEpochMs, tz)}): Wake at ${SleepAlgorithm.formatTime(previewWake, tz)}"
                },
                accentColor = SleepTeal
            )
        }

        // Main Countdown & Duration Selector Card
        item {
            val totalSec = (napState.plannedMin * 60L).coerceAtLeast(1L)
            val progress = if (napState.running) {
                (napState.remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
            } else 1f

            ShiftCard(
                borderColor = SleepTeal.copy(alpha = 0.45f),
                glowColor = SleepTeal
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (napState.running) "PRE-SHIFT NAP IN PROGRESS" else "PRECISION NAP TIMER",
                        style = MaterialTheme.typography.labelMedium,
                        color = SleepTeal
                    )
                    Spacer(Modifier.height(12.dp))
                    NapCountdownRing(
                        progress = progress,
                        formattedTime = formattedTimer,
                        subtitle = if (napState.running) "HARD AUTO-STOP ARMED" else "${napState.plannedMin} MIN SELECTED",
                        running = napState.running
                    )

                    Spacer(Modifier.height(14.dp))

                    // 20m Power / 90m Full Cycle chips (only scientifically safe, low-inertia options)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(
                            20 to "20m Power Nap",
                            90 to "90m Full Cycle"
                        ).forEach { (mins, label) ->
                            val selected = napState.plannedMin == mins
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("nap_preset_$mins")
                                    .clickable(enabled = !napState.running) { onSelectDuration(mins) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) SleepTeal.copy(alpha = 0.18f) else CardElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) SleepTeal else BorderHairline
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) SleepTeal else TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    val whyText = recommendedNap?.adaptiveNote
                        ?: recommendedNap?.oneLineWhy
                        ?: if (napState.plannedMin >= 60) {
                            "90 minutes completes one full sleep cycle so you wake clear-headed for shift prep."
                        } else {
                            "20 minutes cuts sleep pressure without entering slow-wave sleep grogginess."
                        }
                    OneLineWhyCallout(text = whyText, accentColor = SleepTeal)

                    Spacer(Modifier.height(16.dp))

                    if (!napState.running && !napState.awaitingAlertnessRating) {
                        Button(
                            onClick = { onStartNap(playAmbientSound) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("start_nap_countdown_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SleepTeal, contentColor = NightSlate)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start Pre-Shift Nap (${napState.plannedMin}m)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    } else if (napState.running) {
                        Button(
                            onClick = onFinishNapEarly,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("end_nap_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ShiftAmber, contentColor = NightSlate)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("I'm Awake — Rate Alertness", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Post-Nap 1-Tap Alertness Rating Card
        if (napState.awaitingAlertnessRating) {
            item {
                ShiftCard(borderColor = SleepIce) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("HOW ALERT DO YOU FEEL?", style = MaterialTheme.typography.labelLarge, color = SleepIce)
                        Text(
                            text = "1 tap saves to your nap history and tunes next week's nap duration.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        AlertnessRatingSelector(
                            selected = selectedAlertness,
                            onSelect = { selectedAlertness = it }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onSubmitAlertness(selectedAlertness) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("submit_nap_alertness_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Save Rating ($selectedAlertness/5)", fontWeight = FontWeight.Bold)
                            }
                            if (selectedAlertness > 1) {
                                OutlinedButton(
                                    onClick = {
                                        ReceiptCardGenerator.shareTextMessage(
                                            context,
                                            "Share Nap Complete",
                                            "Pre-Shift Nap complete (${napState.plannedMin}m, alertness $selectedAlertness/5). Ready for night shift — shiftsleep.app"
                                        )
                                    },
                                    modifier = Modifier.height(50.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share nap completion", tint = SleepTeal)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dual Alarms Card (Wake Alarm = nap start + duration, Prep Alarm anchored to shift)
        item {
            val effectiveStartMs = if (napState.running) napState.startedEpochMs else state.nowEpochMs
            val wakeTime = if (napState.running) {
                napState.wakeAlarmEpochMs
            } else {
                SleepAlgorithm.computeNapWakeAlarmEpochMs(effectiveStartMs, napState.plannedMin)
            }
            val prepTime = if (napState.running) {
                napState.prepAlarmEpochMs
            } else {
                recommendedNap?.prepAlarmEpochMs?.takeIf { it > wakeTime } ?: (wakeTime + 30 * 60_000L)
            }

            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Alarm, contentDescription = "Dual alarms", tint = ShiftAmber, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Dual Shift Alarms", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (napState.running) "1. Nap Wake Alarm" else "1. Wake Alarm (Start ${SleepAlgorithm.formatTime(effectiveStartMs, tz)} + ${napState.plannedMin}m)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = SleepAlgorithm.formatTime(wakeTime, tz),
                            style = TabularSmallStyle,
                            color = SleepTeal,
                            modifier = Modifier.testTag("nap_wake_alarm_time")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("2. Start Shift Prep Alarm", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Text(
                            text = SleepAlgorithm.formatTime(prepTime, tz),
                            style = TabularSmallStyle,
                            color = ShiftAmber,
                            modifier = Modifier.testTag("nap_prep_alarm_time")
                        )
                    }
                }
            }
        }

        // Background Sound Picker with Hard Auto-Stop Guarantee
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.GraphicEq, contentDescription = "Nap sound", tint = SleepIce, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Background Masking Sound", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Switch(
                            checked = playAmbientSound,
                            onCheckedChange = { playAmbientSound = it },
                            colors = shiftSwitchColors()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AmbientSoundType.entries.forEach { sound ->
                            ShiftFilterChip(
                                selected = napState.soundType == sound,
                                onClick = { onSelectSound(sound) },
                                label = sound.label.split(" ").last(),
                                accentColor = SleepTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShiftFilterChip(
                            selected = warmPadEnabled,
                            onClick = { soundEngine.setWarmPadEnabled(!warmPadEnabled) },
                            label = if (warmPadEnabled) "+ Warm Pad ON" else "+ Warm Pad OFF",
                            accentColor = SleepTeal
                        )
                        if (!napState.running) {
                            TextButton(
                                onClick = {
                                    if (soundPlaying) soundEngine.stop()
                                    else soundEngine.start(napState.soundType, hardStopMinutes = 5)
                                }
                            ) {
                                Text(if (soundPlaying) "Stop Preview" else "Preview Sound", color = SleepIce)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Volume", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.width(10.dp))
                        Slider(
                            value = soundVolume,
                            onValueChange = { soundEngine.setVolume(it) },
                            valueRange = 0.05f..1.0f,
                            colors = shiftSliderColors(),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${(soundVolume * 100).toInt()}%", style = TabularSmallStyle, color = SleepIce)
                    }

                    Text(
                        text = "Hard auto-stop armed: 44.1 kHz stereo audio fades smoothly before your wake alarm.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Recent Nap History
        if (state.napSessions.isNotEmpty()) {
            item {
                ShiftCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("RECENT NAP HISTORY (${state.napSessions.size})", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        state.napSessions.take(4).forEach { session ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${session.plannedMin}m planned (${session.actualMin}m actual)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Alertness ${session.alertnessAfter}/5",
                                    style = TabularSmallStyle,
                                    color = SleepTeal
                                )
                            }
                        }
                    }
                }
            }
        }

        item { MedicalDisclaimerFooter() }
    }
}
