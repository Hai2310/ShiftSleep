package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.domain.ComputedSleepPlan
import com.example.domain.RecoveryMetrics
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.TimeZone

/**
 * Generates a high-contrast true 9:16 (1080x1920) "Night Shift Receipt" PNG share card.
 * Includes big numbers, a mini 24h shift/sleep/caffeine timeline graphic, and a small shiftsleep.app watermark.
 * PRIVACY GUARANTEE: Automatically omits hospital names, unit labels, and shift dates.
 */
object ReceiptCardGenerator {

    fun renderNightShiftReceiptBitmap(
        metrics: RecoveryMetrics,
        flipPlanActive: Boolean,
        anchorHoursText: String,
        plan: ComputedSleepPlan? = null,
        tz: TimeZone = TimeZone.getDefault()
    ): Bitmap {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Deep OLED Night Slate background with subtle ambient radial glow
        canvas.drawColor(Color.parseColor("#0B0F14"))
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                width * 0.82f,
                240f,
                760f,
                intArrayOf(Color.parseColor("#2E38BDF8"), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#141B24") }
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0E141C") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#222E3C")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val cardRect = RectF(64f, 136f, width - 64f, height - 136f)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        // Amber top accent bar
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
        canvas.drawRoundRect(RectF(126f, 196f, 240f, 208f), 6f, 6f, accentPaint)

        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val sansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val sansNormal = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

        val amberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 34f
            typeface = monoBold
            letterSpacing = 0.14f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 86f
            typeface = sansBold
        }
        val bigMetricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 112f
            typeface = monoBold
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 30f
            typeface = sansNormal
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 24f
            typeface = monoBold
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#222E3C")
            strokeWidth = 3f
        }

        // Top badge & giant headline
        canvas.drawText("NIGHT SHIFT RECEIPT", 126f, 278f, amberPaint)
        canvas.drawText("${metrics.consecutiveNightsDone}x 12H NIGHTS", 126f, 386f, titlePaint)
        canvas.drawText("DONE.", 126f, 480f, titlePaint)

        canvas.drawLine(126f, 534f, width - 126f, 534f, dividerPaint)

        // Two oversized side-by-side metric tiles
        val debtTile = RectF(126f, 578f, width - 126f, 808f)
        canvas.drawRoundRect(debtTile, 28f, 28f, tilePaint)
        canvas.drawRoundRect(debtTile, 28f, 28f, borderPaint)
        canvas.drawText("7-DAY SLEEP DEBT", 172f, 640f, labelPaint)
        bigMetricPaint.color = Color.parseColor("#FB7185")
        canvas.drawText("${metrics.sleepDebtHours}H", 172f, 766f, bigMetricPaint)

        val recTile = RectF(126f, 842f, width - 126f, 1072f)
        canvas.drawRoundRect(recTile, 28f, 28f, tilePaint)
        canvas.drawRoundRect(recTile, 28f, 28f, borderPaint)
        canvas.drawText("RECOVERY SCORE", 172f, 904f, labelPaint)
        bigMetricPaint.color = Color.parseColor("#38BDF8")
        canvas.drawText("${metrics.recoveryScore}/100", 172f, 1030f, bigMetricPaint)

        // Mini 24h Timeline Graphic Box
        val tlBox = RectF(126f, 1112f, width - 126f, 1370f)
        canvas.drawRoundRect(tlBox, 28f, 28f, tilePaint)
        canvas.drawRoundRect(tlBox, 28f, 28f, borderPaint)
        canvas.drawText("24H SHIFT & RECOVERY TIMELINE", 172f, 1170f, labelPaint)

        val barLeft = 172f
        val barRight = width - 172f
        val barWidth = barRight - barLeft
        val barTop = 1204f
        val barBottom = 1268f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D2632") }
        canvas.drawRoundRect(RectF(barLeft, barTop, barRight, barBottom), 18f, 18f, trackPaint)

        fun hourFrac(epochMs: Long): Float {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = epochMs }
            val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return (mins / 1440f).coerceIn(0f, 1f)
        }

        fun drawBarSegment(startF: Float, endF: Float, hex: String) {
            val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
            val pad = 10f
            if (endF >= startF) {
                val x1 = barLeft + startF * barWidth
                val x2 = (barLeft + endF * barWidth).coerceAtLeast(x1 + 14f)
                canvas.drawRoundRect(RectF(x1, barTop + pad, x2, barBottom - pad), 12f, 12f, segPaint)
            } else {
                canvas.drawRoundRect(RectF(barLeft + startF * barWidth, barTop + pad, barRight, barBottom - pad), 12f, 12f, segPaint)
                canvas.drawRoundRect(RectF(barLeft, barTop + pad, barLeft + endF * barWidth, barBottom - pad), 12f, 12f, segPaint)
            }
        }

        // Shift segment (default 19:00-07:00 if plan null)
        val shiftStartF = plan?.activeOrNextShift?.let { hourFrac(it.startEpochMs) } ?: (19f / 24f)
        val shiftEndF = plan?.activeOrNextShift?.let { hourFrac(it.endEpochMs) } ?: (7f / 24f)
        drawBarSegment(shiftStartF, shiftEndF, "#F59E0B")

        // Main Sleep / Anchor Sleep segment
        val sleepStartF = plan?.mainSleep?.let { hourFrac(it.startEpochMs) } ?: (7.9f / 24f)
        val sleepEndF = plan?.mainSleep?.let { hourFrac(it.endEpochMs) } ?: (11.9f / 24f)
        drawBarSegment(sleepStartF, sleepEndF, "#38BDF8")

        // Caffeine Cutoff tick
        val caffF = plan?.caffeineCutoff?.let { hourFrac(it.cutoffEpochMs) } ?: (23.9f / 24f)
        val caffX = barLeft + caffF * barWidth
        val caffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FB7185")
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(caffX, barTop + 4f, caffX, barBottom - 4f, caffPaint)

        // 24h axis ticks
        val ticks = listOf("00:00", "06:00", "12:00", "18:00", "24:00")
        ticks.forEachIndexed { idx, label ->
            val tx = barLeft + (idx / 4f) * (barWidth - 76f)
            canvas.drawText(label, tx, 1306f, tickPaint)
        }
        canvas.drawText("AMBER: SHIFT   •   BLUE: SLEEP   •   CORAL: CAFFEINE", 172f, 1346f, tickPaint)

        // 48h Flip Status pill
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D5EEAD4") }
        val pillRect = RectF(126f, 1408f, width - 126f, 1554f)
        canvas.drawRoundRect(pillRect, 26f, 26f, pillBg)

        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5EEAD4")
            textSize = 38f
            typeface = monoBold
        }
        val flipText = if (flipPlanActive) "48H FLIP PLAN ACTIVE" else "NIGHT RHYTHM LOCKED"
        canvas.drawText(flipText, 172f, 1474f, statusPaint)
        canvas.drawText("ANCHOR SLEEP: $anchorHoursText  •  DAYLIGHT RESET", 172f, 1524f, labelPaint)

        // Privacy redaction note + small shiftsleep.app watermark
        val privacyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 25f
            typeface = sansNormal
        }
        canvas.drawText("Hospital, unit, and shift dates automatically redacted.", 126f, 1638f, privacyPaint)

        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 28f
            typeface = monoBold
            letterSpacing = 0.08f
        }
        canvas.drawText("shiftsleep.app", 126f, 1712f, watermarkPaint)

        return bitmap
    }

    fun shareReceiptBitmap(context: Context, bitmap: Bitmap) {
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, "shiftsleep_receipt_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Night shift stretch done. Planned with shiftsleep.app")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Night Shift Receipt"))
    }

    fun shareJsonExport(context: Context, jsonContent: String) {
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, "shiftsleep_export.json")
        file.writeText(jsonContent)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ShiftSleep Data Export")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export ShiftSleep JSON"))
    }

    fun shareTextMessage(context: Context, title: String, message: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
