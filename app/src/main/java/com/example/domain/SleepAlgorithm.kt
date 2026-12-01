package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Roster-First Sleep Planning Engine for ShiftSleep.
 * Pure Kotlin + java.util.Calendar/TimeZone (API 24+ safe, DST & timezone aware).
 */
object SleepAlgorithm {

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L
    private const val TIGHT_TURNAROUND_MIN = 300 // 5 hours

    fun computePlan(
        shifts: List<Shift>,
        profile: UserProfile,
        sleepLogs: List<SleepLog> = emptyList(),
        napHistory: List<NapSession> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault()
    ): ComputedSleepPlan {
        val workShifts = shifts
            .filter { it.shiftType != "off" && it.endEpochMs > it.startEpochMs }
            .sortedBy { it.startEpochMs }

        val commuteMs = profile.commuteMin * MINUTE_MS
        val prepMs = profile.prepMin * MINUTE_MS
        val windDownMs = profile.windDownMin * MINUTE_MS
        val targetSleepMs = profile.targetSleepMin * MINUTE_MS
        val caffeineBufferMs = profile.caffeineBufferMin * MINUTE_MS

        val metrics = computeRecoveryMetrics(sleepLogs, workShifts, profile, nowEpochMs)

        // Identify currently active shift, most recently ended shift, and upcoming shifts
        val activeShift = workShifts.firstOrNull { nowEpochMs in it.startEpochMs..it.endEpochMs }
        val prevShift = workShifts.lastOrNull { it.endEpochMs <= nowEpochMs }
        val nextShift = workShifts.firstOrNull { it.startEpochMs > nowEpochMs }

        // Reference shift: if actively working or just ended within last 14 hours
        val recentEnded = prevShift?.takeIf { (nowEpochMs - it.endEpochMs) <= 14 * HOUR_MS }
        val anchorShift = activeShift ?: recentEnded ?: nextShift

        // Adaptive pre-shift nap duration learned from user's historical alertness scores
        val learnedNapInfo = resolveAdaptiveNapDuration(napHistory)

        // CASE 1: Currently in or just finished a 24h shift (24/48)
        if (anchorShift != null && anchorShift.shiftType == "h24") {
            val sleepStart = anchorShift.endEpochMs + commuteMs + windDownMs
            val nextAfter = workShifts.firstOrNull { it.startEpochMs > anchorShift.endEpochMs }
            val maxEnd = nextAfter?.let { it.startEpochMs - commuteMs - prepMs } ?: (sleepStart + 10 * HOUR_MS)
            val desiredEnd = sleepStart + min(profile.targetSleepMin + 60L, 540L) * MINUTE_MS
            val finalEnd = min(desiredEnd, maxEnd)
            val durationMin = ((finalEnd - sleepStart) / MINUTE_MS).toInt().coerceAtLeast(60)
            val isTight = durationMin < TIGHT_TURNAROUND_MIN

            val mainSleep = MainSleepWindow(
                startEpochMs = sleepStart,
                endEpochMs = finalEnd,
                durationMin = durationMin,
                isAnchorSleep = false,
                tightTurnaroundWarning = isTight,
                warningMessage = if (isTight) buildTightWarning(durationMin) else null,
                oneLineWhy = "Immediate post-24h recovery block sized for deep sleep debt clearance."
            )
            return buildFinalPlan(
                mode = SleepPlanMode.SHIFT_24H_RECOVERY,
                activeOrNext = anchorShift,
                mainSleep = mainSleep,
                preShiftNap = if (isTight) buildStrategicNap(finalEnd, nextAfter, commuteMs, prepMs) else null,
                caffeineBufferMs = caffeineBufferMs,
                profile = profile,
                flipPlan48h = null,
                tz = tz
            )
        }

        // CASE 2: Currently working or just ended a NIGHT shift
        if (anchorShift != null && anchorShift.shiftType == "night" && (activeShift != null || recentEnded != null)) {
            val followingShift = workShifts.firstOrNull { it.startEpochMs > anchorShift.endEpochMs }
            val gapToNextHours = followingShift?.let { (it.startEpochMs - anchorShift.endEpochMs).toDouble() / HOUR_MS }

            // Subcase 2A: Consecutive night shift (gap <= 18h)
            if (followingShift != null && followingShift.shiftType == "night" && gapToNextHours != null && gapToNextHours <= 18.0) {
                val sleepStart = anchorShift.endEpochMs + commuteMs + windDownMs
                val hardStop = followingShift.startEpochMs - commuteMs - prepMs
                val availableMin = ((hardStop - sleepStart) / MINUTE_MS).toInt()
                val isTight = availableMin < TIGHT_TURNAROUND_MIN
                val actualEnd = if (isTight) {
                    max(sleepStart + 60 * MINUTE_MS, hardStop)
                } else {
                    min(sleepStart + targetSleepMs, hardStop)
                }
                val durationMin = ((actualEnd - sleepStart) / MINUTE_MS).toInt().coerceAtLeast(30)

                val mainSleep = MainSleepWindow(
                    startEpochMs = sleepStart,
                    endEpochMs = actualEnd,
                    durationMin = durationMin,
                    isAnchorSleep = false,
                    tightTurnaroundWarning = isTight,
                    warningMessage = if (isTight) buildTightWarning(availableMin) else null,
                    oneLineWhy = if (isTight) {
                        "Maximizes your only uninterrupted daytime window between back-to-back shifts."
                    } else {
                        "Single longest continuous daytime block between your consecutive 12h nights."
                    }
                )

                val strategicNap = if (isTight) {
                    buildStrategicNap(actualEnd, followingShift, commuteMs, prepMs)
                } else null

                return buildFinalPlan(
                    mode = SleepPlanMode.NIGHT_STRETCH,
                    activeOrNext = anchorShift,
                    mainSleep = mainSleep,
                    preShiftNap = strategicNap,
                    caffeineBufferMs = caffeineBufferMs,
                    profile = profile,
                    flipPlan48h = null,
                    tz = tz
                )
            }

            // Subcase 2B: Single day off sandwiched between two night stretches (gap > 18h and <= 44h)
            if (followingShift != null && followingShift.shiftType == "night" && gapToNextHours != null && gapToNextHours <= 44.0) {
                val sleepStart = anchorShift.endEpochMs + commuteMs + windDownMs
                val sleepEnd = sleepStart + targetSleepMs
                val durationMin = profile.targetSleepMin.toInt()
                val mainSleep = MainSleepWindow(
                    startEpochMs = sleepStart,
                    endEpochMs = sleepEnd,
                    durationMin = durationMin,
                    isAnchorSleep = false,
                    tightTurnaroundWarning = false,
                    warningMessage = null,
                    oneLineWhy = "Only 1 day off before your next night — stay anchored to night rhythm instead of flipping."
                )
                val napBeforeReturn = buildPreFirstNightNap(
                    firstNightStartMs = followingShift.startEpochMs,
                    commuteMs = commuteMs,
                    prepMs = prepMs,
                    freeHoursBefore = 4.0,
                    learnedNap = learnedNapInfo
                )
                return buildFinalPlan(
                    mode = SleepPlanMode.SINGLE_OFF_BRIDGE,
                    activeOrNext = followingShift,
                    mainSleep = mainSleep,
                    preShiftNap = napBeforeReturn,
                    caffeineBufferMs = caffeineBufferMs,
                    profile = profile,
                    flipPlan48h = null,
                    tz = tz
                )
            }

            // Subcase 2C: Final night of a stretch
            // Strictly activate 48-Hour Flip Plan ONLY after the last night has actually ended!
            val lastNightEnded = nowEpochMs >= anchorShift.endEpochMs
            val nightsInStretch = countConsecutiveNightsEndingAt(workShifts, anchorShift)
            if (lastNightEnded) {
                val flipPlan = build48HourFlipPlan(
                    lastNightShift = anchorShift,
                    nightsCompleted = nightsInStretch,
                    sleepDebtHours = metrics.sleepDebtHours,
                    profile = profile,
                    tz = tz
                )
                val anchorStart = anchorShift.endEpochMs + commuteMs + windDownMs
                val anchorMin = (flipPlan.anchorSleepHours * 60.0).roundToInt()
                val anchorEnd = anchorStart + anchorMin * MINUTE_MS
                val mainSleep = MainSleepWindow(
                    startEpochMs = anchorStart,
                    endEpochMs = anchorEnd,
                    durationMin = anchorMin,
                    isAnchorSleep = true,
                    tightTurnaroundWarning = false,
                    warningMessage = null,
                    oneLineWhy = "Shorter ${formatHours(flipPlan.anchorSleepHours)} anchor nap preserves enough sleep pressure to sleep tonight."
                )
                return buildFinalPlan(
                    mode = SleepPlanMode.FLIP_DAY_48H,
                    activeOrNext = anchorShift,
                    mainSleep = mainSleep,
                    preShiftNap = null,
                    caffeineBufferMs = caffeineBufferMs,
                    profile = profile,
                    flipPlan48h = flipPlan,
                    tz = tz
                )
            } else {
                // Still working the final night shift: show post-shift sleep window, keep Flip Plan locked until shift ends
                val sleepStart = anchorShift.endEpochMs + commuteMs + windDownMs
                val sleepEnd = sleepStart + targetSleepMs
                val mainSleep = MainSleepWindow(
                    startEpochMs = sleepStart,
                    endEpochMs = sleepEnd,
                    durationMin = profile.targetSleepMin.toInt(),
                    isAnchorSleep = false,
                    tightTurnaroundWarning = false,
                    warningMessage = null,
                    oneLineWhy = "Final night shift in progress — your 48h Flip Plan unlocks once this shift ends at ${formatTime(anchorShift.endEpochMs, tz)}."
                )
                return buildFinalPlan(
                    mode = SleepPlanMode.NIGHT_STRETCH,
                    activeOrNext = anchorShift,
                    mainSleep = mainSleep,
                    preShiftNap = null,
                    caffeineBufferMs = caffeineBufferMs,
                    profile = profile,
                    flipPlan48h = null,
                    tz = tz
                )
            }
        }

        // CASE 3: Before the FIRST night shift of an upcoming night stretch
        if (nextShift != null && nextShift.shiftType == "night") {
            val hoursUntilNext = (nextShift.startEpochMs - nowEpochMs).toDouble() / HOUR_MS
            val prevWasNight = prevShift != null && prevShift.shiftType == "night" &&
                (nextShift.startEpochMs - prevShift.endEpochMs) <= 18 * HOUR_MS

            if (!prevWasNight && hoursUntilNext <= 36.0) {
                // Main sleep is the daytime window right after this upcoming first night (or tonight if > 16h away)
                val mainStart: Long
                val mainEnd: Long
                val mainWhy: String
                if (hoursUntilNext > 14.0) {
                    // Sleep tonight normally before tomorrow's night shift
                    val tonight23 = setLocalTimeOnDay(nowEpochMs, 23, 0, tz).let {
                        if (it < nowEpochMs) it + DAY_MS else it
                    }
                    mainStart = tonight23
                    mainEnd = tonight23 + targetSleepMs
                    mainWhy = "Full night sleep tonight before transitioning into tomorrow's 12h night shift."
                } else {
                    // Coming up today: main sleep is after this shift ends
                    mainStart = nextShift.endEpochMs + commuteMs + windDownMs
                    val afterFirst = workShifts.firstOrNull { it.startEpochMs > nextShift.endEpochMs }
                    val hardStop = afterFirst?.let { it.startEpochMs - commuteMs - prepMs } ?: (mainStart + targetSleepMs)
                    mainEnd = min(mainStart + targetSleepMs, hardStop)
                    mainWhy = "Post-shift daytime recovery block aligned to your 07:00 sign-out and commute."
                }

                val durationMin = ((mainEnd - mainStart) / MINUTE_MS).toInt().coerceAtLeast(60)
                val isTight = durationMin < TIGHT_TURNAROUND_MIN
                val freeHoursForNap = max(0.0, (nextShift.startEpochMs - commuteMs - prepMs - 30 * MINUTE_MS - nowEpochMs).toDouble() / HOUR_MS)
                val nap = buildPreFirstNightNap(
                    firstNightStartMs = nextShift.startEpochMs,
                    commuteMs = commuteMs,
                    prepMs = prepMs,
                    freeHoursBefore = if (freeHoursForNap >= 3.0) freeHoursForNap else 3.5,
                    learnedNap = learnedNapInfo
                )

                val mainSleep = MainSleepWindow(
                    startEpochMs = mainStart,
                    endEpochMs = mainEnd,
                    durationMin = durationMin,
                    isAnchorSleep = false,
                    tightTurnaroundWarning = isTight,
                    warningMessage = if (isTight) buildTightWarning(durationMin) else null,
                    oneLineWhy = mainWhy
                )
                return buildFinalPlan(
                    mode = SleepPlanMode.PRE_FIRST_NIGHT,
                    activeOrNext = nextShift,
                    mainSleep = mainSleep,
                    preShiftNap = nap,
                    caffeineBufferMs = caffeineBufferMs,
                    profile = profile,
                    flipPlan48h = null,
                    tz = tz
                )
            }
        }

        // CASE 4: Day shift active or upcoming
        if (anchorShift != null && anchorShift.shiftType == "day") {
            val targetShift = if (nextShift != null && nextShift.shiftType == "day") nextShift else anchorShift
            val hardWake = targetShift.startEpochMs - commuteMs - prepMs
            val desiredStart = hardWake - targetSleepMs
            val prevEnd = workShifts.lastOrNull { it.endEpochMs < targetShift.startEpochMs }?.endEpochMs
            val earliestStart = prevEnd?.let { it + commuteMs + windDownMs } ?: desiredStart
            val actualStart = max(desiredStart, earliestStart)
            val durationMin = ((hardWake - actualStart) / MINUTE_MS).toInt().coerceAtLeast(60)
            val isTight = durationMin < TIGHT_TURNAROUND_MIN

            val mainSleep = MainSleepWindow(
                startEpochMs = actualStart,
                endEpochMs = hardWake,
                durationMin = durationMin,
                isAnchorSleep = false,
                tightTurnaroundWarning = isTight,
                warningMessage = if (isTight) buildTightWarning(durationMin) else null,
                oneLineWhy = if (isTight) {
                    "Back-to-back turnaround limits sleep to ${formatHours(durationMin / 60.0)} — protect every minute."
                } else {
                    "Timed backward from your shift wake-up, prep, and commute."
                }
            )
            return buildFinalPlan(
                mode = SleepPlanMode.DAY_SHIFT_STANDARD,
                activeOrNext = targetShift,
                mainSleep = mainSleep,
                preShiftNap = if (isTight) buildStrategicNap(actualStart, targetShift, commuteMs, prepMs) else null,
                caffeineBufferMs = caffeineBufferMs,
                profile = profile,
                flipPlan48h = null,
                tz = tz
            )
        }

        // CASE 5: Standard Off Day (no immediate shift in 36h) — check if recently completed nights for 48h flip
        val recentNight = workShifts.lastOrNull { it.shiftType == "night" && it.endEpochMs <= nowEpochMs && (nowEpochMs - it.endEpochMs) <= 48 * HOUR_MS }
        val flipIfRecent = recentNight?.let {
            build48HourFlipPlan(
                lastNightShift = it,
                nightsCompleted = countConsecutiveNightsEndingAt(workShifts, it),
                sleepDebtHours = metrics.sleepDebtHours,
                profile = profile,
                tz = tz
            )
        }
        val tonightStart = setLocalTimeOnDay(nowEpochMs, 22, 30, tz).let {
            if (it < nowEpochMs - 2 * HOUR_MS) it + DAY_MS else it
        }
        val extraRecoveryMin = min(90, (metrics.sleepDebtHours * 20).roundToInt()).coerceAtLeast(0)
        val totalMin = (profile.targetSleepMin.toInt() + extraRecoveryMin).coerceAtMost(600)
        val mainSleep = MainSleepWindow(
            startEpochMs = tonightStart,
            endEpochMs = tonightStart + totalMin * MINUTE_MS,
            durationMin = totalMin,
            isAnchorSleep = false,
            tightTurnaroundWarning = false,
            warningMessage = null,
            oneLineWhy = if (extraRecoveryMin > 0) {
                "Includes +${extraRecoveryMin}m capped recovery extension to chip away at 7-day sleep debt."
            } else {
                "Off-day recovery window aligned with your normal nighttime rhythm."
            }
        )
        return buildFinalPlan(
            mode = if (flipIfRecent != null) SleepPlanMode.FLIP_DAY_48H else SleepPlanMode.OFF_DAY_NORMAL,
            activeOrNext = nextShift,
            mainSleep = mainSleep,
            preShiftNap = null,
            caffeineBufferMs = caffeineBufferMs,
            profile = profile,
            flipPlan48h = flipIfRecent,
            tz = tz
        )
    }

