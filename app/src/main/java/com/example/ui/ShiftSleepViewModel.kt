package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRosterScanner
import com.example.data.AmbientSoundEngine
import com.example.data.ShiftSleepRepository
import com.example.domain.AmbientSoundType
import com.example.domain.AnalyticsTracker
import com.example.domain.BuddyGroup
import com.example.domain.ComputedSleepPlan
import com.example.domain.NapSession
import com.example.domain.ParseRosterResult
import com.example.domain.ParsedShiftDraft
import com.example.domain.RecoveryMetrics
import com.example.domain.RosterParser
import com.example.domain.Shift
import com.example.domain.ShiftTemplateType
import com.example.domain.SleepAlgorithm
import com.example.domain.SleepLog
import com.example.domain.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.TimeZone

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class PendingOnboardingImport(
    val role: String = "Registered Nurse (12h)",
    val shiftPattern: String = "12h Nights (3-on / 3-off)",
    val drafts: List<ParsedShiftDraft> = emptyList(),
    val source: String = "template"
)

data class ActiveNapTimerState(
    val running: Boolean = false,
    val plannedMin: Int = 90,
    val remainingSec: Long = 90 * 60L,
    val startedEpochMs: Long = 0L,
    val soundType: AmbientSoundType = AmbientSoundType.BROWN_NOISE,
    val awaitingAlertnessRating: Boolean = false,
    val wakeAlarmEpochMs: Long = 0L,
    val prepAlarmEpochMs: Long = 0L
)

data class DaySleepState(
    val active: Boolean = false,
    val startedEpochMs: Long = 0L,
    val hardStopEpochMs: Long = 0L,
    val checklistDone: Map<String, Boolean> = mapOf(
        "blackout" to false,
        "eyemask" to false,
        "sound" to false,
        "cool_room" to false,
        "phone_away" to false,
        "door_sign" to false
    )
)

data class RosterScanUiState(
    val scanning: Boolean = false,
    val pendingResult: ParseRosterResult? = null,
    val errorMessage: String? = null
)

data class ShiftSleepUiState(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val profile: UserProfile = UserProfile(),
    val shifts: List<Shift> = emptyList(),
    val sleepLogs: List<SleepLog> = emptyList(),
    val napSessions: List<NapSession> = emptyList(),
    val buddyGroups: List<BuddyGroup> = emptyList(),
    val plan: ComputedSleepPlan? = null,
    val recovery: RecoveryMetrics = RecoveryMetrics(0.0, 85, 0.0, 24.0, 0, 3.5),
    val nowEpochMs: Long = System.currentTimeMillis(),
    val bannerMessage: String? = null,
    val completedCoreAction: Boolean = false,
    val showPaywall: Boolean = false,
    val paywallTriggerSource: String = "core_action",
    val showDrowsyGuardrail: Boolean = false
)

