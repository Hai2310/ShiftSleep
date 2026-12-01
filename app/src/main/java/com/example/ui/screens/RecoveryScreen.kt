package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.example.data.ReceiptCardGenerator
import com.example.domain.AnalyticsTracker
import com.example.domain.SleepAlgorithm
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.AlertnessRatingSelector
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.OneLineWhyCallout
import com.example.ui.components.SevenDaySleepBarChart
import com.example.ui.components.ShiftCard
import com.example.ui.components.shiftSliderColors
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMediumStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.TimeZone

/**
 * Recovery & 48-Hour Flip Plan Screen + 9:16 Night Shift Receipt Card Engine:
 * - 7-day Sleep Debt & Recovery Score details
 * - Manual sleep log entry + Drowsy Driving Guardrail check-in
 * - Step-by-step 48-Hour Circadian Flip Plan after consecutive night shifts
 * - 9:16 Night Shift Receipt live preview & 1-tap PNG Share with automatic PII redaction
 */
@Composable
fun RecoveryScreen(
    state: ShiftSleepUiState,
    onLogSleep: (Double, Int, Boolean) -> Unit,
    onFlipPlanViewed: () -> Unit
) {
    val context = LocalContext.current
    val tz = remember { TimeZone.getDefault() }
    val metrics = state.recovery

    // Strictly evaluate whether the LAST night of the night chain has ended
    val flipStatus = remember(state.shifts, state.nowEpochMs, tz) {
        SleepAlgorithm.evaluateFlipUnlockStatus(state.shifts, state.nowEpochMs, tz)
    }

    // 48h Flip Plan ONLY activates after the last night of the chain has ended
    val activeFlipPlan = remember(state.plan, flipStatus, metrics.sleepDebtHours, state.profile) {
        if (!flipStatus.unlocked) {
            null
        } else {
            state.plan?.flipPlan48h ?: flipStatus.lastNightShift?.let { lastNight ->
                SleepAlgorithm.build48HourFlipPlan(
                    lastNightShift = lastNight,
                    nightsCompleted = flipStatus.nightsInChain.coerceAtLeast(1),
                    sleepDebtHours = metrics.sleepDebtHours,
                    profile = state.profile,
                    tz = tz
                )
            }
        }
    }

    // Always build all 7 calendar days (missing days explicitly labeled "no log")
    val sevenDayTrend = remember(state.sleepLogs, state.nowEpochMs, tz) {
        SleepAlgorithm.buildSevenDaySleepTrend(state.sleepLogs, state.nowEpochMs, tz)
    }

    var showLogSleepDialog by remember { mutableStateOf(false) }
    var showReceiptPreviewDialog by remember { mutableStateOf(false) }
    var logHours by remember { mutableDoubleStateOf(6.5) }
    var logAlertness by remember { mutableIntStateOf(3) }
    var logDrowsy by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recovery & 48h Flip", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                    Text("7-day sleep debt & circadian reset", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = { showLogSleepDialog = true },
                    modifier = Modifier.testTag("log_manual_sleep_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SleepIce.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = SleepIce, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Sleep", color = SleepIce)
                }
            }
        }

        // 2 Core Recovery Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShiftCard(
                    modifier = Modifier.weight(1f),
                    borderColor = if (metrics.sleepDebtHours >= 4.0) AlertCoral.copy(alpha = 0.5f) else BorderHairline
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("7-DAY SLEEP DEBT", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${metrics.sleepDebtHours}h",
                            style = TabularHeroStyle,
                            color = if (metrics.sleepDebtHours >= 4.0) AlertCoral else TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Target: ${SleepAlgorithm.formatHours(state.profile.targetSleepMin / 60.0)}/day",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }

                ShiftCard(
                    modifier = Modifier.weight(1f),
                    borderColor = SleepIce.copy(alpha = 0.4f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("RECOVERY SCORE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${metrics.recoveryScore}",
                            style = TabularHeroStyle,
                            color = SleepIce
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Out of 100 • Avg Alertness ${metrics.avgAlertness}/5",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // 48-Hour Flip Plan Timeline (Strictly Locked Until Last Night Ends)
        if (flipStatus.unlocked && activeFlipPlan != null) {
            item {
                ShiftCard(borderColor = SleepTeal.copy(alpha = 0.45f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("48-HOUR FLIP PLAN", style = MaterialTheme.typography.labelLarge, color = SleepTeal)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SleepTeal.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${activeFlipPlan.nightsCompletedCount}x 12H NIGHTS",
                                    style = TabularSmallStyle,
                                    color = SleepTeal,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(activeFlipPlan.summaryLine, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)

                        activeFlipPlan.steps.forEach { step ->
                            val accent = when (step.accentType) {
                                "sleep" -> SleepIce
                                "light" -> ShiftAmber
                                else -> SleepTeal
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(NightSlate, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text(step.label, style = MaterialTheme.typography.labelLarge, color = accent)
                                Spacer(Modifier.height(2.dp))
                                Text(step.timeRangeText, style = TabularSmallStyle, color = TextPrimary)
                                Spacer(Modifier.height(6.dp))
                                OneLineWhyCallout(text = step.oneLineWhy, accentColor = accent)
                            }
                        }
                    }
                }
            }
        } else {
            item {
                ShiftCard(
                    containerColor = CardElevated,
                    borderColor = BorderHairline
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Flip plan locked",
                                tint = ShiftAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("48-HOUR FLIP PLAN • LOCKED", style = MaterialTheme.typography.labelLarge, color = ShiftAmber)
                        }
                        Text(
                            text = flipStatus.lockMessage,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.testTag("flip_plan_locked_message")
                        )
                        Text(
                            text = "Stay anchored to your daytime night-shift sleep rhythm until your final night ends so you don't fragment sleep mid-stretch.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Viral Engine: 9:16 Night Shift Receipt Card CTA (also unlocks strictly after last night ends)
        item {
            ShiftCard(
                containerColor = CardElevated,
                borderColor = if (flipStatus.unlocked) ShiftAmber.copy(alpha = 0.55f) else BorderHairline
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (flipStatus.unlocked) "NIGHT SHIFT RECEIPT • 9:16 STORY CARD" else "NIGHT SHIFT RECEIPT • LOCKED",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (flipStatus.unlocked) ShiftAmber else TextSecondary
                    )
                    Text(
                        text = if (flipStatus.unlocked) {
                            "${flipStatus.nightsInChain}x 12H NIGHTS DONE • SLEEP DEBT: ${metrics.sleepDebtHours}H • RECOVERY: ${metrics.recoveryScore}/100 • 48H FLIP PLAN ACTIVE"
                        } else {
                            flipStatus.lockMessage
                        },
                        style = TabularSmallStyle,
                        color = if (flipStatus.unlocked) TextPrimary else TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = SleepTeal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Auto-redacts hospital, unit name, and exact shift dates before sharing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SleepTeal
                        )
                    }
                    Button(
                        onClick = {
                            onFlipPlanViewed()
                            showReceiptPreviewDialog = true
                        },
                        enabled = flipStatus.unlocked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("preview_receipt_card_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ShiftAmber,
                            contentColor = NightSlate,
                            disabledContainerColor = CardSurface,
                            disabledContentColor = TextMuted
                        )
                    ) {
                        Icon(
                            imageVector = if (flipStatus.unlocked) Icons.Default.Share else Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (flipStatus.unlocked) "Preview & Share 9:16 Receipt" else flipStatus.lockMessage,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Full 7-Day Sleep Trend Bar Chart + 7-Day Log List (always 7 days, missing days = "no log")
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("7-DAY SLEEP TREND", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text(
                            text = "Dashed line = ${SleepAlgorithm.formatHours(state.profile.targetSleepMin / 60.0)} target",
                            style = MaterialTheme.typography.labelSmall,
                            color = SleepIce
                        )
                    }
                    SevenDaySleepBarChart(
                        entries = sevenDayTrend,
                        targetHours = state.profile.targetSleepMin / 60.0
                    )
                    HorizontalDivider(color = BorderHairline)
                    sevenDayTrend.reversed().forEach { entry ->
                        val log = entry.log
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (log != null) {
                                    "${entry.fullDayLabel} • ${SleepAlgorithm.formatHours(log.durationMin / 60.0)}"
                                } else {
                                    "${entry.fullDayLabel} • no log"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (log != null) TextPrimary else TextMuted
                            )
                            Text(
                                text = if (log != null) "Alert ${log.alertnessRating}/5" else "no log",
                                style = TabularSmallStyle,
                                color = when {
                                    log == null -> TextMuted
                                    log.alertnessRating <= 2L -> AlertCoral
                                    else -> SleepIce
                                }
                            )
                        }
                    }
                }
            }
        }

        item { MedicalDisclaimerFooter() }
    }

    // True 9:16 (1080x1920) Receipt Card PNG Preview Dialog
    if (showReceiptPreviewDialog && flipStatus.unlocked) {
        val anchorTxt = SleepAlgorithm.formatHours(activeFlipPlan?.anchorSleepHours ?: 4.0)
        val receiptMetrics = metrics.copy(consecutiveNightsDone = flipStatus.nightsInChain.coerceAtLeast(1))
        val previewBitmap = remember(receiptMetrics, activeFlipPlan, anchorTxt, state.plan, tz) {
            ReceiptCardGenerator.renderNightShiftReceiptBitmap(
                metrics = receiptMetrics,
                flipPlanActive = activeFlipPlan != null,
                anchorHoursText = anchorTxt,
                plan = state.plan,
                tz = tz
            )
        }
        AlertDialog(
            onDismissRequest = { showReceiptPreviewDialog = false },
            containerColor = CardElevated,
            title = { Text("9:16 Receipt Preview (1080×1920)", color = TextPrimary) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "True 9:16 Night Shift Receipt PNG preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("receipt_preview_9x16_image")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AnalyticsTracker.track("share_card_generated", mapOf("type" to "night_shift_receipt_9x16"))
                        ReceiptCardGenerator.shareReceiptBitmap(context, previewBitmap)
                        showReceiptPreviewDialog = false
                    },
                    modifier = Modifier.testTag("share_receipt_png_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ShiftAmber, contentColor = NightSlate)
                ) {
                    Text("Share 9:16 PNG", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReceiptPreviewDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    // Manual Sleep Log Dialog (with Drowsy Driving Guardrail)
    if (showLogSleepDialog) {
        AlertDialog(
            onDismissRequest = { showLogSleepDialog = false },
            containerColor = CardElevated,
            title = { Text("Log Sleep Manually", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Duration: ${SleepAlgorithm.formatHours(logHours)}", style = TabularMediumStyle, color = SleepIce)
                    Slider(
                        value = logHours.toFloat(),
                        onValueChange = { logHours = (it * 2).toInt() / 2.0 },
                        valueRange = 1.5f..11.0f,
                        colors = shiftSliderColors()
                    )
                    Text("Wake-Up Alertness", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    AlertnessRatingSelector(selected = logAlertness, onSelect = { logAlertness = it })
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { logDrowsy = !logDrowsy }
                    ) {
                        Checkbox(checked = logDrowsy, onCheckedChange = { logDrowsy = it })
                        Text("I feel unsafe / drowsy driving after shift", style = MaterialTheme.typography.bodyMedium, color = AlertCoral)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLogSleep(logHours, logAlertness, logDrowsy)
                        showLogSleepDialog = false
                    },
                    modifier = Modifier.testTag("save_manual_sleep_button")
                ) {
                    Text("Save Sleep")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogSleepDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