    fun computeRecoveryMetrics(
        sleepLogs: List<SleepLog>,
        shifts: List<Shift>,
        profile: UserProfile,
        nowEpochMs: Long = System.currentTimeMillis()
    ): RecoveryMetrics {
        val sevenDaysAgo = nowEpochMs - 7 * DAY_MS
        val recentLogs = sleepLogs.filter { it.endEpochMs >= sevenDaysAgo }
        val targetDailyHours = profile.targetSleepMin / 60.0

        val loggedDays = if (recentLogs.isEmpty()) 0 else min(7, max(1, recentLogs.size))
        val loggedHours = recentLogs.sumOf { it.durationMin } / 60.0
        val expectedHours = if (loggedDays == 0) targetDailyHours * 3.0 else targetDailyHours * loggedDays
        val rawDebt = if (recentLogs.isEmpty()) {
            // Realistic projection if shifts exist but user hasn't logged yet
            val recentNights = shifts.count { it.shiftType == "night" && it.startEpochMs <= nowEpochMs }
            (recentNights * 1.6).coerceIn(0.0, 8.0)
        } else {
            max(0.0, expectedHours - loggedHours)
        }
        val debtHours = (rawDebt * 10.0).roundToInt() / 10.0

        val avgAlertness = if (recentLogs.isEmpty()) 3.4 else recentLogs.map { it.alertnessRating }.average()
        val debtPenalty = (debtHours * 6.5).roundToInt()
        val alertnessBonus = ((avgAlertness - 3.0) * 6.0).roundToInt()
        val score = (94 - debtPenalty + alertnessBonus).coerceIn(20, 100)

        val nightStretchCount = shifts.count {
            it.shiftType == "night" && it.startEpochMs >= (nowEpochMs - 5 * DAY_MS) && it.startEpochMs <= (nowEpochMs + DAY_MS)
        }.coerceAtLeast(shifts.count { it.shiftType == "night" }.coerceAtMost(4))

        return RecoveryMetrics(
            sleepDebtHours = debtHours,
            recoveryScore = score,
            sevenDayLoggedHours = (loggedHours * 10.0).roundToInt() / 10.0,
            sevenDayTargetHours = (expectedHours * 10.0).roundToInt() / 10.0,
            consecutiveNightsDone = nightStretchCount,
            avgAlertness = (avgAlertness * 10.0).roundToInt() / 10.0
        )
    }

