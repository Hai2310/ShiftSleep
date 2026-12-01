package com.example

import com.example.domain.NextMilestoneType
import com.example.domain.RosterParser
import com.example.domain.Shift
import com.example.domain.SleepAlgorithm
import com.example.domain.SleepLog
import com.example.domain.SleepPlanMode
import com.example.domain.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Unit Test Suite for ShiftSleep SleepAlgorithm & RosterParser covering all edge cases
 * plus the sample 3-night nurse schedule verification (Mon-Wed 19:00-07:00 + 3 days off).
 */
class SleepAlgorithmTest {

    private fun epochAt(
        year: Int,
        monthZeroBased: Int,
        day: Int,
        hour: Int,
        min: Int,
        tz: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(tz).apply {
            set(year, monthZeroBased, day, hour, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun legacyProfile(tz: TimeZone = TimeZone.getDefault()) = UserProfile(
        userId = "rn_test",
        timezone = tz.id,
        targetSleepMin = 480L,
        commuteMin = 25L,
        prepMin = 45L,
        windDownMin = 30L,
        caffeineBufferMin = 480L
    )

    @Test
    fun test1_consecutiveCrossMidnightNights_computesSingleContinuousDaytimeBlockAndCaffeine() {
        val tz = TimeZone.getDefault()
        val profile = legacyProfile(tz)
        val s1Start = epochAt(2026, Calendar.DECEMBER, 1, 19, 0, tz)
        val s1End = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, tz)
        val s2Start = epochAt(2026, Calendar.DECEMBER, 2, 19, 0, tz)
        val s2End = epochAt(2026, Calendar.DECEMBER, 3, 7, 0, tz)

        val shifts = listOf(
            Shift(id = "n1", startEpochMs = s1Start, endEpochMs = s1End, shiftType = "night", timezone = tz.id),
            Shift(id = "n2", startEpochMs = s2Start, endEpochMs = s2End, shiftType = "night", timezone = tz.id)
        )
        // Check right at 07:05 when getting off night 1
        val now = epochAt(2026, Calendar.DECEMBER, 2, 7, 5, tz)
        val plan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = now, tz = tz)

        assertEquals(SleepPlanMode.NIGHT_STRETCH, plan.mode)
        // Expected start: 07:00 + 25m commute + 30m windDown = 07:55
        val expectedStart = s1End + (25 + 30) * 60_000L
        assertEquals(expectedStart, plan.mainSleep.startEpochMs)
        assertFalse(plan.mainSleep.tightTurnaroundWarning)
        // Caffeine cutoff strictly derived from mainSleep.startEpochMs - 8h
        assertEquals(expectedStart - 480L * 60_000L, plan.caffeineCutoff.cutoffEpochMs)
    }

    @Test
    fun test2_shift24Hour_computesImmediatePostTourRecovery() {
        val tz = TimeZone.getDefault()
        val profile = legacyProfile(tz)
        val s1Start = epochAt(2026, Calendar.DECEMBER, 1, 7, 0, tz)
        val s1End = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, tz) // 24h continuous tour
        val shifts = listOf(
            Shift(id = "h24_1", startEpochMs = s1Start, endEpochMs = s1End, shiftType = "h24", timezone = tz.id)
        )
        val now = epochAt(2026, Calendar.DECEMBER, 2, 7, 10, tz)
        val plan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = now, tz = tz)

