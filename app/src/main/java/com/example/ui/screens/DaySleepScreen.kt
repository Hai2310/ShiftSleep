package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AmbientSoundEngine
import com.example.data.ReceiptCardGenerator
import com.example.data.ShiftNotificationHelper
import com.example.domain.AmbientSoundType
import com.example.domain.AnalyticsTracker
import com.example.domain.RosterParser
import com.example.domain.SleepAlgorithm
import com.example.ui.DaySleepState
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.AlertnessRatingSelector
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.ResponsiveHeroTimeText
import com.example.ui.components.ShiftCard
import com.example.ui.components.ShiftFilterChip
import com.example.ui.components.shiftSliderColors
import com.example.ui.components.shiftSwitchColors
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.OledBlack
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.TimeZone

/**
 * OLED True-Black (#000000) Day Sleep Mode:
 * - Zero glare UI for 07:30 AM bedtime after 12h night shift
 * - 1-tap Focus / Do Not Disturb system settings shortcut
 * - 30-second customizable pre-sleep checklist
 * - 1-tap "Notify Home" sheet with 3 nurse templates (Partner, Roommate, Family)
 * - White/Brown/Pink/Soft Rain audio generator with HARD AUTO-STOP before wake alarm
 */
@Composable
fun DaySleepScreen(
    state: ShiftSleepUiState,
    daySleepState: DaySleepState,
    soundEngine: AmbientSoundEngine,
    onToggleChecklist: (String) -> Unit,
    onStartDaySleep: (AmbientSoundType, Boolean) -> Unit,
    onEndDaySleep: (Int, Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val tz = remember { TimeZone.getDefault() }
    val plan = state.plan
    val sleepStartStr = plan?.let { SleepAlgorithm.formatTime(it.mainSleep.startEpochMs, tz) } ?: "07:55"
    val sleepEndStr = plan?.let { SleepAlgorithm.formatTime(it.mainSleep.endEpochMs, tz) } ?: "15:55"

    val soundPlaying by soundEngine.isPlaying.collectAsState()
    val remainingAudioSec by soundEngine.remainingHardStopSec.collectAsState()
    val soundVolume by soundEngine.volume.collectAsState()
    val warmPadEnabled by soundEngine.warmPadEnabled.collectAsState()
    var selectedSound by remember { mutableStateOf(AmbientSoundType.BROWN_NOISE) }
    var includeSound by remember { mutableStateOf(true) }
    var showNotifyHomeDialog by remember { mutableStateOf(false) }
    var showWakeCheckInDialog by remember { mutableStateOf(false) }
    var wakeAlertness by remember { mutableIntStateOf(4) }
    var drowsyDrivingChecked by remember { mutableStateOf(false) }

    val checklistItems = listOf(
        "blackout" to "Blackout curtains closed",
        "eyemask" to "Eye mask ready",
        "sound" to "Earplugs / masking sound set",
        "cool_room" to "Room cooled (65–68°F)",
        "phone_away" to "Phone charging out of arm's reach",
        "door_sign" to "Door sign: Sleeping after night shift"
    )

    LaunchedEffect(daySleepState.active) {
        if (daySleepState.active) {
            ShiftNotificationHelper.showOngoingTimerNotification(
                context = context,
                title = "Day Sleep Mode Active",
                body = "Wake alarm at $sleepEndStr • Sound auto-stops 5m early"
            )
        } else {
            ShiftNotificationHelper.dismissOngoingTimerNotification(context)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .safeDrawingPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("day_sleep_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home", tint = TextPrimary)
                    }
                    Column {
                        Text("Day Sleep Mode", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text("OLED True-Black • Zero App Alerts", style = MaterialTheme.typography.labelSmall, color = SleepIce)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (daySleepState.active) SleepTeal.copy(alpha = 0.2f) else Color(0xFF10151C)
                ) {
                    Text(
                        text = if (daySleepState.active) "ACTIVE" else "READY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (daySleepState.active) SleepTeal else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Sleep Window Display
        item {
            ShiftCard(
                containerColor = Color(0xFF070A0E),
                borderColor = if (daySleepState.active) SleepIce.copy(alpha = 0.5f) else BorderHairline
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("PROTECTED DAYTIME WINDOW", style = MaterialTheme.typography.labelSmall, color = SleepIce)
                    Spacer(Modifier.height(6.dp))
                    ResponsiveHeroTimeText(
                        text = "$sleepStartStr – $sleepEndStr",
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    if (soundPlaying && remainingAudioSec > 0) {
                        val remMin = remainingAudioSec / 60
                        Text(
                            text = "${selectedSound.label} active • Hard auto-stop in ${remMin}m (before alarm)",
                            style = TabularSmallStyle,
                            color = SleepTeal
                        )
                    } else {
                        Text(
                            text = "Hard audio stop armed 5 min before wake alarm",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    if (!daySleepState.active) {
                        Button(
                            onClick = { onStartDaySleep(selectedSound, includeSound) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("activate_day_sleep_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SleepIce, contentColor = OledBlack)
                        ) {
                            Text("Lock In Day Sleep", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { showWakeCheckInDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("wake_up_day_sleep_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ShiftAmber, contentColor = OledBlack)
                        ) {
                            Text("End Day Sleep & Log Recovery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 1-Tap "Notify Home" + 1-Tap Android DND Shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showNotifyHomeDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("notify_home_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SleepTeal.copy(alpha = 0.18f), contentColor = SleepTeal),
                    border = BorderStroke(1.dp, SleepTeal.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Notify Home", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS))
                        } catch (_: Exception) {
                            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("enable_dnd_shortcut_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Icon(Icons.Default.DoNotDisturbOn, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Phone DND", color = TextPrimary)
                }
            }
        }

        // Sound Masking Controls (Hard Auto-Stop)
        item {
            ShiftCard(containerColor = Color(0xFF070A0E)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = SleepIce, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Daytime Masking Sound", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Switch(
                            checked = includeSound,
                            onCheckedChange = {
                                includeSound = it
                                if (!it) soundEngine.stop()
                            },
                            colors = shiftSwitchColors()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AmbientSoundType.entries.forEach { sound ->
                            ShiftFilterChip(
                                selected = selectedSound == sound,
                                onClick = {
                                    selectedSound = sound
                                    if (soundPlaying && includeSound) {
                                        soundEngine.switchSoundLive(sound)
                                    }
                                },
                                label = sound.label.split(" ").last(),
                                accentColor = SleepIce,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = selectedSound.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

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
                        TextButton(
                            onClick = {
                                if (soundPlaying) soundEngine.stop()
                                else soundEngine.start(selectedSound, hardStopMinutes = 10)
                            }
                        ) {
                            Text(if (soundPlaying) "Stop Preview" else "Preview Sound", color = SleepIce)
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
                }
            }
        }

        // 30-Second Pre-Sleep Blackout Checklist
        item {
            ShiftCard(containerColor = Color(0xFF070A0E)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val doneCount = daySleepState.checklistDone.values.count { it }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("30-SECOND BLACKOUT CHECKLIST", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text("$doneCount/${checklistItems.size}", style = TabularSmallStyle, color = SleepTeal)
                    }
                    checklistItems.forEach { (key, label) ->
                        val checked = daySleepState.checklistDone[key] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleChecklist(key) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = label,
                                tint = if (checked) SleepTeal else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (checked) TextSecondary else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        item { MedicalDisclaimerFooter() }
    }

    // 1-Tap Notify Home Templates Dialog with Optional Attribution Footer Toggle (default ON)
    if (showNotifyHomeDialog) {
        var includeAttributionFooter by remember { mutableStateOf(true) }
        val footerText = "Sent with ShiftSleep - sleep plans for night shift: shiftsleep.app"
        val templates = remember(sleepStartStr, sleepEndStr, state.recovery.consecutiveNightsDone) {
            RosterParser.buildNotifyHomeTemplates(
                sleepStartStr = sleepStartStr,
                sleepEndStr = sleepEndStr,
                nightsCount = state.recovery.consecutiveNightsDone.coerceAtLeast(3)
            )
        }
        AlertDialog(
            onDismissRequest = { showNotifyHomeDialog = false },
            containerColor = CardElevated,
            title = { Text("Notify Home (1-Tap Share)", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Send your protected daytime sleep window so nobody wakes you during recovery.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    templates.forEach { (audience, message) ->
                        val finalMessage = if (includeAttributionFooter) "$message\n\n$footerText" else message
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notify_home_template_${audience.lowercase().replace(" ", "_")}")
                                .clickable {
                                    AnalyticsTracker.track("notify_home_sent", mapOf("audience" to audience, "footer" to "$includeAttributionFooter"))
                                    ReceiptCardGenerator.shareTextMessage(context, "Notify $audience", finalMessage)
                                    showNotifyHomeDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = OledBlack,
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(audience, style = MaterialTheme.typography.labelLarge, color = SleepTeal)
                                Spacer(Modifier.height(4.dp))
                                Text(message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OledBlack,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include ShiftSleep footer", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                Text(
                                    text = footerText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = includeAttributionFooter,
                                onCheckedChange = { includeAttributionFooter = it },
                                colors = shiftSwitchColors(),
                                modifier = Modifier.testTag("notify_home_footer_toggle")
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showNotifyHomeDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    // Wake-Up Check-in Dialog (with Drowsy Driving Guardrail)
    if (showWakeCheckInDialog) {
        AlertDialog(
            onDismissRequest = { showWakeCheckInDialog = false },
            containerColor = CardElevated,
            title = { Text("Day Sleep Complete", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Rate your alertness now:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    AlertnessRatingSelector(
                        selected = wakeAlertness,
                        onSelect = { wakeAlertness = it }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { drowsyDrivingChecked = !drowsyDrivingChecked }
                    ) {
                        Checkbox(checked = drowsyDrivingChecked, onCheckedChange = { drowsyDrivingChecked = it })
                        Text(
                            text = "I feel too drowsy to drive safely",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AlertCoral
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWakeCheckInDialog = false
                        onEndDaySleep(wakeAlertness, drowsyDrivingChecked)
                    }
                ) {
                    Text("Save Sleep Log")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWakeCheckInDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