    fun build48HourFlipPlan(
        lastNightShift: Shift,
        nightsCompleted: Int,
        sleepDebtHours: Double,
        profile: UserProfile,
        tz: TimeZone
    ): FlipPlan48h {
        val commuteMs = profile.commuteMin * MINUTE_MS
        val windDownMs = profile.windDownMin * MINUTE_MS

        // Anchor sleep: 3.0h to 4.5h based on accumulated sleep debt
        val anchorHours = when {
            sleepDebtHours >= 6.0 -> 4.5
            sleepDebtHours >= 3.5 -> 4.0
            else -> 3.5
        }
        val anchorStart = lastNightShift.endEpochMs + commuteMs + windDownMs
        val anchorEnd = anchorStart + (anchorHours * HOUR_MS).toLong()

        // Afternoon bright sunlight cue (30m after waking from anchor sleep, for 90m)
        val sunlightStart = anchorEnd + 30 * MINUTE_MS
        val sunlightEnd = sunlightStart + 90 * MINUTE_MS

        // Night 1 recovery sleep (capped safe debt repayment, max +90m over target)
        val night1Start = setLocalTimeOnDay(anchorEnd, 22, 0, tz).let {
            if (it <= anchorEnd + 4 * HOUR_MS) anchorEnd + 6 * HOUR_MS else it
        }
        val safeDebtBoostMin = min(90, (sleepDebtHours * 18).roundToInt()).coerceAtLeast(30)
        val night1DurationMin = (profile.targetSleepMin.toInt() + safeDebtBoostMin).coerceAtMost(570)
        val night1End = night1Start + night1DurationMin * MINUTE_MS

        // Day 2 morning light + normal night reset
        val day2LightStart = night1End + 20 * MINUTE_MS
        val day2LightEnd = day2LightStart + 45 * MINUTE_MS
        val night2Start = setLocalTimeOnDay(night1End, 22, 30, tz)
        val night2End = night2Start + profile.targetSleepMin * MINUTE_MS

        val steps = listOf(
            FlipDayStep(
                label = "Day 1 • Morning Anchor Sleep",
                timeRangeText = "${formatTime(anchorStart, tz)} – ${formatTime(anchorEnd, tz)} (${formatHours(anchorHours)})",
                startEpochMs = anchorStart,
                endEpochMs = anchorEnd,
                accentType = "sleep",
                oneLineWhy = "Short anchor sleep clears immediate exhaustion while keeping sleep drive strong for tonight."
            ),
            FlipDayStep(
                label = "Day 1 • Afternoon Sunlight Cue",
                timeRangeText = "${formatTime(sunlightStart, tz)} – ${formatTime(sunlightEnd, tz)}",
                startEpochMs = sunlightStart,
                endEpochMs = sunlightEnd,
                accentType = "light",
                oneLineWhy = "Outdoor daylight right after waking pulls your circadian clock back toward daytime."
            ),
            FlipDayStep(
                label = "Night 1 • Extended Recovery Sleep",
                timeRangeText = "${formatTime(night1Start, tz)} – ${formatTime(night1End, tz)} (${formatHours(night1DurationMin / 60.0)})",
                startEpochMs = night1Start,
                endEpochMs = night1End,
                accentType = "night_reset",
                oneLineWhy = "Capped +${safeDebtBoostMin}m extension pays down sleep debt without triggering daytime grogginess."
            ),
            FlipDayStep(
                label = "Day 2 • Morning Light + Night Reset",
                timeRangeText = "Light ${formatTime(day2LightStart, tz)} • Bed ${formatTime(night2Start, tz)}",
                startEpochMs = night2Start,
                endEpochMs = night2End,
                accentType = "light",
                oneLineWhy = "Morning daylight locks in your daytime schedule so you feel normal on your days off."
            )
        )

        return FlipPlan48h(
            active = true,
            nightsCompletedCount = nightsCompleted.coerceAtLeast(1),
            anchorSleepHours = anchorHours,
            steps = steps,
            summaryLine = "After ${nightsCompleted}x 12h nights: ${formatHours(anchorHours)} anchor nap, afternoon light, then normal night sleep."
        )
    }

