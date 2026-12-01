package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.ComputedSleepPlan
import com.example.domain.DailySleepTrendEntry
import com.example.domain.SleepAlgorithm
import com.example.domain.SleepLog
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NightSlate
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-contrast ShiftSleep Surface Card with thin #222E3C hairline border
 * and optional restrained instrument-grade radial top accent glow.
 */
@Composable
fun ShiftCard(
    modifier: Modifier = Modifier,
    containerColor: Color = CardSurface,
    borderColor: Color = BorderHairline,
    glowColor: Color? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        if (glowColor != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.88f, 0f),
                                radius = size.width * 0.85f
                            )
                        )
                    }
            ) {
                content()
            }
        } else {
            content()
        }
    }
}

/**
 * Single-line responsive tabular hero time display ("08:30 – 15:30") that adapts smoothly
 * to compact phones (360dp) without wrapping onto 2 lines.
 */
@Composable
fun ResponsiveHeroTimeText(
    text: String,
    color: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fontSize = when {
            maxWidth < 290.dp -> 26.sp
            maxWidth < 330.dp -> 30.sp
            else -> 34.sp
        }
        Text(
            text = text,
            style = TabularHeroStyle.copy(
                fontSize = fontSize,
                lineHeight = (fontSize.value + 6f).sp
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Cohesive ShiftSleep Dark-Mode FilterChip, Switch, Slider, and TextField colors.
 */
@Composable
fun ShiftFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    accentColor: Color = SleepIce,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        },
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = CardElevated,
            labelColor = TextSecondary,
            selectedContainerColor = accentColor.copy(alpha = 0.18f),
            selectedLabelColor = accentColor
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = BorderHairline,
            selectedBorderColor = accentColor.copy(alpha = 0.75f),
            borderWidth = 1.dp,
            selectedBorderWidth = 1.5.dp
        )
    )
}

@Composable
fun shiftSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = NightSlate,
    checkedTrackColor = SleepIce,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = CardElevated,
    uncheckedBorderColor = BorderHairline
)

@Composable
fun shiftSliderColors() = SliderDefaults.colors(
    thumbColor = SleepIce,
    activeTrackColor = SleepIce,
    inactiveTrackColor = BorderHairline
)

@Composable
fun shiftTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SleepIce,
    unfocusedBorderColor = BorderHairline,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = SleepIce,
    unfocusedLabelColor = TextSecondary,
    cursorColor = SleepIce
)

/**
 * Mandatory 1-Line Why callout attached to every sleep, nap, caffeine, and light recommendation.
 */
@Composable
fun OneLineWhyCallout(
    text: String,
    accentColor: Color = SleepIce,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary.copy(alpha = 0.92f)
        )
    }
}

/**
 * Visual 24-Hour Unified Shift Timeline Bar (Shift -> Commute -> Main Sleep -> Caffeine Cutoff)
 * with live "NOW" indicator needle and 6-hour grid lines.
 */
