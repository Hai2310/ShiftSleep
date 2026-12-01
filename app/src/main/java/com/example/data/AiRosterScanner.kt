package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.ParseRosterResult
import com.example.domain.ParsedShiftDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

private const val TAG = "AiRosterScanner"

/**
 * Multimodal Roster Photo OCR/Vision Scanner powered by Firebase AI Logic (gemini-3.8-flash).
 * Extracts work shifts from Kronos, UKG, hospital printout, or schedule screenshots into structured JSON.
 */
class AiRosterScanner {

    private val rosterSchema = Schema.obj(
        properties = mapOf(
            "shifts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dayOffsetFromToday" to Schema.integer(
                            description = "Integer offset from today (0 = today, 1 = tomorrow, up to 13)"
                        ),
                        "startHour24" to Schema.integer(description = "Shift start hour 0-23"),
                        "startMinute" to Schema.integer(description = "Shift start minute 0-59"),
                        "durationHours" to Schema.integer(description = "Shift duration in hours (e.g. 8, 12, 24)"),
                        "shiftType" to Schema.enumeration(
                            values = listOf("night", "day", "h24", "off"),
                            description = "Shift category"
                        ),
                        "label" to Schema.string(description = "Short shift label without hospital or patient PII")
                    ),
                    optionalProperties = listOf("label")
                ),
                description = "Extracted list of shifts from the roster image"
            ),
            "confidenceNote" to Schema.string(
                description = "Brief note if image was blurry or partially cropped"
            )
        ),
        optionalProperties = listOf("confidenceNote")
    )

    // Lazy initialization per firebase-ai-logic-android requirements
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = rosterSchema
            }
        )
    }

    suspend fun scanRosterBitmap(
        bitmap: Bitmap,
        timezoneId: String = TimeZone.getDefault().id,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<ParseRosterResult> {
        return try {
            val scaled = scaleDownIfNeeded(bitmap)
            val prompt = """
                You are reading a nurse or shift worker's work roster photo (such as Kronos, UKG, Epic, or a printed schedule).
                Extract each shift day visible in the image (up to 14 days).
                - Do NOT include hospital names, employee names, or patient information in labels.
                - Use shiftType="night" for shifts starting 17:00-02:00 (e.g., 19:00-07:00, 12h nights).
                - Use shiftType="day" for daytime shifts (e.g., 07:00-19:00).
                - Use shiftType="h24" for 24-hour shifts.
                - Use shiftType="off" for scheduled days off.
                If the image is unreadable or not a schedule, return an empty shifts array and explain briefly in confidenceNote.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(scaled)
                        text(prompt)
                    }
                )
            }

            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("AI Roster Scan returned an empty response."))

            // Direct JSON parsing (no regex/code fence stripping per responseSchema contract)
            val root = JSONObject(rawJson)
            val shiftsArr = root.optJSONArray("shifts")
            val note = root.optString("confidenceNote", "")

            val tz = TimeZone.getTimeZone(timezoneId)
            val baseCal = Calendar.getInstance(tz).apply {
                timeInMillis = nowEpochMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val drafts = mutableListOf<ParsedShiftDraft>()
            if (shiftsArr != null) {
                for (i in 0 until shiftsArr.length()) {
                    val obj = shiftsArr.getJSONObject(i)
                    val offset = obj.optInt("dayOffsetFromToday", i).coerceIn(0, 14)
                    val startH = obj.optInt("startHour24", 19).coerceIn(0, 23)
                    val startM = obj.optInt("startMinute", 0).coerceIn(0, 59)
                    val durH = obj.optInt("durationHours", 12).coerceIn(1, 24)
                    val type = obj.optString("shiftType", "night").let {
                        if (it in listOf("night", "day", "h24", "off")) it else "night"
                    }
                    val label = obj.optString("label", "Scanned Shift").take(40)

                    val startCal = (baseCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, offset)
                        set(Calendar.HOUR_OF_DAY, startH)
                        set(Calendar.MINUTE, startM)
                    }
                    val endCal = (startCal.clone() as Calendar).apply {
                        add(Calendar.HOUR_OF_DAY, durH)
                    }
                    drafts.add(
                        ParsedShiftDraft(
                            startEpochMs = startCal.timeInMillis,
                            endEpochMs = endCal.timeInMillis,
                            shiftType = type,
                            unitLabel = label
                        )
                    )
                }
            }

            val warnings = mutableListOf<String>()
            if (note.isNotBlank()) warnings.add(note)
            if (drafts.isEmpty()) {
                warnings.add("Could not read shifts clearly from this photo. Try a sharper crop or paste your roster text.")
            }

            Result.success(ParseRosterResult(drafts = drafts.sortedBy { it.startEpochMs }, warnings = warnings, source = "ocr"))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Roster Scan timed out", e)
            Result.failure(IllegalStateException("Roster scan timed out after 60 seconds. Try pasting text or retrying."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Roster Scan failed", e)
            Result.failure(e)
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = 1280
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(width, height).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (width * ratio).toInt().coerceAtLeast(1),
            (height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
