package com.example.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object RosterParser {

    /**
     * Generates the canonical sample 3x 12h RN Night Shift schedule (19:00-07:00) + 3 days off
     * anchored cleanly around `nowEpochMs` so the user immediately sees an active/upcoming night stretch.
     */
    fun generateSampleThreeNightNurseSchedule(
        timezoneId: String = TimeZone.getDefault().id,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<ParsedShiftDraft> {
        val tz = TimeZone.getTimeZone(timezoneId)
        val baseCal = Calendar.getInstance(tz).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val drafts = mutableListOf<ParsedShiftDraft>()
        // Night 1 (today 19:00 - tomorrow 07:00), Night 2, Night 3, then 3 days off
        for (dayOffset in 0..5) {
            val startCal = (baseCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, 19)
                set(Calendar.MINUTE, 0)
            }
            if (dayOffset < 3) {
                val endCal = (startCal.clone() as Calendar).apply {
                    add(Calendar.HOUR_OF_DAY, 12)
                }
                drafts.add(
                    ParsedShiftDraft(
                        startEpochMs = startCal.timeInMillis,
                        endEpochMs = endCal.timeInMillis,
                        shiftType = "night",
                        unitLabel = "ICU 12h Night"
                    )
                )
            } else {
                val offStart = (baseCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, 8)
                }
                val offEnd = (offStart.clone() as Calendar).apply {
                    add(Calendar.HOUR_OF_DAY, 12)
                }
                drafts.add(
                    ParsedShiftDraft(
                        startEpochMs = offStart.timeInMillis,
                        endEpochMs = offEnd.timeInMillis,
                        shiftType = "off",
                        unitLabel = "Recovery Off"
                    )
                )
            }
        }
        return drafts
    }

    /**
     * Generates realistic 7-day sample sleep logs for the sample RN schedule
     * producing ~4.5h sleep debt and ~65/100 Recovery Score right out of the box.
     */
    fun generateSampleSleepLogs(
        userId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<SleepLog> {
        val dayMs = 86_400_000L
        val durationsMin = listOf(450L, 420L, 360L, 350L, 390L) // ~4.5h debt vs 8h target
        val alerts = listOf(4L, 3L, 3L, 2L, 3L)
        return durationsMin.mapIndexed { idx, dur ->
            val end = nowEpochMs - (durationsMin.size - idx) * dayMs
            val start = end - dur * 60_000L
            SleepLog(
                id = "sample_log_$idx",
                userId = userId,
                startEpochMs = start,
                endEpochMs = end,
                durationMin = dur,
                source = "day_sleep",
                alertnessRating = alerts[idx],
                drowsyDrivingFlag = false
            )
        }
    }

    /**
     * Generates shifts for all 7 built-in shift worker templates.
     */
    fun generateFromTemplate(
        template: ShiftTemplateType,
        timezoneId: String = TimeZone.getDefault().id,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<ParsedShiftDraft> {
        val tz = TimeZone.getTimeZone(timezoneId)
        val base = Calendar.getInstance(tz).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        fun makeShift(dayOffset: Int, startH: Int, durationH: Int, type: String, label: String): ParsedShiftDraft {
            val s = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, startH)
            }
            val e = (s.clone() as Calendar).apply { add(Calendar.HOUR_OF_DAY, durationH) }
            return ParsedShiftDraft(s.timeInMillis, e.timeInMillis, type, label)
        }

        return when (template) {
            ShiftTemplateType.RN_12H_NIGHTS -> generateSampleThreeNightNurseSchedule(timezoneId, nowEpochMs)
            ShiftTemplateType.RN_12H_DAYS -> listOf(
                makeShift(0, 7, 12, "day", "12h Day"),
                makeShift(1, 7, 12, "day", "12h Day"),
                makeShift(2, 7, 12, "day", "12h Day"),
                makeShift(3, 8, 8, "off", "Off"),
                makeShift(4, 8, 8, "off", "Off"),
                makeShift(5, 8, 8, "off", "Off")
            )
            ShiftTemplateType.ROTATING_DAY_NIGHT -> listOf(
                makeShift(0, 7, 12, "day", "Day Shift"),
                makeShift(1, 7, 12, "day", "Day Shift"),
                makeShift(2, 8, 8, "off", "Off"),
                makeShift(3, 19, 12, "night", "Night Shift"),
                makeShift(4, 19, 12, "night", "Night Shift"),
                makeShift(5, 19, 12, "night", "Night Shift")
            )
            ShiftTemplateType.FIRE_EMS_24_48 -> listOf(
                makeShift(0, 7, 24, "h24", "24h Tour"),
                makeShift(1, 8, 8, "off", "Off 48h"),
                makeShift(2, 8, 8, "off", "Off 48h"),
                makeShift(3, 7, 24, "h24", "24h Tour"),
                makeShift(4, 8, 8, "off", "Off 48h"),
                makeShift(5, 8, 8, "off", "Off 48h")
            )
            ShiftTemplateType.THREE_BY_EIGHT -> listOf(
                makeShift(0, 23, 8, "night", "8h Overnight"),
                makeShift(1, 23, 8, "night", "8h Overnight"),
                makeShift(2, 23, 8, "night", "8h Overnight"),
                makeShift(3, 23, 8, "night", "8h Overnight"),
                makeShift(4, 23, 8, "night", "8h Overnight")
            )
            ShiftTemplateType.FOUR_ON_THREE_OFF -> listOf(
                makeShift(0, 19, 12, "night", "12h Night"),
                makeShift(1, 19, 12, "night", "12h Night"),
                makeShift(2, 19, 12, "night", "12h Night"),
                makeShift(3, 19, 12, "night", "12h Night"),
                makeShift(4, 8, 8, "off", "Off"),
                makeShift(5, 8, 8, "off", "Off"),
                makeShift(6, 8, 8, "off", "Off")
            )
            ShiftTemplateType.PANAMA_2_2_3 -> listOf(
                makeShift(0, 19, 12, "night", "Panama Night"),
                makeShift(1, 19, 12, "night", "Panama Night"),
                makeShift(2, 8, 8, "off", "Off"),
                makeShift(3, 8, 8, "off", "Off"),
                makeShift(4, 19, 12, "night", "Panama Night"),
                makeShift(5, 19, 12, "night", "Panama Night"),
                makeShift(6, 19, 12, "night", "Panama Night")
            )
        }
    }

    /**
     * Parses messy pasted text from Kronos, UKG, hospital emails, or SMS messages.
     * Supports formats like:
     *   "Mon 19:00-07:00 ICU"
     *   "Tue 7p-7a"
     *   "Wed Night"
     *   "Thu OFF"
     *   "Fri 07:00 - 19:00"
     *   "Sat 24h"
     * Automatically flags missing days and overlapping shifts.
     */
    fun parseMessyTextRoster(
        rawText: String,
        timezoneId: String = TimeZone.getDefault().id,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ParseRosterResult {
        val tz = TimeZone.getTimeZone(timezoneId)
        val lines = rawText
            .split("\n", ";", ",")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val warnings = mutableListOf<String>()
        if (lines.isEmpty()) {
            return ParseRosterResult(emptyList(), listOf("Paste at least one shift line (e.g. 'Mon 19:00-07:00')."), "paste")
        }

        val dayTokens = mapOf(
            "sun" to Calendar.SUNDAY,
            "mon" to Calendar.MONDAY,
            "tue" to Calendar.TUESDAY,
            "wed" to Calendar.WEDNESDAY,
            "thu" to Calendar.THURSDAY,
            "fri" to Calendar.FRIDAY,
            "sat" to Calendar.SATURDAY
        )

        val timeRangeRegex = Regex("""(\d{1,2})(?::(\d{2}))?\s*(a|am|p|pm)?\s*(?:-|to|–)\s*(\d{1,2})(?::(\d{2}))?\s*(a|am|p|pm)?""", RegexOption.IGNORE_CASE)
        val baseCal = Calendar.getInstance(tz).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val rawDrafts = mutableListOf<ParsedShiftDraft>()
        var sequentialDayOffset = 0

        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            val matchedDay = dayTokens.entries.firstOrNull { lower.contains(it.key) }?.value
            val dayCal = (baseCal.clone() as Calendar).apply {
                if (matchedDay != null) {
                    var diff = matchedDay - get(Calendar.DAY_OF_WEEK)
                    if (diff < 0) diff += 7
                    add(Calendar.DAY_OF_YEAR, diff)
                    sequentialDayOffset = diff + 1
                } else {
                    add(Calendar.DAY_OF_YEAR, sequentialDayOffset)
                    sequentialDayOffset++
                }
            }

            if (lower.contains("off") || lower.contains("rest") || lower.contains("free")) {
                val s = (dayCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 8) }
                val e = (s.clone() as Calendar).apply { add(Calendar.HOUR_OF_DAY, 8) }
                rawDrafts.add(ParsedShiftDraft(s.timeInMillis, e.timeInMillis, "off", "Day Off"))
                continue
            }

            if (lower.contains("24h") || lower.contains("24 hr") || lower.contains("24/48")) {
                val s = (dayCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 7) }
                val e = (s.clone() as Calendar).apply { add(Calendar.HOUR_OF_DAY, 24) }
                rawDrafts.add(ParsedShiftDraft(s.timeInMillis, e.timeInMillis, "h24", "24h Shift"))
                continue
            }

            val rangeMatch = timeRangeRegex.find(line)
            if (rangeMatch != null) {
                val startH = to24Hour(rangeMatch.groupValues[1].toIntOrNull() ?: 19, rangeMatch.groupValues[3])
                val startM = rangeMatch.groupValues[2].toIntOrNull() ?: 0
                val endH = to24Hour(rangeMatch.groupValues[4].toIntOrNull() ?: 7, rangeMatch.groupValues[6])
                val endM = rangeMatch.groupValues[5].toIntOrNull() ?: 0

                val startCal = (dayCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, startH)
                    set(Calendar.MINUTE, startM)
                }
                val endCal = (dayCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, endH)
                    set(Calendar.MINUTE, endM)
                }
                if (endCal.timeInMillis <= startCal.timeInMillis) {
                    endCal.add(Calendar.DAY_OF_YEAR, 1) // Cross-midnight shift
                }
                val durationHrs = (endCal.timeInMillis - startCal.timeInMillis) / 3_600_000.0
                val type = when {
                    durationHrs >= 20.0 -> "h24"
                    startH >= 17 || startH <= 2 -> "night"
                    else -> "day"
                }
                rawDrafts.add(ParsedShiftDraft(startCal.timeInMillis, endCal.timeInMillis, type, "Imported"))
            } else if (lower.contains("night") || lower.contains("noc") || lower.contains("7p")) {
                val s = (dayCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 19) }
                val e = (s.clone() as Calendar).apply { add(Calendar.HOUR_OF_DAY, 12) }
                rawDrafts.add(ParsedShiftDraft(s.timeInMillis, e.timeInMillis, "night", "12h Night"))
            } else if (lower.contains("day") || lower.contains("7a")) {
                val s = (dayCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 7) }
                val e = (s.clone() as Calendar).apply { add(Calendar.HOUR_OF_DAY, 12) }
                rawDrafts.add(ParsedShiftDraft(s.timeInMillis, e.timeInMillis, "day", "12h Day"))
            } else {
                warnings.add("Skipped unrecognized line: \"$line\"")
            }
        }

        // Detect overlap conflicts
        val sorted = rawDrafts.sortedBy { it.startEpochMs }.toMutableList()
        var overlapCount = 0
        for (i in 1 until sorted.size) {
            if (sorted[i].shiftType != "off" && sorted[i - 1].shiftType != "off" &&
                sorted[i].startEpochMs < sorted[i - 1].endEpochMs
            ) {
                overlapCount++
                sorted[i] = sorted[i].copy(hasOverlapConflict = true)
            }
        }
        if (overlapCount > 0) {
            warnings.add("Detected $overlapCount overlapping shift time(s). Tap highlighted shifts to adjust.")
        }
        if (sorted.size < 3) {
            warnings.add("Only ${sorted.size} day(s) found — add remaining days in the grid for full 48h flip accuracy.")
        }

        return ParseRosterResult(sorted, warnings, "paste")
    }

    private fun to24Hour(hour: Int, amPm: String): Int {
        val norm = amPm.lowercase(Locale.US)
        return when {
            norm.startsWith("p") && hour in 1..11 -> hour + 12
            norm.startsWith("a") && hour == 12 -> 0
            else -> hour.coerceIn(0, 23)
        }
    }

    /**
     * 3 Ready-to-send Notify Home message templates (respectful, concise, zero fluff).
     */
    fun buildNotifyHomeTemplates(sleepStartStr: String, sleepEndStr: String, nightsCount: Int): List<Pair<String, String>> = listOf(
        "Partner / Spouse" to "Just finished my 12h night shift. Sleeping $sleepStartStr–$sleepEndStr. Please call only for emergencies — love you.",
        "Roommate" to "Heads up: I'm sleeping after my night shift from $sleepStartStr to $sleepEndStr. Would really appreciate keeping hallways quiet until then.",
        "Family Group" to "Starting my ${nightsCount}x 12h night shift stretch. Sleeping daytime $sleepStartStr–$sleepEndStr — I'll reply to texts once I'm up for shift prep."
    )

    /**
     * Curated 12 short context-filtered shift wind-downs (5-20 min, NO giant meditation feed).
     */
    val curatedWindDownLibrary: List<WindDownTrack> = listOf(
        WindDownTrack(
            id = "after_1",
            title = "Post-Handoff Decompression",
            category = "After 12h Night",
            durationMin = 10,
            soundType = AmbientSoundType.BROWN_NOISE,
            oneLineWhy = "Drops sympathetic adrenaline after 12 hours on your feet so you fall asleep before 09:00.",
            guidanceSteps = listOf("Drop shoulders off your ears", "4-second inhale, 6-second slow exhale", "Release shift handoff thoughts — the day team has it"),
            isFreeDailyPick = true
        ),
        WindDownTrack(
            id = "after_2",
            title = "Daylight Blackout Downshift",
            category = "After 12h Night",
            durationMin = 15,
            soundType = AmbientSoundType.PINK_NOISE,
            oneLineWhy = "Steady acoustic blanket masks daytime deliveries and neighborhood noise.",
            guidanceSteps = listOf("Confirm blackout curtains & eye mask", "Slow nasal cadence", "Hard auto-stop set before wake alarm")
        ),
        WindDownTrack(
            id = "after_3",
            title = "Heavy Legs Physical Release",
            category = "After 12h Night",
            durationMin = 8,
            soundType = AmbientSoundType.SOFT_RAIN,
            oneLineWhy = "Progressive muscle release targeting calves, lower back, and jaw tension.",
            guidanceSteps = listOf("Unclench jaw & forehead", "Release calf and ankle tension", "Settle into cool room temperature"),
            isFreeDailyPick = true
        ),
        WindDownTrack(
            id = "after_4",
            title = "Quiet the Monitor Beeps",
            category = "After 12h Night",
            durationMin = 12,
            soundType = AmbientSoundType.BROWN_NOISE,
            oneLineWhy = "Low-frequency brown noise overrides phantom alarm ringing after ICU/ER nights.",
            guidanceSteps = listOf("Focus on deep low-pass brown noise floor", "Slow exhale count to 6", "Auto-fadeout protects your wake alarm")
        ),
        WindDownTrack(
            id = "nap_1",
            title = "20-Min Power Nap Ramp",
            category = "Pre-Shift Nap",
            durationMin = 5,
            soundType = AmbientSoundType.PINK_NOISE,
            oneLineWhy = "Fast 5-minute settle so you actually rest inside a 20-minute window.",
            guidanceSteps = listOf("Phone face-down, wake alarm verified", "3 physiological sighs", "Rest eyes without forcing deep sleep"),
            isFreeDailyPick = true
        ),
        WindDownTrack(
            id = "nap_2",
            title = "90-Min Full Cycle Anchor",
            category = "Pre-Shift Nap",
            durationMin = 10,
            soundType = AmbientSoundType.BROWN_NOISE,
            oneLineWhy = "Helps you drop into a full 90-minute cycle before your first 19:00 shift.",
            guidanceSteps = listOf("Darken room before 15:00", "Steady exhale rhythm", "Dual alarms armed: Wake + Prep")
        ),
        WindDownTrack(
            id = "nap_3",
            title = "Tight Turnaround Rapid Rest",
            category = "Pre-Shift Nap",
            durationMin = 7,
            soundType = AmbientSoundType.WHITE_NOISE,
            oneLineWhy = "Crisp broadband masking for quick rest when turnaround is under 5 hours.",
            guidanceSteps = listOf("Silence non-emergency notifications", "Focus on steady breath pace", "Hard stop before shift prep")
        ),
        WindDownTrack(
            id = "nap_4",
            title = "Pre-Commute Mental Reset",
            category = "Pre-Shift Nap",
            durationMin = 6,
            soundType = AmbientSoundType.SOFT_RAIN,
            oneLineWhy = "Short nervous-system reset when you can't fully fall asleep before night 1.",
            guidanceSteps = listOf("Keep eyes closed in dark room", "Even quiet rest reduces fatigue pressure", "Transition smoothly into shift prep")
        ),
        WindDownTrack(
            id = "off_1",
            title = "48h Flip Night-1 Settle",
            category = "Off-Day Reset",
            durationMin = 15,
            soundType = AmbientSoundType.SOFT_RAIN,
            oneLineWhy = "Supports falling asleep at 22:00 on your first recovery night after a night stretch.",
            guidanceSteps = listOf("Dim overhead lights 60m prior", "Pair with cool room temp", "Let built-up sleep pressure take over"),
            isFreeDailyPick = true
        ),
        WindDownTrack(
            id = "off_2",
            title = "Anchor Nap Quick Off-Switch",
            category = "Off-Day Reset",
            durationMin = 8,
            soundType = AmbientSoundType.PINK_NOISE,
            oneLineWhy = "Designed for the morning 3.5–4.5h anchor nap after your final 12h night.",
            guidanceSteps = listOf("Trust your wake alarm — do not sleep past anchor end", "Step into afternoon daylight after waking", "Reset rhythm by Night 1")
        ),
        WindDownTrack(
            id = "off_3",
            title = "Off-Day Deep Recovery",
            category = "Off-Day Reset",
            durationMin = 20,
            soundType = AmbientSoundType.BROWN_NOISE,
            oneLineWhy = "20-minute extended downshift for paying down 7-day sleep debt on off nights.",
            guidanceSteps = listOf("No shift alarm pressure tomorrow", "Slow diaphragmatic breaths", "Auto-stop after 20 minutes")
        ),
        WindDownTrack(
            id = "off_4",
            title = "Midnight Wake-Up Return",
            category = "Off-Day Reset",
            durationMin = 10,
            soundType = AmbientSoundType.PINK_NOISE,
            oneLineWhy = "When your body wakes up at 02:30 out of habit on a day off — zero clock-watching.",
            guidanceSteps = listOf("Keep room dark, avoid checking the time", "Slow 4-7 breathing rhythm", "Return to rest without frustration")
        )
    )
}
