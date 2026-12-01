package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

import java.util.TimeZone

// --- FIRESTORE DATA MODELS (1:1 PARITY WITH firestore.rules & firebase-blueprint.json) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = "Registered Nurse (12h)",
    val shiftPattern: String = "12h Nights",
    val timezone: String = TimeZone.getDefault().id,
    val targetSleepMin: Long = 480L,       // 8.0h default (360..600)
    val commuteMin: Long = 30L,            // 30m each way
    val prepMin: Long = 60L,               // 60m before shift
    val windDownMin: Long = 25L,           // 25m after returning home
    val caffeineBufferMin: Long = 480L,    // 8h before main sleep (360..600)
    val planTier: String = "free",         // free | pro_trial | pro | team
    val referralCode: String = "RN7K2P",
    val proBonusDays: Long = 0L,           // 0..180 max 6 months
    val trialEndEpochMs: Long = 0L,
    val activeBuddyGroupId: String = "",
    val onboardingCompleted: Boolean = false,
    val notifyMainSleep: Boolean = true,
    val notifyPreShiftNap: Boolean = true,
    val notifyWakeAlarm: Boolean = true,
    val notifyCaffeineCutoff: Boolean = true,
    val healthConnectEnabled: Boolean = false,
    val sunglassesReminder: Boolean = true,
    val paywallVariant: String = "A",      // A: 48h Flip Recovery | B: Pre-Shift Nap + Caffeine
    val paywallTriggerCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shift(
    @DocumentId val id: String = "",
    val userId: String = "",
    val startEpochMs: Long = 0L,
    val endEpochMs: Long = 0L,
    val shiftType: String = "night",       // night | day | h24 | off
    val source: String = "template",       // ocr | paste | template | manual
    val timezone: String = TimeZone.getDefault().id,
    val unitLabel: String = "",            // Stripped automatically from Share Cards
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SleepLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val startEpochMs: Long = 0L,
    val endEpochMs: Long = 0L,
    val durationMin: Long = 420L,
    val source: String = "manual",         // manual | day_sleep | health_connect
    val alertnessRating: Long = 3L,        // 1..5
    val drowsyDrivingFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NapSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val plannedMin: Long = 90L,
    val actualMin: Long = 90L,
    val startedEpochMs: Long = 0L,
    val endedEpochMs: Long = 0L,
    val alertnessAfter: Long = 4L,         // 1..5
    val soundType: String = "brown_noise",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BuddyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val createdBy: String = "",
    val streakDays: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val memberCount: Long = 0L,
    val lastSyncDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- COMPUTED SLEEP ALGORITHM DOMAIN OUTPUTS ---

enum class SleepPlanMode {
    NIGHT_STRETCH,
    PRE_FIRST_NIGHT,
    FLIP_DAY_48H,
    SINGLE_OFF_BRIDGE,
    DAY_SHIFT_STANDARD,
    SHIFT_24H_RECOVERY,
    OFF_DAY_NORMAL
}

enum class LightAction {
    SEEK_BRIGHT_LIGHT,
    BLOCK_LIGHT_SUNGLASSES,
    DIM_WIND_DOWN
}

data class LightGuidance(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val action: LightAction,
    val headline: String,
    val oneLineWhy: String
)

data class PreShiftNapRecommendation(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMin: Int,
    val wakeAlarmEpochMs: Long,
    val prepAlarmEpochMs: Long,
    val oneLineWhy: String,
    val adaptiveNote: String? = null
)

data class MainSleepWindow(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMin: Int,
    val isAnchorSleep: Boolean,
    val tightTurnaroundWarning: Boolean,
    val warningMessage: String?,
    val oneLineWhy: String
)

data class CaffeineCutoff(
    val cutoffEpochMs: Long,
    val bufferHours: Double,
    val oneLineWhy: String
)

data class FlipDayStep(
    val label: String,
    val timeRangeText: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val accentType: String, // "sleep" | "light" | "caffeine" | "night_reset"
    val oneLineWhy: String
)

data class FlipPlan48h(
    val active: Boolean,
    val nightsCompletedCount: Int,
    val anchorSleepHours: Double,
    val steps: List<FlipDayStep>,
    val summaryLine: String
)

data class RecoveryMetrics(
    val sleepDebtHours: Double,
    val recoveryScore: Int,               // 0..100
    val sevenDayLoggedHours: Double,
    val sevenDayTargetHours: Double,
    val consecutiveNightsDone: Int,
    val avgAlertness: Double
)

data class ComputedSleepPlan(
    val mode: SleepPlanMode,
    val activeOrNextShift: Shift?,
    val mainSleep: MainSleepWindow,
    val preShiftNap: PreShiftNapRecommendation?,
    val caffeineCutoff: CaffeineCutoff,
    val lightGuidance: List<LightGuidance>,
    val flipPlan48h: FlipPlan48h?,
    val timezoneId: String,
    val recalculatedNotice: String? = null
)

data class ParsedShiftDraft(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val shiftType: String,
    val unitLabel: String = "",
    val hasOverlapConflict: Boolean = false
)

data class ParseRosterResult(
    val drafts: List<ParsedShiftDraft>,
    val warnings: List<String>,
    val source: String
)

enum class AmbientSoundType(val id: String, val label: String, val description: String) {
    BROWN_NOISE("brown_noise", "Deep Brown", "Warm low-frequency stereo cabin rumble that masks daytime traffic and monitor ringing."),
    PINK_NOISE("pink_noise", "Velvet Pink", "7-stage studio pink blanket with gentle air roll-off for fatigue-free daytime sleep."),
    WHITE_NOISE("white_noise", "Air Fan", "Smooth HEPA bedside fan airflow — never harsh digital static."),
    SOFT_RAIN("soft_rain", "Soft Rain", "3-layer stereo window rain with warm shelter resonance and organic water droplets.")
}

data class WindDownTrack(
    val id: String,
    val title: String,
    val category: String, // "After 12h Night" | "Pre-Shift Nap" | "Off-Day Reset"
    val durationMin: Int,
    val soundType: AmbientSoundType,
    val oneLineWhy: String,
    val guidanceSteps: List<String>,
    val isFreeDailyPick: Boolean = false
)

enum class ShiftTemplateType(val label: String, val subtitle: String) {
    RN_12H_NIGHTS("12h Nights (3-on / 3-off)", "19:00–07:00 x3 nights, then 3 days off"),
    RN_12H_DAYS("12h Days (3-on / 3-off)", "07:00–19:00 x3 days, then 3 days off"),
    ROTATING_DAY_NIGHT("Rotating Day / Night", "2x 12h Days -> 2 off -> 3x 12h Nights"),
    FIRE_EMS_24_48("24 / 48 Schedule", "24h on duty, 48h recovery"),
    THREE_BY_EIGHT("3x8h Overnight", "23:00–07:00 consecutive nights"),
    FOUR_ON_THREE_OFF("4-on / 3-off Nights", "4 consecutive 12h nights + 3 off"),
    PANAMA_2_2_3("Panama 2-2-3", "2 nights on, 2 off, 3 on, 2 off")
}

enum class NextMilestoneType {
    PRE_SHIFT_NAP,
    CAFFEINE_CUTOFF,
    MAIN_SLEEP,
    WAKE
}

data class NextChronologicalMilestone(
    val type: NextMilestoneType,
    val label: String,
    val targetEpochMs: Long,
    val windowText: String
)

data class FlipUnlockStatus(
    val unlocked: Boolean,
    val lastNightShift: Shift?,
    val nightsInChain: Int,
    val lastNightWeekday: String,
    val lockMessage: String
)

data class DailySleepTrendEntry(
    val dayStartEpochMs: Long,
    val shortDayLabel: String,
    val fullDayLabel: String,
    val log: SleepLog?
)
