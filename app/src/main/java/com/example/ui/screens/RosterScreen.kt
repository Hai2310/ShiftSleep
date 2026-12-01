package com.example.ui.screens

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.Shift
import com.example.domain.ShiftTemplateType
import com.example.domain.SleepAlgorithm
import com.example.ui.RosterScanUiState
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.ShiftCard
import com.example.ui.components.ShiftFilterChip
import com.example.ui.components.shiftTextFieldColors
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Calendar
import java.util.TimeZone

/**
 * Roster-First Schedule Screen:
 * - Zero-permission Android Photo Picker -> Firebase AI Logic (gemini-3.8-flash) Vision OCR Scan
 * - Messy Text Paste Parser with overlap & missing-day warnings
 * - All 7 Shift Templates (12h Nights, 12h Days, Rotating, 24/48, 3x8h, 4-on/3-off, Panama 2-2-3)
 * - 1-tap edit on any single shift cell -> instant sleep plan recalculation
 */
@Composable
fun RosterScreen(
    state: ShiftSleepUiState,
    scanState: RosterScanUiState,
    onScanPhotoBitmap: (android.graphics.Bitmap) -> Unit,
    onParsePastedText: (String) -> Unit,
    onConfirmScanned: () -> Unit,
    onDismissScanned: () -> Unit,
    onApplyTemplate: (ShiftTemplateType) -> Unit,
    onSaveSingleShift: (String?, Long, Long, String, String) -> Unit,
    onDeleteShift: (String) -> Unit
) {
    val context = LocalContext.current
    val tz = remember { TimeZone.getDefault() }

    var showPasteDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var editingShift by remember { mutableStateOf<Shift?>(null) }
    var creatingNewShift by remember { mutableStateOf(false) }
    var pasteInput by remember { mutableStateOf("Mon 19:00-07:00 ICU\nTue 7p-7a\nWed Night\nThu OFF\nFri OFF") }

    // Zero-permission Google Play Policy compliant Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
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
                onScanPhotoBitmap(bitmap)
            } catch (_: Exception) {
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Work Roster", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                    Text(
                        text = "Change any single shift — sleep, nap & caffeine recalculate instantly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { creatingNewShift = true },
                    modifier = Modifier.testTag("add_single_shift_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add shift", tint = SleepIce)
                }
            }
        }

        // Prominent 4-Second Roster Scan & Paste Actions
        item {
            ShiftCard(
                borderColor = SleepIce.copy(alpha = 0.45f),
                glowColor = SleepIce
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("4-SECOND ROSTER IMPORT", style = MaterialTheme.typography.labelSmall, color = SleepIce)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !scanState.scanning,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("ai_scan_roster_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SleepIce, contentColor = NightSlate)
                        ) {
                            if (scanState.scanning) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = NightSlate, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Photo Scan", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("paste_roster_text_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, tint = SleepTeal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste Text", color = TextPrimary)
                        }
                    }

                    OutlinedButton(
                        onClick = { showTemplatesDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("choose_shift_template_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Text(
                            text = "Load Shift Template (12h Nights, Rotating, 24/48, Panama...)",
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "Photos are used strictly to extract shift times and are never stored or sold.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Scan error feedback
        if (scanState.errorMessage != null) {
            item {
                ShiftCard(
                    containerColor = AlertCoral.copy(alpha = 0.12f),
                    borderColor = AlertCoral
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = "Scan error", tint = AlertCoral)
                        Spacer(Modifier.width(10.dp))
                        Text(scanState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }

        // 1-Tap Confirmation Card for AI Scan or Messy Paste
        if (scanState.pendingResult != null) {
            item {
                val res = scanState.pendingResult
                ShiftCard(
                    containerColor = CardElevated,
                    borderColor = SleepTeal
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "CONFIRM ${res.drafts.size} EXTRACTED SHIFTS (${res.source.uppercase()})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SleepTeal
                        )
                        res.warnings.forEach { warn ->
                            Text("• $warn", style = MaterialTheme.typography.labelSmall, color = ShiftAmber)
                        }
                        res.drafts.take(7).forEach { draft ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${SleepAlgorithm.formatShortDay(draft.startEpochMs, tz)} • ${draft.shiftType.uppercase()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (draft.hasOverlapConflict) AlertCoral else TextPrimary
                                )
                                Text(
                                    text = if (draft.shiftType == "off") "OFF" else "${SleepAlgorithm.formatTime(draft.startEpochMs, tz)}–${SleepAlgorithm.formatTime(draft.endEpochMs, tz)}",
                                    style = TabularSmallStyle,
                                    color = TextSecondary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissScanned,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel", color = TextSecondary)
                            }
                            Button(
                                onClick = onConfirmScanned,
                                enabled = res.drafts.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("confirm_scanned_roster_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = SleepTeal, contentColor = NightSlate)
                            ) {
                                Text("Confirm 1-Tap", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Current Roster List
        item {
            Text(
                text = "ACTIVE SCHEDULE (${state.shifts.size} DAYS)",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.shifts.isEmpty()) {
            item {
                ShiftCard {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No shifts on your roster yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap AI Photo Scan, Paste Text, or Load Shift Template above to generate your sleep windows.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(state.shifts, key = { it.id.ifBlank { "${it.startEpochMs}" } }) { shift ->
                val accent = when (shift.shiftType) {
                    "night" -> SleepIce
                    "h24" -> AlertCoral
                    "day" -> ShiftAmber
                    else -> SleepTeal
                }
                val typeLabel = when (shift.shiftType) {
                    "night" -> "12H NIGHT"
                    "h24" -> "24H TOUR"
                    "day" -> "DAY SHIFT"
                    else -> "DAY OFF"
                }

                ShiftCard(
                    modifier = Modifier
                        .testTag("shift_card_${shift.id}")
                        .clickable { editingShift = shift }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(40.dp)
                                    .background(accent, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = SleepAlgorithm.formatShortDay(shift.startEpochMs, tz),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (shift.shiftType == "off") "Recovery / Off Day"
                                    else "${SleepAlgorithm.formatTime(shift.startEpochMs, tz)} – ${SleepAlgorithm.formatTime(shift.endEpochMs, tz)}",
                                    style = TabularSmallStyle,
                                    color = TextSecondary
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = typeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            IconButton(
                                onClick = { if (shift.id.isNotBlank()) onDeleteShift(shift.id) },
                                modifier = Modifier.testTag("delete_shift_${shift.id}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete shift", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Paste Text Dialog
    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = CardElevated,
            title = { Text("Paste Roster Text", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste from Kronos, UKG, hospital email, or text message:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { pasteInput = it },
                        minLines = 4,
                        maxLines = 8,
                        colors = shiftTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_dialog_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onParsePastedText(pasteInput)
                        showPasteDialog = false
                    },
                    modifier = Modifier.testTag("paste_dialog_parse_button")
                ) {
                    Text("Parse Shifts")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // 7 Shift Templates Dialog
    if (showTemplatesDialog) {
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            containerColor = CardElevated,
            title = { Text("Select Shift Template", color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShiftTemplateType.entries.forEach { template ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onApplyTemplate(template)
                                    showTemplatesDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = NightSlate,
                            border = BorderStroke(1.dp, BorderHairline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(template.label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Text(template.subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTemplatesDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    // Edit or Add Single Shift Dialog
    if (editingShift != null || creatingNewShift) {
        val current = editingShift
        val initialStartCal = remember(current) {
            Calendar.getInstance(tz).apply {
                timeInMillis = current?.startEpochMs ?: System.currentTimeMillis()
                if (current == null) {
                    set(Calendar.HOUR_OF_DAY, 19)
                    set(Calendar.MINUTE, 0)
                }
            }
        }
        var selectedType by remember(current) { mutableStateOf(current?.shiftType ?: "night") }
        var startHour by remember(current) { mutableIntStateOf(initialStartCal.get(Calendar.HOUR_OF_DAY)) }
        var durationHours by remember(current) {
            mutableIntStateOf(
                if (current != null) ((current.endEpochMs - current.startEpochMs) / 3_600_000L).toInt().coerceIn(4, 24)
                else 12
            )
        }
        var dayOffset by remember(current) { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = {
                editingShift = null
                creatingNewShift = false
            },
            containerColor = CardElevated,
            title = { Text(if (current == null) "Add Shift" else "Edit Shift", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Shift Type", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("night" to "Night", "day" to "Day", "h24" to "24h", "off" to "Off").forEach { (key, lbl) ->
                            ShiftFilterChip(
                                selected = selectedType == key,
                                onClick = {
                                    selectedType = key
                                    when (key) {
                                        "night" -> { startHour = 19; durationHours = 12 }
                                        "day" -> { startHour = 7; durationHours = 12 }
                                        "h24" -> { startHour = 7; durationHours = 24 }
                                        "off" -> { startHour = 8; durationHours = 8 }
                                    }
                                },
                                label = lbl,
                                accentColor = SleepIce
                            )
                        }
                    }

                    if (selectedType != "off") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Start Hour: ${String.format("%02d:00", startHour)}", style = TabularSmallStyle, color = TextPrimary)
                            Row {
                                TextButton(onClick = { startHour = (startHour + 23) % 24 }) { Text("-1h") }
                                TextButton(onClick = { startHour = (startHour + 1) % 24 }) { Text("+1h") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Duration: ${durationHours}h", style = TabularSmallStyle, color = TextPrimary)
                            Row {
                                TextButton(onClick = { durationHours = (durationHours - 1).coerceAtLeast(4) }) { Text("-1h") }
                                TextButton(onClick = { durationHours = (durationHours + 1).coerceAtMost(24) }) { Text("+1h") }
                            }
                        }
                    }

                    if (current == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Day Offset: +${dayOffset}d from today", style = TabularSmallStyle, color = TextPrimary)
                            Row {
                                TextButton(onClick = { dayOffset = (dayOffset - 1).coerceAtLeast(0) }) { Text("-1d") }
                                TextButton(onClick = { dayOffset = (dayOffset + 1).coerceAtMost(14) }) { Text("+1d") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cal = (initialStartCal.clone() as Calendar).apply {
                            if (current == null) add(Calendar.DAY_OF_YEAR, dayOffset)
                            set(Calendar.HOUR_OF_DAY, startHour)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val sMs = cal.timeInMillis
                        val eMs = sMs + durationHours * 3_600_000L
                        onSaveSingleShift(current?.id, sMs, eMs, selectedType, current?.unitLabel ?: "Manual")
                        editingShift = null
                        creatingNewShift = false
                    },
                    modifier = Modifier.testTag("save_shift_dialog_button")
                ) {
                    Text("Save & Recalculate")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    editingShift = null
                    creatingNewShift = false
                }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