    private fun buildFinalPlan(
        mode: SleepPlanMode,
        activeOrNext: Shift?,
        mainSleep: MainSleepWindow,
        preShiftNap: PreShiftNapRecommendation?,
        caffeineBufferMs: Long,
        profile: UserProfile,
        flipPlan48h: FlipPlan48h?,
        tz: TimeZone
    ): ComputedSleepPlan {
        // RULE 5: Caffeine & Light strictly derived from mainSleep.startEpochMs
        val cutoffMs = mainSleep.startEpochMs - caffeineBufferMs
        val bufferHours = (caffeineBufferMs.toDouble() / HOUR_MS * 10.0).roundToInt() / 10.0
        val caffeineCutoff = CaffeineCutoff(
            cutoffEpochMs = cutoffMs,
            bufferHours = bufferHours,
            oneLineWhy = "Stopping caffeine ${formatHours(bufferHours)} before ${formatTime(mainSleep.startEpochMs, tz)} protects deep daytime sleep."
        )

        val lightList = mutableListOf<LightGuidance>()
        if (activeOrNext != null && activeOrNext.shiftType == "night") {
            // Bright light early in night shift (first 3h)
            lightList.add(
                LightGuidance(
                    startEpochMs = activeOrNext.startEpochMs,
                    endEpochMs = activeOrNext.startEpochMs + 3 * HOUR_MS,
                    action = LightAction.SEEK_BRIGHT_LIGHT,
                    headline = "Bright light during first 3h of shift",
                    oneLineWhy = "Bright clinical lighting early in your shift helps suppress melatonin until handoff."
                )
            )
            // Sunglasses / minimize bright light on commute home
            if (profile.sunglassesReminder) {
                lightList.add(
                    LightGuidance(
                        startEpochMs = activeOrNext.endEpochMs,
                        endEpochMs = mainSleep.startEpochMs,
                        action = LightAction.BLOCK_LIGHT_SUNGLASSES,
                        headline = "Wear dark sunglasses on the drive home",
                        oneLineWhy = "Blocking 07:00 morning sun stops your brain from thinking the workday just started."
                    )
                )
            }
        } else {
            lightList.add(
                LightGuidance(
                    startEpochMs = mainSleep.startEpochMs - 60 * MINUTE_MS,
                    endEpochMs = mainSleep.startEpochMs,
                    action = LightAction.DIM_WIND_DOWN,
                    headline = "Dim screens 60m before main sleep",
                    oneLineWhy = "Lower indoor light helps your sleep window start smoothly on schedule."
                )
            )
        }

        return ComputedSleepPlan(
            mode = mode,
            activeOrNextShift = activeOrNext,
            mainSleep = mainSleep,
            preShiftNap = preShiftNap,
            caffeineCutoff = caffeineCutoff,
            lightGuidance = lightList,
            flipPlan48h = flipPlan48h,
            timezoneId = tz.id
        )
    }