class ShiftSleepViewModel(
    private val repository: ShiftSleepRepository,
    private val aiScanner: AiRosterScanner,
    private val currentUserId: String,
    private val pendingImport: PendingOnboardingImport?
) : ViewModel() {

    val soundEngine = AmbientSoundEngine()

    private val _nowEpochMs = MutableStateFlow(System.currentTimeMillis())
    private val _bannerMessage = MutableStateFlow<String?>(null)
    private val _completedCoreAction = MutableStateFlow(false)
    private val _showPaywall = MutableStateFlow(false)
    private val _paywallTriggerSource = MutableStateFlow("core_action")
    private val _showDrowsyGuardrail = MutableStateFlow(false)

    private val _napState = MutableStateFlow(ActiveNapTimerState())
    val napState: StateFlow<ActiveNapTimerState> = _napState.asStateFlow()

    private val _daySleepState = MutableStateFlow(DaySleepState())
    val daySleepState: StateFlow<DaySleepState> = _daySleepState.asStateFlow()

    private val _rosterScanState = MutableStateFlow(RosterScanUiState())
    val rosterScanState: StateFlow<RosterScanUiState> = _rosterScanState.asStateFlow()

    private val profileFlow = repository.observeProfile(currentUserId)
        .map<UserProfile?, DataUiState<UserProfile?>> { DataUiState.Success(it) }
        .catch { emit(unwrapFirestoreError(it, "profile")) }

    private val shiftsFlow = repository.observeShifts(currentUserId)
        .map<List<Shift>, DataUiState<List<Shift>>> { DataUiState.Success(it) }
        .catch { emit(unwrapFirestoreError(it, "shifts")) }

    private val logsFlow = repository.observeSleepLogs(currentUserId)
        .map<List<SleepLog>, DataUiState<List<SleepLog>>> { DataUiState.Success(it) }
        .catch { emit(unwrapFirestoreError(it, "sleep_logs")) }

    private val napsFlow = repository.observeNapSessions(currentUserId)
        .map<List<NapSession>, DataUiState<List<NapSession>>> { DataUiState.Success(it) }
        .catch { emit(unwrapFirestoreError(it, "nap_sessions")) }

    private val buddiesFlow = repository.observeMyBuddyGroups(currentUserId)
        .map<List<BuddyGroup>, DataUiState<List<BuddyGroup>>> { DataUiState.Success(it) }
        .catch { emit(unwrapFirestoreError(it, "buddy_groups")) }

    private val coreDataFlow = combine(
        profileFlow,
        shiftsFlow,
        logsFlow,
        napsFlow,
        buddiesFlow
    ) { prof, sh, lg, np, bg ->
        CoreBundle(prof, sh, lg, np, bg)
    }

    private val uiFlagsFlow = combine(
        _nowEpochMs,
        _bannerMessage,
        _completedCoreAction,
        _showPaywall,
        _showDrowsyGuardrail
    ) { now, banner, coreDone, paywall, drowsy ->
        UiFlags(now, banner, coreDone, paywall, drowsy)
    }

    val uiState: StateFlow<ShiftSleepUiState> = combine(coreDataFlow, uiFlagsFlow) { core, flags ->
        val firstError = listOf(core.profile, core.shifts, core.logs, core.naps, core.buddies)
            .filterIsInstance<DataUiState.Error>()
            .firstOrNull()?.message

        val anyLoading = core.profile is DataUiState.Loading || core.shifts is DataUiState.Loading

        val profile = (core.profile as? DataUiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            timezone = TimeZone.getDefault().id
        )
        val shifts = (core.shifts as? DataUiState.Success)?.data.orEmpty()
        val logs = (core.logs as? DataUiState.Success)?.data.orEmpty()
        val naps = (core.naps as? DataUiState.Success)?.data.orEmpty()
        val buddies = (core.buddies as? DataUiState.Success)?.data.orEmpty()

        val systemTz = TimeZone.getDefault()
        val plan = SleepAlgorithm.computePlan(
            shifts = shifts,
            profile = profile,
            sleepLogs = logs,
            napHistory = naps,
            nowEpochMs = flags.now,
            tz = systemTz
        )
        val recovery = SleepAlgorithm.computeRecoveryMetrics(
            sleepLogs = logs,
            shifts = shifts,
            profile = profile,
            nowEpochMs = flags.now
        )

        ShiftSleepUiState(
            loading = anyLoading,
            errorMessage = firstError,
            profile = profile,
            shifts = shifts,
            sleepLogs = logs,
            napSessions = naps,
            buddyGroups = buddies,
            plan = plan,
            recovery = recovery,
            nowEpochMs = flags.now,
            bannerMessage = flags.banner,
            completedCoreAction = flags.coreDone,
            showPaywall = flags.paywall,
            paywallTriggerSource = _paywallTriggerSource.value,
            showDrowsyGuardrail = flags.drowsy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ShiftSleepUiState(loading = true)
    )

    init {
        bootstrapUserSession()
        startClockTicker()
    }

    private fun bootstrapUserSession() {
        viewModelScope.launch {
            val tz = TimeZone.getDefault().id
            val import = pendingImport
            repository.ensureOrCreateProfile(
                role = import?.role ?: "Registered Nurse (12h)",
                shiftPattern = import?.shiftPattern ?: "12h Nights (3-on / 3-off)",
                timezoneId = tz,
                onboardingCompleted = true
            )
            if (import != null && import.drafts.isNotEmpty()) {
                repository.replaceRosterShifts(import.drafts, import.source, tz)
                AnalyticsTracker.track("roster_import_completed", mapOf("source" to import.source, "count" to "${import.drafts.size}"))
            } else {
                // If brand new user signed in directly, seed the canonical 3x12h RN night schedule only if Firestore has no shifts yet
                val sample = RosterParser.generateSampleThreeNightNurseSchedule(tz)
                repository.seedSampleShiftsIfEmpty(sample, tz)
            }
            val sampleLogs = RosterParser.generateSampleSleepLogs(currentUserId)
            repository.seedSampleLogsIfEmpty(sampleLogs)
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                _nowEpochMs.value = now
                val nap = _napState.value
                if (nap.running) {
                    val nextRem = (nap.remainingSec - 1L).coerceAtLeast(0L)
                    if (nextRem == 0L) {
                        soundEngine.stop()
                        _napState.value = nap.copy(
                            running = false,
                            remainingSec = 0L,
                            awaitingAlertnessRating = true
                        )
                    } else {
                        _napState.value = nap.copy(remainingSec = nextRem)
                    }
                }
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable, streamName: String): DataUiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("ShiftSleepVM", "Error observing $streamName", root)
        return DataUiState.Error(root.message ?: "Unable to sync $streamName.")
    }

    // --- ROSTER ACTIONS ---

    fun applyTemplate(template: ShiftTemplateType, onRotated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val tz = TimeZone.getDefault().id
            val drafts = RosterParser.generateFromTemplate(template, tz)
            repository.replaceRosterShifts(drafts, "template", tz).onSuccess {
                repository.updateProfileFields(mapOf("shiftPattern" to template.label, "timezone" to tz))
                showBanner("Your roster rotated. Sleep plan recalculated.")
                AnalyticsTracker.track("roster_template_applied", mapOf("template" to template.name))
                onRotated("Recalculated for ${template.label}")
            }.onFailure {
                showBanner(it.localizedMessage ?: "Failed to update roster.")
            }
        }
    }

    fun parsePastedRoster(rawText: String) {
        val tz = TimeZone.getDefault().id
        val result = RosterParser.parseMessyTextRoster(rawText, tz)
        _rosterScanState.value = RosterScanUiState(scanning = false, pendingResult = result, errorMessage = null)
        AnalyticsTracker.track("roster_paste_parsed", mapOf("drafts" to "${result.drafts.size}"))
    }

    fun scanRosterPhoto(bitmap: Bitmap) {
        viewModelScope.launch {
            _rosterScanState.value = RosterScanUiState(scanning = true)
            val tz = TimeZone.getDefault().id
            val startMs = System.currentTimeMillis()
            aiScanner.scanRosterBitmap(bitmap, tz).onSuccess { parsed ->
                val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0)
                _rosterScanState.value = RosterScanUiState(scanning = false, pendingResult = parsed)
                AnalyticsTracker.track("roster_ai_scan_success", mapOf("drafts" to "${parsed.drafts.size}", "sec" to String.format("%.1f", elapsedSec)))
            }.onFailure { err ->
                _rosterScanState.value = RosterScanUiState(
                    scanning = false,
                    errorMessage = err.localizedMessage ?: "AI Roster Scan failed. You can paste text or choose a template."
                )
            }
        }
    }

    fun confirmScannedRoster(onRotated: (String) -> Unit = {}) {
        val pending = _rosterScanState.value.pendingResult ?: return
        viewModelScope.launch {
            val tz = TimeZone.getDefault().id
            repository.replaceRosterShifts(pending.drafts, pending.source, tz).onSuccess {
                _rosterScanState.value = RosterScanUiState()
                showBanner("Your roster rotated. Sleep plan recalculated.")
                AnalyticsTracker.track("roster_confirmed", mapOf("source" to pending.source, "count" to "${pending.drafts.size}"))
                onRotated("${pending.drafts.size} shifts imported")
            }.onFailure {
                showBanner(it.localizedMessage ?: "Failed to save shifts.")
            }
        }
    }

    fun dismissScannedRoster() {
        _rosterScanState.value = RosterScanUiState()
    }

    fun saveSingleShift(
        shiftId: String?,
        startEpochMs: Long,
        endEpochMs: Long,
        shiftType: String,
        unitLabel: String
    ) {
        viewModelScope.launch {
            val tz = TimeZone.getDefault().id
            repository.upsertSingleShift(shiftId, startEpochMs, endEpochMs, shiftType, tz, unitLabel)
                .onSuccess {
                    showBanner("Shift updated. Sleep plan recalculated.")
                    AnalyticsTracker.track("shift_edited", mapOf("type" to shiftType))
                }
                .onFailure { showBanner(it.localizedMessage ?: "Could not save shift.") }
        }
    }

    fun deleteSingleShift(shiftId: String) {
        viewModelScope.launch {
            repository.deleteShift(shiftId).onSuccess {
                showBanner("Shift removed. Sleep plan recalculated.")
            }.onFailure {
                showBanner(it.localizedMessage ?: "Could not remove shift.")
            }
        }
    }

    // --- PRE-SHIFT NAP ACTIONS ---

    fun selectNapDuration(minutes: Int) {
        if (!_napState.value.running) {
            _napState.value = _napState.value.copy(
                plannedMin = minutes.coerceIn(10, 120),
                remainingSec = minutes.coerceIn(10, 120) * 60L
            )
        }
    }

    fun selectNapSound(sound: AmbientSoundType) {
        _napState.value = _napState.value.copy(soundType = sound)
        if (_napState.value.running || soundEngine.isPlaying.value) {
            soundEngine.switchSoundLive(sound)
        }
    }

    fun startPreShiftNap(playSound: Boolean) {
        val current = _napState.value
        val now = System.currentTimeMillis()
        // Wake alarm is strictly nap start + selected duration
        val wakeEpoch = SleepAlgorithm.computeNapWakeAlarmEpochMs(now, current.plannedMin)
        val prepEpoch = uiState.value.plan?.preShiftNap?.prepAlarmEpochMs
            ?.takeIf { it > wakeEpoch }
            ?: (wakeEpoch + 30 * 60_000L)
        _napState.value = current.copy(
            running = true,
            startedEpochMs = now,
            remainingSec = current.plannedMin * 60L,
            awaitingAlertnessRating = false,
            wakeAlarmEpochMs = wakeEpoch,
            prepAlarmEpochMs = prepEpoch
        )
        if (playSound) {
            // Hard stop strictly at wake alarm
            soundEngine.start(current.soundType, hardStopMinutes = current.plannedMin)
        }
        markCoreActionCompleted("pre_shift_nap")
        AnalyticsTracker.track("pre_shift_nap_started", mapOf("planned_min" to "${current.plannedMin}"))
    }

    fun finishNapEarly() {
        soundEngine.stop()
        _napState.value = _napState.value.copy(
            running = false,
            awaitingAlertnessRating = true
        )
    }

    fun submitNapAlertness(rating: Int, afterNightShift: Boolean = false) {
        val nap = _napState.value
        val now = System.currentTimeMillis()
        val elapsedMin = if (nap.startedEpochMs > 0L) {
            ((now - nap.startedEpochMs) / 60_000L).toInt().coerceIn(1, 240)
        } else nap.plannedMin

        viewModelScope.launch {
            repository.logNapSession(
                plannedMin = nap.plannedMin,
                actualMin = elapsedMin,
                startedEpochMs = if (nap.startedEpochMs > 0L) nap.startedEpochMs else now - elapsedMin * 60_000L,
                endedEpochMs = now,
                alertnessAfter = rating,
                soundType = nap.soundType.id
            )
            _napState.value = nap.copy(
                running = false,
                awaitingAlertnessRating = false,
                remainingSec = nap.plannedMin * 60L
            )
            AnalyticsTracker.track("nap_alertness_logged", mapOf("rating" to "$rating", "planned_min" to "${nap.plannedMin}"))
            // MANDATORY DROWSY DRIVING GUARDRAIL (alertness == 1/5)
            if (rating == 1 && (afterNightShift || uiState.value.plan?.activeOrNextShift?.shiftType == "night")) {
                triggerDrowsyGuardrail()
            } else {
                showBanner("Alertness saved ($rating/5). Future nap suggestions will adapt.")
                maybeShowPaywallAfterValue("nap_completed")
            }
        }
    }

    // --- DAY SLEEP MODE ACTIONS ---

    fun toggleChecklistItem(key: String) {
        val current = _daySleepState.value.checklistDone.toMutableMap()
        current[key] = !(current[key] ?: false)
        _daySleepState.value = _daySleepState.value.copy(checklistDone = current)
    }

    fun startDaySleepMode(soundType: AmbientSoundType, withSound: Boolean) {
        val plan = uiState.value.plan
        val now = System.currentTimeMillis()
        val sleepDurMin = (plan?.mainSleep?.durationMin ?: 420).coerceIn(30, 540)
        val hardStopEpoch = now + sleepDurMin * 60_000L
        _daySleepState.value = _daySleepState.value.copy(
            active = true,
            startedEpochMs = now,
            hardStopEpochMs = hardStopEpoch
        )
        if (withSound) {
            // Hard stop strictly 5 minutes before wake alarm so user never oversleeps
            val audioStopMin = (sleepDurMin - 5).coerceAtLeast(10)
            soundEngine.start(soundType, hardStopMinutes = audioStopMin)
        }
        markCoreActionCompleted("day_sleep_mode")
        AnalyticsTracker.track("day_sleep_started", mapOf("duration_min" to "$sleepDurMin"))
    }

    fun endDaySleepMode(alertnessRating: Int, drowsyDriving: Boolean) {
        soundEngine.stop()
        val state = _daySleepState.value
        val now = System.currentTimeMillis()
        val start = if (state.startedEpochMs > 0L) state.startedEpochMs else now - 360 * 60_000L
        val elapsedMin = ((now - start) / 60_000L).coerceIn(15L, 720L)
        _daySleepState.value = state.copy(active = false)
        viewModelScope.launch {
            repository.logSleep(
                startEpochMs = start,
                endEpochMs = now,
                durationMin = elapsedMin,
                source = "day_sleep",
                alertnessRating = alertnessRating,
                drowsyDrivingFlag = drowsyDriving
            )
            if (drowsyDriving || alertnessRating == 1) {
                triggerDrowsyGuardrail()
            } else {
                showBanner("Day sleep logged. Recovery score updated.")
                maybeShowPaywallAfterValue("day_sleep_completed")
            }
        }
    }

    // --- RECOVERY & MANUAL SLEEP LOG ---

    fun logManualSleep(durationHours: Double, alertnessRating: Int, drowsyDriving: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val durMin = (durationHours * 60.0).toLong().coerceIn(30L, 840L)
            repository.logSleep(
                startEpochMs = now - durMin * 60_000L,
                endEpochMs = now,
                durationMin = durMin,
                source = "manual",
                alertnessRating = alertnessRating,
                drowsyDrivingFlag = drowsyDriving
            ).onSuccess {
                if (drowsyDriving || alertnessRating == 1) {
                    triggerDrowsyGuardrail()
                } else {
                    showBanner("Logged ${SleepAlgorithm.formatHours(durationHours)} sleep.")
                }
            }.onFailure {
                showBanner(it.localizedMessage ?: "Could not save sleep log.")
            }
        }
    }

    // --- SHIFT BUDDIES & REFERRAL ---

    fun createBuddyGroup(name: String) {
        viewModelScope.launch {
            repository.createBuddyGroup(name).onSuccess { code ->
                repository.updateProfileFields(mapOf("activeBuddyGroupId" to code))
                showBanner("Crew created. Invite code: $code")
                AnalyticsTracker.track("buddy_group_created", mapOf("code" to code))
            }.onFailure {
                showBanner(it.localizedMessage ?: "Failed to create crew.")
            }
        }
    }

    fun joinBuddyGroup(code: String) {
        viewModelScope.launch {
            repository.joinBuddyGroupByCode(code).onSuccess { group ->
                repository.updateProfileFields(mapOf("activeBuddyGroupId" to group.inviteCode))
                showBanner("Joined ${group.name} (${group.memberCount} members).")
                AnalyticsTracker.track("buddy_group_joined", mapOf("code" to group.inviteCode))
            }.onFailure {
                showBanner(it.localizedMessage ?: "Could not join crew.")
            }
        }
    }

    fun checkInBuddyStreak(group: BuddyGroup) {
        viewModelScope.launch {
            repository.checkInBuddyStreak(group).onSuccess {
                showBanner("Crew sleep streak synced for today.")
            }.onFailure {
                showBanner(it.localizedMessage ?: "Could not sync crew streak.")
            }
        }
    }

    fun claimColleagueReferralReward() {
        viewModelScope.launch {
            val state = uiState.value
            val currentBonus = state.profile.proBonusDays
            if (currentBonus >= 180L) {
                showBanner("Maximum 6-month (180 days) referral bonus reached.")
                return@launch
            }
            val verifiedCoworkers = state.buddyGroups
                .filter { it.createdBy == currentUserId }
                .sumOf { (it.memberCount - 1L).coerceAtLeast(0L) }
            val maxClaimableDays = (verifiedCoworkers * 14L).coerceAtMost(180L)
            if (maxClaimableDays < currentBonus + 14L) {
                showBanner("Invite a coworker first — +14d unlocks once they join & import a roster.")
                return@launch
            }
            repository.claimReferralBonus(currentBonus).onSuccess { total ->
                showBanner("+14 Pro days added! Total bonus: $total days (max 180d).")
                AnalyticsTracker.track("referral_reward_claimed", mapOf("total_bonus_days" to "$total"))
            }
        }
    }

    // --- SETTINGS, PAYWALL & DROWSY GUARDRAIL ---

    fun updateSetting(updates: Map<String, Any>) {
        viewModelScope.launch {
            repository.updateProfileFields(updates).onFailure {
                showBanner(it.localizedMessage ?: "Failed to update setting.")
            }
        }
    }

    fun markCoreActionCompleted(source: String) {
        _completedCoreAction.value = true
        AnalyticsTracker.track("core_action_completed", mapOf("source" to source))
    }

    fun onFlipPlanUsed() {
        markCoreActionCompleted("flip_plan")
        maybeShowPaywallAfterValue("flip_plan")
    }

    fun openPaywall(triggerSource: String) {
        // Strict Safety Invariant: NEVER open paywall while drowsy guardrail is active
        if (_showDrowsyGuardrail.value) return
        _paywallTriggerSource.value = triggerSource
        _showPaywall.value = true
        AnalyticsTracker.track(
            "paywall_viewed",
            mapOf(
                "variant" to uiState.value.profile.paywallVariant,
                "trigger_source" to triggerSource
            )
        )
    }

    private fun maybeShowPaywallAfterValue(source: String) {
        val profile = uiState.value.profile
        if (profile.planTier == "free" && _completedCoreAction.value && !_showDrowsyGuardrail.value && profile.paywallTriggerCount < 1L) {
            viewModelScope.launch {
                repository.updateProfileFields(mapOf("paywallTriggerCount" to profile.paywallTriggerCount + 1L))
            }
            openPaywall(source)
        }
    }

    fun dismissPaywall() {
        _showPaywall.value = false
        AnalyticsTracker.track(
            "paywall_dismissed",
            mapOf(
                "variant" to uiState.value.profile.paywallVariant,
                "trigger_source" to _paywallTriggerSource.value
            )
        )
    }

    fun startProTrial(planChoice: String) {
        viewModelScope.launch {
            val sevenDaysMs = System.currentTimeMillis() + 7L * 86_400_000L
            repository.updateProfileFields(
                mapOf(
                    "planTier" to if (planChoice == "annual") "pro_trial" else "pro",
                    "trialEndEpochMs" to sevenDaysMs
                )
            ).onSuccess {
                _showPaywall.value = false
                showBanner(
                    if (planChoice == "annual") "7-day Pro trial active. Reminder set for Day 5."
                    else "ShiftSleep Pro Monthly active."
                )
                AnalyticsTracker.track(
                    "trial_started",
                    mapOf(
                        "plan" to planChoice,
                        "variant" to uiState.value.profile.paywallVariant,
                        "trigger_source" to _paywallTriggerSource.value
                    )
                )
            }
        }
    }

    fun restorePurchases() {
        val tier = uiState.value.profile.planTier
        showBanner(
            if (tier != "free") "Active subscription restored ($tier)."
            else "No active Pro purchase found on this Google account."
        )
    }

    fun triggerDrowsyGuardrail() {
        _showPaywall.value = false
        _showDrowsyGuardrail.value = true
        AnalyticsTracker.track("drowsy_driving_guardrail_shown")
    }

    fun dismissDrowsyGuardrail() {
        _showDrowsyGuardrail.value = false
    }

    suspend fun exportJson(): String {
        val s = uiState.value
        return repository.exportUserDataJson(s.profile, s.shifts, s.sleepLogs, s.napSessions)
    }

    fun deleteAccount(onComplete: () -> Unit) {
        viewModelScope.launch {
            soundEngine.stop()
            repository.deleteAccountAndAllData().onSuccess {
                onComplete()
            }.onFailure {
                showBanner(it.localizedMessage ?: "Could not delete account.")
            }
        }
    }

    fun showBanner(msg: String) {
        _bannerMessage.value = msg
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.stop()
    }

    private data class CoreBundle(
        val profile: DataUiState<UserProfile?>,
        val shifts: DataUiState<List<Shift>>,
        val logs: DataUiState<List<SleepLog>>,
        val naps: DataUiState<List<NapSession>>,
        val buddies: DataUiState<List<BuddyGroup>>
    )

    private data class UiFlags(
        val now: Long,
        val banner: String?,
        val coreDone: Boolean,
        val paywall: Boolean,
        val drowsy: Boolean
    )
}
