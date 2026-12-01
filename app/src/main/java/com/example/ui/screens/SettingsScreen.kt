package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.ReceiptCardGenerator
import com.example.data.signOutUser
import com.example.domain.SleepAlgorithm
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.ShiftCard
import com.example.ui.components.shiftSliderColors
import com.example.ui.components.shiftSwitchColors
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.TimeZone

/**
 * Settings & Store Compliance Screen:
 * - Sleep target, commute, prep, wind-down, caffeine buffer sliders
 * - Strictly 4 anti-annoyance notification toggles + Sunglasses reminder
 * - Optional Health Connect sync (app works fully with manual entry when declined)
 * - Manage Pro / Restore Purchases / Privacy Policy / Terms of Service
 * - Export JSON Data, Sign Out (NonCancellable), and Permanent Delete Account & All Data
 */
@Composable
fun SettingsScreen(
    state: ShiftSleepUiState,
    onUpdateSetting: (Map<String, Any>) -> Unit,
    onOpenPaywall: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onExportJson: suspend () -> String,
    onDeleteAccount: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val p = state.profile

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var legalDialogTitle by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Text("${p.role} • ${TimeZone.getDefault().id}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        // Subscription & Restore Purchases
        item {
            ShiftCard(borderColor = SleepIce.copy(alpha = 0.4f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("PLAN TIER", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(
                                text = when (p.planTier) {
                                    "pro_trial" -> "ShiftSleep Pro (7-Day Trial)"
                                    "pro" -> "ShiftSleep Pro Active"
                                    else -> "ShiftSleep Free"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = SleepIce
                            )
                        }
                        if (p.proBonusDays > 0) {
                            Text("+${p.proBonusDays}d bonus", style = TabularSmallStyle, color = SleepTeal)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenPaywall("settings") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_manage_pro_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (p.planTier == "free") "Try Pro 7 Days" else "View Plan")
                        }
                        OutlinedButton(
                            onClick = onRestorePurchases,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_restore_purchases_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Text("Restore Purchases", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Sleep Algorithm Parameters
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SLEEP ALGORITHM TIMINGS", style = MaterialTheme.typography.labelMedium, color = SleepIce)

                    SettingSliderRow(
                        label = "Target Sleep",
                        value = (p.targetSleepMin / 60f),
                        range = 6f..10f,
                        formatValue = { hrs -> SleepAlgorithm.formatHours(((hrs * 2).toInt() / 2.0)) },
                        onValueChangeFinished = { hrs ->
                            onUpdateSetting(mapOf("targetSleepMin" to ((hrs * 2).toInt() * 30L).coerceIn(360L, 600L)))
                        }
                    )
                    SettingSliderRow(
                        label = "One-Way Commute",
                        value = p.commuteMin.toFloat(),
                        range = 0f..90f,
                        formatValue = { mins -> "${((mins / 5).toInt() * 5)}m" },
                        onValueChangeFinished = { mins ->
                            onUpdateSetting(mapOf("commuteMin" to ((mins / 5).toInt() * 5L).coerceIn(0L, 180L)))
                        }
                    )
                    SettingSliderRow(
                        label = "Pre-Shift Prep",
                        value = p.prepMin.toFloat(),
                        range = 15f..120f,
                        formatValue = { mins -> "${((mins / 5).toInt() * 5)}m" },
                        onValueChangeFinished = { mins ->
                            onUpdateSetting(mapOf("prepMin" to ((mins / 5).toInt() * 5L).coerceIn(0L, 180L)))
                        }
                    )
                    SettingSliderRow(
                        label = "Post-Shift Wind-Down",
                        value = p.windDownMin.toFloat(),
                        range = 10f..90f,
                        formatValue = { mins -> "${((mins / 5).toInt() * 5)}m" },
                        onValueChangeFinished = { mins ->
                            onUpdateSetting(mapOf("windDownMin" to ((mins / 5).toInt() * 5L).coerceIn(0L, 180L)))
                        }
                    )
                    SettingSliderRow(
                        label = "Caffeine Buffer",
                        value = (p.caffeineBufferMin / 60f),
                        range = 6f..10f,
                        formatValue = { hrs -> SleepAlgorithm.formatHours(hrs.toInt().toDouble()) },
                        onValueChangeFinished = { hrs ->
                            onUpdateSetting(mapOf("caffeineBufferMin" to (hrs.toInt() * 60L).coerceIn(360L, 600L)))
                        }
                    )
                }
            }
        }

        // Anti-Annoyance Notification Controls (Strictly 4 types)
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SHIFT NOTIFICATIONS (4 ONLY, ZERO PROMO SPAM)", style = MaterialTheme.typography.labelSmall, color = SleepTeal)
                    ToggleRow("1. Main Sleep Window Approaching", p.notifyMainSleep) {
                        onUpdateSetting(mapOf("notifyMainSleep" to it))
                    }
                    ToggleRow("2. Pre-Shift Nap Reminder", p.notifyPreShiftNap) {
                        onUpdateSetting(mapOf("notifyPreShiftNap" to it))
                    }
                    ToggleRow("3. Wake-Up & Prep Alarm", p.notifyWakeAlarm) {
                        onUpdateSetting(mapOf("notifyWakeAlarm" to it))
                    }
                    ToggleRow("4. Last Caffeine Cutoff", p.notifyCaffeineCutoff) {
                        onUpdateSetting(mapOf("notifyCaffeineCutoff" to it))
                    }
                    ToggleRow("07:00 AM Drive-Home Sunglasses Cue", p.sunglassesReminder) {
                        onUpdateSetting(mapOf("sunglassesReminder" to it))
                    }
                    ToggleRow("Health Connect Sync (Optional)", p.healthConnectEnabled) {
                        onUpdateSetting(mapOf("healthConnectEnabled" to it))
                    }
                }
            }
        }

        // Privacy, Data Export, Legal & Account Controls
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PRIVACY, DATA & LEGAL", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(
                        text = "ShiftSleep never sells health or roster data and includes zero ad-tracking SDKs on sleep screens.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val json = onExportJson()
                                ReceiptCardGenerator.shareJsonExport(context, json)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_json_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Text("Export My Data (JSON)", color = TextPrimary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { legalDialogTitle = "Privacy Policy" },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Text("Privacy Policy", color = TextSecondary)
                        }
                        OutlinedButton(
                            onClick = { legalDialogTitle = "Terms of Service" },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Text("Terms", color = TextSecondary)
                        }
                    }

                    OutlinedButton(
                        onClick = { signOutUser(credentialManager, scope) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Text("Sign Out", color = TextPrimary)
                    }

                    Button(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertCoral.copy(alpha = 0.16f),
                            contentColor = AlertCoral
                        ),
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f))
                    ) {
                        Text("Delete Account & All Data Permanently", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item { MedicalDisclaimerFooter() }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CardElevated,
            title = { Text("Delete Account & All Data?", color = AlertCoral) },
            text = {
                Text(
                    text = "This permanently deletes your profile, work roster shifts, sleep logs, and nap history from ShiftSleep. This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCoral, contentColor = NightSlate)
                ) {
                    Text("Delete Permanently", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (legalDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { legalDialogTitle = null },
            containerColor = CardElevated,
            title = { Text(legalDialogTitle ?: "", color = TextPrimary) },
            text = {
                Text(
                    text = if (legalDialogTitle == "Privacy Policy") {
                        "ShiftSleep stores only your roster shifts, sleep logs, nap ratings, and anonymous crew streak counts to calculate your sleep plan. Roster photos sent to AI Roster Scan are processed to extract shift times and are never stored or sold. You may export or permanently delete all data anytime from Settings."
                    } else {
                        "ShiftSleep is a general sleep hygiene and shift scheduling tool — NOT a medical device (non-SaMD). It does not diagnose Shift Work Sleep Disorder or insomnia, nor prescribe medications or melatonin dosages. Subscriptions renew via Google Play unless cancelled 24 hours prior."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(onClick = { legalDialogTitle = null }) {
                    Text("Close", color = SleepIce)
                }
            }
        )
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatValue: (Float) -> String,
    onValueChangeFinished: (Float) -> Unit
) {
    var localValue by remember(value) { mutableStateOf(value) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(formatValue(localValue), style = TabularSmallStyle, color = SleepIce)
        }
        Slider(
            value = localValue,
            onValueChange = { localValue = it },
            valueRange = range,
            colors = shiftSliderColors(),
            onValueChangeFinished = { onValueChangeFinished(localValue) }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = shiftSwitchColors())
    }
}