        assertEquals(SleepPlanMode.SHIFT_24H_RECOVERY, plan.mode)
        assertTrue(plan.mainSleep.durationMin >= 480)
        assertFalse(plan.mainSleep.tightTurnaroundWarning)
    }

    @Test
    fun test3_tightTurnaroundUnder5Hours_emitsHonestWarningAndStrategicNap() {
        val tz = TimeZone.getDefault()
        val profile = legacyProfile(tz)
        val s1Start = epochAt(2026, Calendar.DECEMBER, 1, 19, 0, tz)
        val s1End = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, tz)
        val s2Start = epochAt(2026, Calendar.DECEMBER, 2, 12, 30, tz)
        val s2End = epochAt(2026, Calendar.DECEMBER, 2, 23, 30, tz)
        val shifts = listOf(
            Shift(id = "t1", startEpochMs = s1Start, endEpochMs = s1End, shiftType = "night", timezone = tz.id),
            Shift(id = "t2", startEpochMs = s2Start, endEpochMs = s2End, shiftType = "night", timezone = tz.id)
        )
        val now = epochAt(2026, Calendar.DECEMBER, 2, 7, 5, tz)
        val plan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = now, tz = tz)

        assertTrue(plan.mainSleep.tightTurnaroundWarning)
        val warning = requireNotNull(plan.mainSleep.warningMessage)
        assertTrue(warning.contains("Turnaround too tight"))
        assertFalse(warning.contains("Optimal", ignoreCase = true))
        assertNotNull(plan.preShiftNap)
    }

    @Test
    fun test4_singleDayOffBetweenNightStretches_staysBridgedNearNightRhythm() {
        val tz = TimeZone.getDefault()
        val profile = legacyProfile(tz)
        val s1Start = epochAt(2026, Calendar.DECEMBER, 1, 19, 0, tz)
        val s1End = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, tz)
        val s2Start = epochAt(2026, Calendar.DECEMBER, 3, 19, 0, tz)
        val s2End = epochAt(2026, Calendar.DECEMBER, 4, 7, 0, tz)
        val shifts = listOf(
            Shift(id = "b1", startEpochMs = s1Start, endEpochMs = s1End, shiftType = "night", timezone = tz.id),
            Shift(id = "b2", startEpochMs = s2Start, endEpochMs = s2End, shiftType = "night", timezone = tz.id)
        )
        val now = epochAt(2026, Calendar.DECEMBER, 2, 7, 15, tz)
        val plan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = now, tz = tz)

        assertEquals(SleepPlanMode.SINGLE_OFF_BRIDGE, plan.mode)
        assertFalse(plan.mainSleep.isAnchorSleep)
        assertNotNull(plan.preShiftNap)
    }

    @Test
    fun test5_afterFinalNight_generates48HourFlipPlanWithAnchorSleep() {
        val tz = TimeZone.getDefault()
        val profile = legacyProfile(tz)
        val s1Start = epochAt(2026, Calendar.DECEMBER, 1, 19, 0, tz)
        val s1End = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, tz)
        val s2Start = epochAt(2026, Calendar.DECEMBER, 2, 19, 0, tz)
        val s2End = epochAt(2026, Calendar.DECEMBER, 3, 7, 0, tz)
        val s3Start = epochAt(2026, Calendar.DECEMBER, 3, 19, 0, tz)
        val s3End = epochAt(2026, Calendar.DECEMBER, 4, 7, 0, tz)
        val shifts = listOf(
            Shift(id = "f1", startEpochMs = s1Start, endEpochMs = s1End, shiftType = "night", timezone = tz.id),
            Shift(id = "f2", startEpochMs = s2Start, endEpochMs = s2End, shiftType = "night", timezone = tz.id),
            Shift(id = "f3", startEpochMs = s3Start, endEpochMs = s3End, shiftType = "night", timezone = tz.id)
        )
        val logs = listOf(
            SleepLog(id = "l1", startEpochMs = s1End, endEpochMs = s1End + 330 * 60_000L, durationMin = 330L, alertnessRating = 3L),
            SleepLog(id = "l2", startEpochMs = s2End, endEpochMs = s2End + 330 * 60_000L, durationMin = 330L, alertnessRating = 2L)
        )
        val now = epochAt(2026, Calendar.DECEMBER, 4, 7, 10, tz)
        val plan = SleepAlgorithm.computePlan(shifts, profile, sleepLogs = logs, nowEpochMs = now, tz = tz)

        assertEquals(SleepPlanMode.FLIP_DAY_48H, plan.mode)
        assertTrue(plan.mainSleep.isAnchorSleep)
        val flip = requireNotNull(plan.flipPlan48h)
        assertEquals(3, flip.nightsCompletedCount)
        assertEquals(4, flip.steps.size)
        assertTrue(flip.anchorSleepHours in 3.5..4.5)
    }

    @Test
    fun test6_systemTimezoneAndMessyRosterOverlapDetection() {
        val sysTz = TimeZone.getDefault()
        val profile = UserProfile(userId = "rn_sys")
        val shiftStart = epochAt(2026, Calendar.DECEMBER, 1, 19, 0, sysTz)
        val shiftEnd = epochAt(2026, Calendar.DECEMBER, 2, 7, 0, sysTz)
        val plan = SleepAlgorithm.computePlan(
            shifts = listOf(Shift(id = "s1", startEpochMs = shiftStart, endEpochMs = shiftEnd, shiftType = "night")),
            profile = profile,
            nowEpochMs = epochAt(2026, Calendar.DECEMBER, 1, 14, 0, sysTz),
            tz = sysTz
        )
        assertEquals(sysTz.id, plan.timezoneId)
        assertNotNull(plan.preShiftNap)

        // Messy text paste with overlap conflict
        val messy = "Mon 19:00-07:00\nMon 21:00-05:00"
        val parsed = RosterParser.parseMessyTextRoster(messy, sysTz.id)
        assertEquals(2, parsed.drafts.size)
        assertTrue(parsed.drafts.any { it.hasOverlapConflict })
        assertTrue(parsed.warnings.any { it.contains("overlapping", ignoreCase = true) })
    }

    @Test
    fun test7_sampleThreeNightScheduleMonWed_verifiesNapMainSleepCaffeineFlipLockAndSevenDayTrend() {
        val tz = TimeZone.getDefault()
        // Default UserProfile: commuteMin=30, prepMin=60, windDownMin=25, targetSleepMin=480, caffeineBufferMin=480
        val profile = UserProfile(userId = "rn_sample")

        // 3x 12h nights 19:00-07:00 Mon-Wed (Dec 7, Dec 8, Dec 9, 2026), then 3 days off (Thu-Sat)
        val monShiftStart = epochAt(2026, Calendar.DECEMBER, 7, 19, 0, tz)
        val monShiftEnd = epochAt(2026, Calendar.DECEMBER, 8, 7, 0, tz)
        val tueShiftStart = epochAt(2026, Calendar.DECEMBER, 8, 19, 0, tz)
        val tueShiftEnd = epochAt(2026, Calendar.DECEMBER, 9, 7, 0, tz)
        val wedShiftStart = epochAt(2026, Calendar.DECEMBER, 9, 19, 0, tz)
        val wedShiftEnd = epochAt(2026, Calendar.DECEMBER, 10, 7, 0, tz)

        val shifts = listOf(
            Shift(id = "mon", startEpochMs = monShiftStart, endEpochMs = monShiftEnd, shiftType = "night", unitLabel = "ICU Night 1"),
            Shift(id = "tue", startEpochMs = tueShiftStart, endEpochMs = tueShiftEnd, shiftType = "night", unitLabel = "ICU Night 2"),
            Shift(id = "wed", startEpochMs = wedShiftStart, endEpochMs = wedShiftEnd, shiftType = "night", unitLabel = "ICU Night 3")
        )

        // 1. Check Mon 09:30 -> Today must show Pre-Shift Nap 15:30-17:00 as the NEXT action
        val mon0930 = epochAt(2026, Calendar.DECEMBER, 7, 9, 30, tz)
        val monPlan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = mon0930, tz = tz)

        val nap = requireNotNull(monPlan.preShiftNap)
        assertEquals("15:30", SleepAlgorithm.formatTime(nap.startEpochMs, tz))
        assertEquals("17:00", SleepAlgorithm.formatTime(nap.endEpochMs, tz))
        assertEquals(90, nap.durationMin)

        // Chronological next milestone at Mon 09:30 must be PRE_SHIFT_NAP (6h 00m away)
        val monNext = SleepAlgorithm.computeNextChronologicalMilestone(monPlan, mon0930, tz)
        assertEquals(NextMilestoneType.PRE_SHIFT_NAP, monNext.type)
        assertEquals("15:30", SleepAlgorithm.formatTime(monNext.targetEpochMs, tz))
        assertEquals("15:30 – 17:00", monNext.windowText)
        assertEquals(360L, (monNext.targetEpochMs - mon0930) / 60_000L)

        // Post-shift main sleep (Tue morning) = 07:55-15:55; Caffeine cutoff = 23:55
        assertEquals("07:55", SleepAlgorithm.formatTime(monPlan.mainSleep.startEpochMs, tz))
        assertEquals("15:55", SleepAlgorithm.formatTime(monPlan.mainSleep.endEpochMs, tz))
        assertEquals("23:55", SleepAlgorithm.formatTime(monPlan.caffeineCutoff.cutoffEpochMs, tz))

        // Flip plan & Night Shift Receipt MUST be locked before Wed night ends
        val flipBefore = SleepAlgorithm.evaluateFlipUnlockStatus(shifts, mon0930, tz)
        assertFalse(flipBefore.unlocked)
        assertEquals("Flip plan unlocks after your last night (Wed)", flipBefore.lockMessage)
        assertNull(monPlan.flipPlan48h)

        // 2. Check Tue 07:10 (right after Night 1 ends) -> Main sleep 07:55-15:55, caffeine cutoff 23:55
        val tue0710 = epochAt(2026, Calendar.DECEMBER, 8, 7, 10, tz)
        val tuePlan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = tue0710, tz = tz)
        assertEquals(SleepPlanMode.NIGHT_STRETCH, tuePlan.mode)
        assertEquals("07:55", SleepAlgorithm.formatTime(tuePlan.mainSleep.startEpochMs, tz))
        assertEquals("15:55", SleepAlgorithm.formatTime(tuePlan.mainSleep.endEpochMs, tz))
        assertEquals("23:55", SleepAlgorithm.formatTime(tuePlan.caffeineCutoff.cutoffEpochMs, tz))
        val tueNext = SleepAlgorithm.computeNextChronologicalMilestone(tuePlan, tue0710, tz)
        assertEquals(NextMilestoneType.MAIN_SLEEP, tueNext.type)
        assertEquals("07:55", SleepAlgorithm.formatTime(tueNext.targetEpochMs, tz))
        assertFalse(SleepAlgorithm.evaluateFlipUnlockStatus(shifts, tue0710, tz).unlocked)

        // 3. Check Thu 07:15 (after LAST night Wed 19:00-07:00 has ended) -> 48h Flip Plan unlocks!
        val thu0715 = epochAt(2026, Calendar.DECEMBER, 10, 7, 15, tz)
        val flipAfter = SleepAlgorithm.evaluateFlipUnlockStatus(shifts, thu0715, tz)
        assertTrue(flipAfter.unlocked)
        val thuPlan = SleepAlgorithm.computePlan(shifts, profile, nowEpochMs = thu0715, tz = tz)
        assertEquals(SleepPlanMode.FLIP_DAY_48H, thuPlan.mode)
        assertNotNull(thuPlan.flipPlan48h)

        // 4. Nap wake alarm bug regression check: 09:31 + 90m = 11:01 (never 23:01!)
        val start0931 = epochAt(2026, Calendar.DECEMBER, 7, 9, 31, tz)
        val wake90 = SleepAlgorithm.computeNapWakeAlarmEpochMs(start0931, 90)
        assertEquals("11:01", SleepAlgorithm.formatTime(wake90, tz))

        // 5. 7-day sleep trend must ALWAYS return 7 calendar days with missing days as null ("no log")
        val partialLogs = listOf(
            SleepLog(id = "d1", startEpochMs = monShiftEnd + 55 * 60_000L, endEpochMs = monShiftEnd + 475 * 60_000L, durationMin = 420L),
            SleepLog(id = "d2", startEpochMs = tueShiftEnd + 55 * 60_000L, endEpochMs = tueShiftEnd + 445 * 60_000L, durationMin = 390L),
            SleepLog(id = "d3", startEpochMs = wedShiftEnd + 55 * 60_000L, endEpochMs = wedShiftEnd + 295 * 60_000L, durationMin = 240L)
        )
        val trend = SleepAlgorithm.buildSevenDaySleepTrend(partialLogs, thu0715, tz)
        assertEquals(7, trend.size)
        assertEquals(3, trend.count { it.log != null })
        assertEquals(4, trend.count { it.log == null })
    }
}
