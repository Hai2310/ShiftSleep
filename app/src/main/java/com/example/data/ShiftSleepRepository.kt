package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.BuddyGroup
import com.example.domain.NapSession
import com.example.domain.ParsedShiftDraft
import com.example.domain.Shift
import com.example.domain.SleepLog
import com.example.domain.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

class ShiftSleepRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    // Convenience constructor using mandatory provisioned database ID
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing ShiftSleep cloud data.")
    }

    // --- REALTIME OBSERVATION FLOWS ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeShifts(userId: String): Flow<List<Shift>> = flow {
        val path = "users/$userId/shifts"
        emitAll(
            db.collection("users").document(userId).collection("shifts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Shift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.startEpochMs }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeSleepLogs(userId: String): Flow<List<SleepLog>> = flow {
        val path = "users/$userId/sleep_logs"
        emitAll(
            db.collection("users").document(userId).collection("sleep_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SleepLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.endEpochMs }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeNapSessions(userId: String): Flow<List<NapSession>> = flow {
        val path = "users/$userId/nap_sessions"
        emitAll(
            db.collection("users").document(userId).collection("nap_sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(NapSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.endedEpochMs }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMyBuddyGroups(userId: String): Flow<List<BuddyGroup>> = flow {
        val path = "buddy_groups"
        emitAll(
            db.collection("buddy_groups")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BuddyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.streakDays }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exToLog = firestoreError ?: (error as? Exception)
        if (exToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exToLog, op, path)
        }
    }

    // --- USER PROFILE MUTATIONS ---

    suspend fun ensureOrCreateProfile(
        role: String,
        shiftPattern: String,
        timezoneId: String = TimeZone.getDefault().id,
        onboardingCompleted: Boolean = true
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val referralCode = generateInviteCode(6)
                val variant = if (uid.hashCode() % 2 == 0) "A" else "B"
                val displayName = auth.currentUser?.displayName?.take(80)
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "role" to role.take(60).ifBlank { "Registered Nurse (12h)" },
                    "shiftPattern" to shiftPattern.take(60).ifBlank { "12h Nights" },
                    "timezone" to timezoneId.take(64).ifBlank { TimeZone.getDefault().id },
                    "targetSleepMin" to 480L,
                    "commuteMin" to 30L,
                    "prepMin" to 60L,
                    "windDownMin" to 25L,
                    "caffeineBufferMin" to 480L,
                    "planTier" to "free",
                    "referralCode" to referralCode,
                    "proBonusDays" to 0L,
                    "onboardingCompleted" to onboardingCompleted,
                    "notifyMainSleep" to true,
                    "notifyPreShiftNap" to true,
                    "notifyWakeAlarm" to true,
                    "notifyCaffeineCutoff" to true,
                    "healthConnectEnabled" to false,
                    "sunglassesReminder" to true,
                    "paywallVariant" to variant,
                    "paywallTriggerCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "timezone" to timezoneId.take(64).ifBlank { TimeZone.getDefault().id },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (onboardingCompleted) {
                    updates["role"] = role.take(60)
                    updates["shiftPattern"] = shiftPattern.take(60)
                    updates["onboardingCompleted"] = true
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfileFields(updates: Map<String, Any>): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val safeUpdates = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid).update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- SHIFTS MUTATIONS ---

    suspend fun replaceRosterShifts(
        drafts: List<ParsedShiftDraft>,
        source: String,
        timezoneId: String
    ): Result<Unit> {
        var path = "users/unknown/shifts"
        return try {
            val uid = requireUserId()
            val shiftsCol = db.collection("users").document(uid).collection("shifts")
            path = shiftsCol.path
            val existing = shiftsCol.get().await()
            val batch = db.batch()
            for (doc in existing.documents) {
                batch.delete(doc.reference)
            }
            val safeSource = if (source in listOf("ocr", "paste", "template", "manual")) source else "manual"
            for (draft in drafts) {
                if (draft.endEpochMs <= draft.startEpochMs) continue
                val docRef = shiftsCol.document()
                val safeType = if (draft.shiftType in listOf("night", "day", "h24", "off")) draft.shiftType else "night"
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "startEpochMs" to draft.startEpochMs,
                    "endEpochMs" to draft.endEpochMs,
                    "shiftType" to safeType,
                    "source" to safeSource,
                    "timezone" to timezoneId.take(64).ifBlank { TimeZone.getDefault().id },
                    "unitLabel" to draft.unitLabel.take(60).takeIf { it.isNotBlank() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleShiftsIfEmpty(
        drafts: List<ParsedShiftDraft>,
        timezoneId: String
    ): Result<Unit> {
        var path = "users/unknown/shifts"
        return try {
            val uid = requireUserId()
            val shiftsCol = db.collection("users").document(uid).collection("shifts")
            path = shiftsCol.path
            val existing = shiftsCol.limit(1).get().await()
            if (existing.isEmpty) {
                val batch = db.batch()
                for (draft in drafts) {
                    if (draft.endEpochMs <= draft.startEpochMs) continue
                    val docRef = shiftsCol.document()
                    val safeType = if (draft.shiftType in listOf("night", "day", "h24", "off")) draft.shiftType else "night"
                    val payload = mapOf<String, Any?>(
                        "userId" to uid,
                        "startEpochMs" to draft.startEpochMs,
                        "endEpochMs" to draft.endEpochMs,
                        "shiftType" to safeType,
                        "source" to "template",
                        "timezone" to timezoneId.take(64).ifBlank { TimeZone.getDefault().id },
                        "unitLabel" to draft.unitLabel.take(60).takeIf { it.isNotBlank() },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(docRef, payload)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSingleShift(
        shiftId: String?,
        startEpochMs: Long,
        endEpochMs: Long,
        shiftType: String,
        timezoneId: String,
        unitLabel: String
    ): Result<Unit> {
        var path = "users/unknown/shifts"
        return try {
            val uid = requireUserId()
            require(endEpochMs > startEpochMs) { "Shift end must be after start" }
            val safeType = if (shiftType in listOf("night", "day", "h24", "off")) shiftType else "night"
            val col = db.collection("users").document(uid).collection("shifts")
            if (shiftId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "startEpochMs" to startEpochMs,
                    "endEpochMs" to endEpochMs,
                    "shiftType" to safeType,
                    "source" to "manual",
                    "timezone" to timezoneId.take(64),
                    "unitLabel" to unitLabel.take(60).takeIf { it.isNotBlank() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val docRef = col.document(shiftId)
                path = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "startEpochMs" to startEpochMs,
                    "endEpochMs" to endEpochMs,
                    "shiftType" to safeType,
                    "source" to "manual",
                    "timezone" to timezoneId.take(64),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (unitLabel.isNotBlank()) updates["unitLabel"] = unitLabel.take(60)
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteShift(shiftId: String): Result<Unit> {
        var path = "users/unknown/shifts/$shiftId"
        return try {
            val uid = requireUserId()
            require(shiftId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("shifts").document(shiftId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- SLEEP LOGS & NAP SESSIONS ---

    suspend fun logSleep(
        startEpochMs: Long,
        endEpochMs: Long,
        durationMin: Long,
        source: String,
        alertnessRating: Int,
        drowsyDrivingFlag: Boolean
    ): Result<Unit> {
        var path = "users/unknown/sleep_logs"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("sleep_logs")
            val docRef = col.document()
            path = docRef.path
            val safeDur = durationMin.coerceIn(10L, 1440L)
            val safeEnd = if (endEpochMs > startEpochMs) endEpochMs else startEpochMs + safeDur * 60_000L
            val safeSource = if (source in listOf("manual", "day_sleep", "health_connect")) source else "manual"
            val payload = mapOf(
                "userId" to uid,
                "startEpochMs" to startEpochMs,
                "endEpochMs" to safeEnd,
                "durationMin" to safeDur,
                "source" to safeSource,
                "alertnessRating" to alertnessRating.coerceIn(1, 5).toLong(),
                "drowsyDrivingFlag" to drowsyDrivingFlag,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleLogsIfEmpty(sampleLogs: List<SleepLog>): Result<Unit> {
        var path = "users/unknown/sleep_logs"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("sleep_logs")
            path = col.path
            val existing = col.limit(1).get().await()
            if (existing.isEmpty) {
                val batch = db.batch()
                for (log in sampleLogs) {
                    val docRef = col.document()
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "startEpochMs" to log.startEpochMs,
                            "endEpochMs" to log.endEpochMs,
                            "durationMin" to log.durationMin.coerceIn(10L, 1440L),
                            "source" to log.source,
                            "alertnessRating" to log.alertnessRating.coerceIn(1L, 5L),
                            "drowsyDrivingFlag" to log.drowsyDrivingFlag,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun logNapSession(
        plannedMin: Int,
        actualMin: Int,
        startedEpochMs: Long,
        endedEpochMs: Long,
        alertnessAfter: Int,
        soundType: String
    ): Result<Unit> {
        var path = "users/unknown/nap_sessions"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("nap_sessions").document()
            path = docRef.path
            val safeEnd = maxOf(endedEpochMs, startedEpochMs)
            val payload = mapOf(
                "userId" to uid,
                "plannedMin" to plannedMin.coerceIn(10, 180).toLong(),
                "actualMin" to actualMin.coerceIn(0, 240).toLong(),
                "startedEpochMs" to startedEpochMs,
                "endedEpochMs" to safeEnd,
                "alertnessAfter" to alertnessAfter.coerceIn(1, 5).toLong(),
                "soundType" to soundType.take(32).ifBlank { "brown_noise" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- SHIFT BUDDIES GROUPS ---

    suspend fun createBuddyGroup(groupName: String): Result<String> {
        var path = "buddy_groups"
        return try {
            val uid = requireUserId()
            val cleanName = groupName.trim().take(60)
            require(cleanName.length >= 2) { "Crew name must be at least 2 characters." }
            val code = generateInviteCode(6)
            val docRef = db.collection("buddy_groups").document(code)
            path = docRef.path
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val payload = mapOf(
                "name" to cleanName,
                "inviteCode" to code,
                "createdBy" to uid,
                "streakDays" to 1L,
                "memberUids" to listOf(uid),
                "memberCount" to 1L,
                "lastSyncDate" to todayStr,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinBuddyGroupByCode(rawCode: String): Result<BuddyGroup> {
        val code = rawCode.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }
        val path = "buddy_groups/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 6..12) { "Enter a valid 6-character crew invite code." }
            val docRef = db.collection("buddy_groups").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("No Shift Buddies crew found with code $code."))
            }
            val group = snap.toObject(BuddyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read crew details."))
            if (uid !in group.memberUids) {
                require(group.memberUids.size < 30) { "This crew is at the 30-member limit." }
                val updatedMembers = group.memberUids + uid
                docRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "memberCount" to updatedMembers.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(group.copy(memberUids = updatedMembers, memberCount = updatedMembers.size.toLong()))
            }
            Result.success(group)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkInBuddyStreak(group: BuddyGroup): Result<Unit> {
        val path = "buddy_groups/${group.inviteCode}"
        return try {
            requireUserId()
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val nextStreak = if (group.lastSyncDate == todayStr) group.streakDays else (group.streakDays + 1L).coerceAtMost(3650L)
            db.collection("buddy_groups").document(group.inviteCode).update(
                mapOf(
                    "streakDays" to nextStreak,
                    "lastSyncDate" to todayStr,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimReferralBonus(currentBonusDays: Long): Result<Long> {
        val nextBonus = (currentBonusDays + 14L).coerceAtMost(180L) // Cap at 6 months (180 days)
        return updateProfileFields(
            mapOf("proBonusDays" to nextBonus)
        ).map { nextBonus }
    }

    // --- PRIVACY: EXPORT JSON & DELETE ACCOUNT + ALL DATA ---

    suspend fun exportUserDataJson(
        profile: UserProfile?,
        shifts: List<Shift>,
        logs: List<SleepLog>,
        naps: List<NapSession>
    ): String {
        val root = JSONObject()
        root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
        root.put("app", "ShiftSleep")
        root.put("profile", JSONObject().apply {
            put("role", profile?.role ?: "")
            put("shiftPattern", profile?.shiftPattern ?: "")
            put("timezone", profile?.timezone ?: "")
            put("targetSleepMin", profile?.targetSleepMin ?: 480)
            put("commuteMin", profile?.commuteMin ?: 25)
            put("prepMin", profile?.prepMin ?: 45)
            put("windDownMin", profile?.windDownMin ?: 30)
            put("caffeineBufferMin", profile?.caffeineBufferMin ?: 480)
            put("planTier", profile?.planTier ?: "free")
        })
        root.put("shifts", JSONArray().apply {
            shifts.forEach { s ->
                put(JSONObject().apply {
                    put("startEpochMs", s.startEpochMs)
                    put("endEpochMs", s.endEpochMs)
                    put("shiftType", s.shiftType)
                    put("source", s.source)
                    put("timezone", s.timezone)
                })
            }
        })
        root.put("sleepLogs", JSONArray().apply {
            logs.forEach { l ->
                put(JSONObject().apply {
                    put("startEpochMs", l.startEpochMs)
                    put("endEpochMs", l.endEpochMs)
                    put("durationMin", l.durationMin)
                    put("alertnessRating", l.alertnessRating)
                    put("drowsyDrivingFlag", l.drowsyDrivingFlag)
                })
            }
        })
        root.put("napSessions", JSONArray().apply {
            naps.forEach { n ->
                put(JSONObject().apply {
                    put("plannedMin", n.plannedMin)
                    put("actualMin", n.actualMin)
                    put("alertnessAfter", n.alertnessAfter)
                    put("soundType", n.soundType)
                })
            }
        })
        return root.toString(2)
    }

    suspend fun deleteAccountAndAllData(): Result<Unit> {
        var path = "users/unknown"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
            val uid = user.uid
            val userDoc = db.collection("users").document(uid)
            path = userDoc.path

            val subCollections = listOf("shifts", "sleep_logs", "nap_sessions")
            for (sub in subCollections) {
                val snap = userDoc.collection(sub).get().await()
                val batch = db.batch()
                for (doc in snap.documents) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            userDoc.delete().await()
            try {
                user.delete().await()
            } catch (_: Exception) {
                // If recent re-auth is required by Firebase Auth, sign out cleanly after wiping Firestore
                auth.signOut()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun generateInviteCode(length: Int = 6): String =
            (1..length).map { CODE_CHARS[Random.nextInt(CODE_CHARS.length)] }.joinToString("")
    }
}