@Composable
fun UnifiedShiftTimelineBar(
    plan: ComputedSleepPlan,
    tz: TimeZone,
    nowEpochMs: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier
) {
    fun hourFraction(epochMs: Long): Float {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = epochMs }
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (mins / 1440f).coerceIn(0f, 1f)
    }

    val shift = plan.activeOrNextShift
    val sleepStartF = hourFraction(plan.mainSleep.startEpochMs)
    val sleepEndF = hourFraction(plan.mainSleep.endEpochMs)
    val caffF = hourFraction(plan.caffeineCutoff.cutoffEpochMs)
    val nowF = hourFraction(nowEpochMs)
    val nap = plan.preShiftNap

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CardElevated)
        ) {
            val w = size.width
            val h = size.height

            // Subtle 6h vertical grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { tick ->
                drawLine(
                    color = BorderHairline.copy(alpha = 0.7f),
                    start = Offset(tick * w, 0f),
                    end = Offset(tick * w, h),
                    strokeWidth = 1.dp.toPx()
                )
            }

            fun drawWrapSegment(startF: Float, endF: Float, color: Color) {
                val topPad = 6.dp.toPx()
                val segH = h - topPad * 2
                val radius = CornerRadius(6.dp.toPx())
                if (endF >= startF) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(startF * w, topPad),
                        size = Size(((endF - startF) * w).coerceAtLeast(6.dp.toPx()), segH),
                        cornerRadius = radius
                    )
                } else {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(startF * w, topPad),
                        size = Size((1f - startF) * w, segH),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, topPad),
                        size = Size(endF * w, segH),
                        cornerRadius = radius
                    )
                }
            }

            // Shift block (Amber)
            if (shift != null && shift.shiftType != "off") {
                drawWrapSegment(
                    hourFraction(shift.startEpochMs),
                    hourFraction(shift.endEpochMs),
                    ShiftAmber.copy(alpha = 0.85f)
                )
            }

            // Main Sleep block (Ice Blue)
            drawWrapSegment(sleepStartF, sleepEndF, SleepIce)

            // Pre-Shift Nap block (Teal)
            if (nap != null) {
                drawWrapSegment(hourFraction(nap.startEpochMs), hourFraction(nap.endEpochMs), SleepTeal)
            }

            // Caffeine Cutoff vertical marker (Coral)
            val caffX = caffF * w
            drawLine(
                color = AlertCoral,
                start = Offset(caffX, 2.dp.toPx()),
                end = Offset(caffX, h - 2.dp.toPx()),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Live NOW needle (Crisp White with subtle top cap)
            val nowX = nowF * w
            drawLine(
                color = TextPrimary,
                start = Offset(nowX, 0f),
                end = Offset(nowX, h),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = TextPrimary,
                radius = 3.5.dp.toPx(),
                center = Offset(nowX, 4.dp.toPx())
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { tick ->
                Text(text = tick, style = TabularSmallStyle.copy(fontSize = 11.sp), color = TextMuted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TimelineLegendDot("Shift", ShiftAmber)
            TimelineLegendDot("Sleep", SleepIce)
            if (nap != null) TimelineLegendDot("Nap", SleepTeal)
            TimelineLegendDot("Caffeine", AlertCoral)
            TimelineLegendDot("Now", TextPrimary)
        }
    }
}

@Composable
private fun TimelineLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

/**
 * Precision Instrument Countdown Ring for Pre-Shift Nap Timer.
 */
@Composable
fun NapCountdownRing(
    progress: Float,
    formattedTime: String,
    subtitle: String,
    running: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "nap_ring_progress"
    )
    Box(
        modifier = modifier.size(216.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension / 2f - 2.dp.toPx()

            // Precision 24-tick instrument dial around outer rim
            for (i in 0 until 24) {
                val angleRad = Math.toRadians((i * 15.0) - 90.0)
                val isMajor = i % 6 == 0
                val innerR = outerR - if (isMajor) 7.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = if (isMajor) TextMuted else BorderHairline,
                    start = Offset(
                        center.x + (innerR * cos(angleRad)).toFloat(),
                        center.y + (innerR * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (outerR * cos(angleRad)).toFloat(),
                        center.y + (outerR * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Track
            drawArc(
                color = CardElevated,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active progress arc
            drawArc(
                color = if (running) SleepTeal else SleepIce,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formattedTime,
                style = TabularHeroStyle.copy(fontSize = 40.sp, lineHeight = 44.sp),
                color = TextPrimary,
                modifier = Modifier.testTag("nap_timer_countdown")
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (running) SleepTeal else TextSecondary
            )
        }
    }
}

/**
 * Full 7-Day Sleep Duration Bar Chart vs Personal Target Line for Recovery Screen.
 * Always renders all 7 calendar days; missing days render as subtle hollow slots labeled "no log".
 */
@Composable
fun SevenDaySleepBarChart(
    entries: List<DailySleepTrendEntry>,
    targetHours: Double,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return

    val maxLogged = entries.mapNotNull { it.log?.durationMin?.div(60.0) }.maxOrNull() ?: 0.0
    val maxHours = maxOf(10.0, targetHours + 1.5, maxLogged)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / entries.size.coerceAtLeast(1)
            val barW = (slotW * 0.46f).coerceIn(14.dp.toPx(), 30.dp.toPx())

            // Target sleep dashed horizontal line
            val targetY = h * (1f - (targetHours / maxHours).toFloat().coerceIn(0.1f, 0.95f))
            drawLine(
                color = SleepIce.copy(alpha = 0.65f),
                start = Offset(0f, targetY),
                end = Offset(w, targetY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            entries.forEachIndexed { index, entry ->
                val left = index * slotW + (slotW - barW) / 2f
                val log = entry.log
                if (log == null) {
                    // Explicit hollow baseline slot for missing "no log" day
                    val slotH = 10.dp.toPx()
                    drawRoundRect(
                        color = BorderHairline.copy(alpha = 0.7f),
                        topLeft = Offset(left, h - slotH),
                        size = Size(barW, slotH),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                } else {
                    val hrs = log.durationMin / 60.0
                    val barH = (h * (hrs / maxHours).toFloat()).coerceAtLeast(6.dp.toPx())
                    val barColor = when {
                        hrs >= targetHours - 0.5 -> SafeEmerald
                        hrs >= 5.5 -> SleepIce
                        else -> AlertCoral
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            entries.forEach { entry ->
                val log = entry.log
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (log != null) String.format(java.util.Locale.US, "%.1fh", log.durationMin / 60.0) else "no log",
                        style = TabularSmallStyle.copy(fontSize = 10.sp),
                        color = if (log != null) TextPrimary else TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = entry.shortDayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Honest Tight Turnaround Warning (<5h) — never labeled "Optimal".
 */
@Composable
fun TightTurnaroundBanner(message: String) {
    ShiftCard(
        containerColor = AlertCoral.copy(alpha = 0.12f),
        borderColor = AlertCoral.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Tight turnaround warning",
                tint = AlertCoral,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "TIGHT TURNAROUND (< 5H)",
                    style = MaterialTheme.typography.labelLarge,
                    color = AlertCoral
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

/**
 * Lock Screen Live Activity / Ongoing Notification Preview Card.
 */
@Composable
fun LockScreenLivePreview(
    badgeLabel: String,
    countdownText: String,
    subtext: String,
    accentColor: Color = SleepTeal,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF06090D),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Lock screen timer active",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = badgeLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                    Text(
                        text = subtext,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = countdownText,
                style = TabularSmallStyle.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }
    }
}

/**
 * 1-Tap Alertness Rating Bar (1 to 5) with 48dp+ touch targets and centered alignment.
 */
@Composable
fun AlertnessRatingSelector(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val labels = listOf("1\nUnsafe", "2\nFoggy", "3\nOkay", "4\nAlert", "5\nSharp")
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        (1..5).forEach { rating ->
            val isSelected = selected == rating
            val accent = when (rating) {
                1 -> AlertCoral
                2 -> ShiftAmber
                else -> SleepTeal
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .testTag("alertness_rating_$rating")
                    .clickable { onSelect(rating) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) accent.copy(alpha = 0.22f) else CardElevated,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) accent else BorderHairline
                )
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(2.dp)) {
                    Text(
                        text = labels[rating - 1],
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) TextPrimary else TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Mandatory Non-SaMD Medical Disclaimer Footer on all sleep/caffeine/light screens.
 * Minimum 12sp, color #94A3B8 (TextSecondary), never hidden.
 */
@Composable
fun MedicalDisclaimerFooter(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 18.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Sleep hygiene notice",
            tint = TextSecondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.medical_disclaimer),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = TextSecondary
        )
    }
}

/**
 * Caffeine cutoff pill used on Home & Onboarding Aha screens.
 */
@Composable
fun CaffeineCutoffRow(
    cutoffEpochMs: Long,
    oneLineWhy: String,
    tz: TimeZone
) {
    ShiftCard(glowColor = AlertCoral.copy(alpha = 0.6f)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Coffee,
                        contentDescription = "Caffeine cutoff",
                        tint = AlertCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Last Caffeine Cutoff",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Text(
                    text = SleepAlgorithm.formatTime(cutoffEpochMs, tz),
                    style = TabularSmallStyle.copy(fontWeight = FontWeight.Bold),
                    color = AlertCoral
                )
            }
            Spacer(Modifier.height(8.dp))
            OneLineWhyCallout(text = oneLineWhy, accentColor = AlertCoral)
        }
    }
}