    fun computeNapWakeAlarmEpochMs(napStartEpochMs: Long, durationMin: Int): Long {
        return napStartEpochMs + durationMin.coerceIn(1, 240) * MINUTE_MS
    }

    private fun buildPreFirstNightNap(
        firstNightStartMs: Long,
        commuteMs: Long,
        prepMs: Long,
        freeHoursBefore: Double,
        learnedNap: Pair<Int, String?>
    ): PreShiftNapRecommendation {
        val latestNapEnd = firstNightStartMs - commuteMs - prepMs - 30 * MINUTE_MS
        val durationMin = if (freeHoursBefore < 2.5) 20 else learnedNap.first
        val napStart = latestNapEnd - durationMin * MINUTE_MS
        val wakeAlarm = computeNapWakeAlarmEpochMs(napStart, durationMin)
        val prepAlarm = firstNightStartMs - commuteMs - prepMs

        val why = if (durationMin >= 60) {
            "A ${durationMin}m full-cycle nap banks sleep pressure relief before your 03:00 circadian dip."
        } else {
            "A 20m power nap boosts alertness without deep-sleep inertia when time is tight."
        }

        return PreShiftNapRecommendation(
            startEpochMs = napStart,
            endEpochMs = wakeAlarm,
            durationMin = durationMin,
            wakeAlarmEpochMs = wakeAlarm,
            prepAlarmEpochMs = prepAlarm,
            oneLineWhy = why,
            adaptiveNote = learnedNap.second
        )
    }

    private fun buildStrategicNap(
        afterSleepEndMs: Long,
        nextShift: Shift?,
        commuteMs: Long,
        prepMs: Long
    ): PreShiftNapRecommendation? {
        nextShift ?: return null
        val prepAlarm = nextShift.startEpochMs - commuteMs - prepMs
        val napEnd = max(afterSleepEndMs + 20 * MINUTE_MS, prepAlarm - 15 * MINUTE_MS)
        val napStart = napEnd - 20 * MINUTE_MS
        return PreShiftNapRecommendation(
            startEpochMs = napStart,
            endEpochMs = napEnd,
            durationMin = 20,
            wakeAlarmEpochMs = napEnd,
            prepAlarmEpochMs = prepAlarm,
            oneLineWhy = "Strategic 20m power nap bridges a tight turnaround before shift prep starts."
        )
    }

    private fun resolveAdaptiveNapDuration(napHistory: List<NapSession>): Pair<Int, String?> {
        if (napHistory.isEmpty()) return 90 to null
        val shortAvg = napHistory.filter { it.plannedMin <= 30 }.map { it.alertnessAfter }.average()
        val fullAvg = napHistory.filter { it.plannedMin >= 60 }.map { it.alertnessAfter }.average()
        return when {
            !shortAvg.isNaN() && !fullAvg.isNaN() && shortAvg > fullAvg + 0.4 ->
                20 to "Tuned to 20m based on your higher post-nap alertness (${String.format(Locale.US, "%.1f", shortAvg)}/5)."
            !fullAvg.isNaN() ->
                90 to "Tuned to 90m full cycle from your nap history (${String.format(Locale.US, "%.1f", fullAvg)}/5 alertness)."
            else -> 90 to null
        }
    }

    private fun countConsecutiveNightsEndingAt(sortedShifts: List<Shift>, lastShift: Shift): Int {
        val idx = sortedShifts.indexOfFirst { it.startEpochMs == lastShift.startEpochMs }
        if (idx < 0) return 1
        var count = 1
        var cursor = sortedShifts[idx]
        for (i in idx - 1 downTo 0) {
            val prev = sortedShifts[i]
            val gapHours = (cursor.startEpochMs - prev.endEpochMs).toDouble() / HOUR_MS
            if (prev.shiftType == "night" && gapHours in 0.0..18.0) {
                count++
                cursor = prev
            } else {
                break
            }
        }
        return count
    }

    private fun buildTightWarning(availableMin: Int): String {
        val hrs = max(0.5, availableMin / 60.0)
        return "Turnaround too tight for full sleep — max ${formatHours(hrs)} available. Protect this block and add a 20m strategic nap if possible."
    }

    private fun setLocalTimeOnDay(referenceMs: Long, hour24: Int, minute: Int, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = referenceMs
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Computes the immediate NEXT upcoming milestone in strict chronological order across:
     * Pre-Shift Nap -> Caffeine Cutoff -> Main Sleep -> Wake, relative to real `nowEpochMs`.
     */
    fun computeNextChronologicalMilestone(
        plan: ComputedSleepPlan,
        nowEpochMs: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault()
    ): NextChronologicalMilestone {
        val candidates = mutableListOf<NextChronologicalMilestone>()

        plan.preShiftNap?.let { nap ->
            if (nap.startEpochMs > nowEpochMs) {
                candidates.add(
                    NextChronologicalMilestone(
                        type = NextMilestoneType.PRE_SHIFT_NAP,
                        label = "PRE-SHIFT NAP IN",
                        targetEpochMs = nap.startEpochMs,
                        windowText = "${formatTime(nap.startEpochMs, tz)} – ${formatTime(nap.endEpochMs, tz)}"
                    )
                )
            }
        }

        if (plan.caffeineCutoff.cutoffEpochMs > nowEpochMs) {
            candidates.add(
                NextChronologicalMilestone(
                    type = NextMilestoneType.CAFFEINE_CUTOFF,
                    label = "CAFFEINE CUTOFF IN",
                    targetEpochMs = plan.caffeineCutoff.cutoffEpochMs,
                    windowText = formatTime(plan.caffeineCutoff.cutoffEpochMs, tz)
                )
            )
        }

        if (plan.mainSleep.startEpochMs > nowEpochMs) {
            candidates.add(
                NextChronologicalMilestone(
                    type = NextMilestoneType.MAIN_SLEEP,
                    label = if (plan.mainSleep.isAnchorSleep) "ANCHOR SLEEP IN" else "MAIN SLEEP IN",
                    targetEpochMs = plan.mainSleep.startEpochMs,
                    windowText = "${formatTime(plan.mainSleep.startEpochMs, tz)} – ${formatTime(plan.mainSleep.endEpochMs, tz)}"
                )
            )
        }

        if (plan.mainSleep.endEpochMs > nowEpochMs) {
            candidates.add(
                NextChronologicalMilestone(
                    type = NextMilestoneType.WAKE,
                    label = "WAKE ALARM IN",
                    targetEpochMs = plan.mainSleep.endEpochMs,
                    windowText = formatTime(plan.mainSleep.endEpochMs, tz)
                )
            )
        }

        return candidates.minByOrNull { it.targetEpochMs } ?: NextChronologicalMilestone(
            type = NextMilestoneType.MAIN_SLEEP,
            label = "NEXT SLEEP WINDOW",
            targetEpochMs = plan.mainSleep.startEpochMs,
            windowText = "${formatTime(plan.mainSleep.startEpochMs, tz)} – ${formatTime(plan.mainSleep.endEpochMs, tz)}"
        )
    }

    /**
     * Evaluates whether the 48h Flip Plan & Night Shift Receipt are unlocked.
     * Strictly unlocks ONLY AFTER the LAST night of the consecutive night chain has ended.
     */
    fun evaluateFlipUnlockStatus(
        shifts: List<Shift>,
        nowEpochMs: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault()
    ): FlipUnlockStatus {
        val nights = shifts
            .filter { it.shiftType == "night" && it.endEpochMs > it.startEpochMs }
            .sortedBy { it.startEpochMs }

        if (nights.isEmpty()) {
            return FlipUnlockStatus(
                unlocked = false,
                lastNightShift = null,
                nightsInChain = 0,
                lastNightWeekday = "",
                lockMessage = "Add a night shift stretch to unlock your 48h Flip Plan."
            )
        }

        // Partition night shifts into consecutive chains (gap <= 18h between nights)
        val chains = mutableListOf<MutableList<Shift>>()
        for (night in nights) {
            val lastChain = chains.lastOrNull()
            if (lastChain != null) {
                val gapHours = (night.startEpochMs - lastChain.last().endEpochMs).toDouble() / HOUR_MS
                if (gapHours in 0.0..18.0) {
                    lastChain.add(night)
                    continue
                }
            }
            chains.add(mutableListOf(night))
        }

        // Select the active/upcoming chain if one has not yet ended, else the most recent completed chain
        val activeOrUpcomingChain = chains.firstOrNull { it.last().endEpochMs > nowEpochMs }
        val recentlyCompletedChain = chains.lastOrNull {
            it.last().endEpochMs <= nowEpochMs && (nowEpochMs - it.last().endEpochMs) <= 72 * HOUR_MS
        }
        val targetChain = recentlyCompletedChain?.takeIf { activeOrUpcomingChain == null || (activeOrUpcomingChain.first().startEpochMs - nowEpochMs) > 36 * HOUR_MS }
            ?: activeOrUpcomingChain
            ?: chains.last()

        val lastNight = targetChain.last()
        val weekday = formatWeekdayShort(lastNight.startEpochMs, tz)
        val unlocked = nowEpochMs >= lastNight.endEpochMs

        return FlipUnlockStatus(
            unlocked = unlocked,
            lastNightShift = lastNight,
            nightsInChain = targetChain.size,
            lastNightWeekday = weekday,
            lockMessage = if (unlocked) {
                "48h Flip Plan unlocked after ${targetChain.size}x nights."
            } else {
                "Flip plan unlocks after your last night ($weekday)"
            }
        )
    }

    /**
     * Always produces an exact 7-calendar-day trend ending on `nowEpochMs` (oldest -> today).
     * Missing days have `log = null` so the UI explicitly displays "no log".
     */
    fun buildSevenDaySleepTrend(
        logs: List<SleepLog>,
        nowEpochMs: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault()
    ): List<DailySleepTrendEntry> {
        val todayStartCal = Calendar.getInstance(tz).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        fun dayKey(epochMs: Long): String {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = epochMs }
            return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        }

        val logsByDay = logs.groupBy { dayKey(it.endEpochMs) }
        val result = mutableListOf<DailySleepTrendEntry>()

        for (offset in 6 downTo 0) {
            val dayCal = (todayStartCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val dayMs = dayCal.timeInMillis
            val key = dayKey(dayMs)
            val dayLogs = logsByDay[key].orEmpty()
            val mergedLog = if (dayLogs.isEmpty()) {
                null
            } else if (dayLogs.size == 1) {
                dayLogs.first()
            } else {
                val primary = dayLogs.maxByOrNull { it.endEpochMs } ?: dayLogs.first()
                primary.copy(
                    durationMin = dayLogs.sumOf { it.durationMin }.coerceAtMost(960L),
                    alertnessRating = dayLogs.map { it.alertnessRating }.average().roundToInt().toLong().coerceIn(1L, 5L)
                )
            }
            result.add(
                DailySleepTrendEntry(
                    dayStartEpochMs = dayMs,
                    shortDayLabel = formatWeekdayShort(dayMs, tz),
                    fullDayLabel = formatShortDay(dayMs, tz),
                    log = mergedLog
                )
            )
        }
        return result
    }

    fun formatTime(epochMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        fmt.timeZone = tz
        return fmt.format(Date(epochMs))
    }

    fun formatWeekdayShort(epochMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("EEE", Locale.US)
        fmt.timeZone = tz
        return fmt.format(Date(epochMs))
    }

    fun formatShortDay(epochMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("EEE, MMM d", Locale.US)
        fmt.timeZone = tz
        return fmt.format(Date(epochMs))
    }

    fun formatHours(hours: Double): String {
        val rounded = (hours * 10.0).roundToInt() / 10.0
        return if (abs(rounded - rounded.toInt()) < 0.05) "${rounded.toInt()}h" else "${rounded}h"
    }

    fun formatCountdown(targetEpochMs: Long, nowEpochMs: Long): String {
        val diffSec = max(0L, (targetEpochMs - nowEpochMs) / 1000L)
        val hours = diffSec / 3600
        val mins = (diffSec % 3600) / 60
        val secs = diffSec % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
