package com.squeeze.app.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import com.squeeze.app.data.BodyCompositionRepository
import com.squeeze.app.data.db.ActivityDao
import com.squeeze.app.data.db.ActivitySessionEntity
import com.squeeze.app.data.db.HealthLinkDao
import com.squeeze.app.data.db.HealthLinkEntity
import com.squeeze.app.data.db.MealLogDao
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.app.data.db.WorkoutDao
import com.squeeze.core.model.Goal
import com.squeeze.core.model.MeasurementSource
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.model.UnitSystem
import com.squeeze.core.workout.ActivityCalories
import com.squeeze.core.workout.Intensity
import com.squeeze.core.workout.Sport
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Whether Health Connect can be used on this phone. */
enum class HealthAvailability { AVAILABLE, NEEDS_UPDATE, UNSUPPORTED }

/** What the Health apps screen shows. */
data class HealthStatus(
    val connected: Boolean = false,
    val syncing: Boolean = false,
    val lastSyncAt: Long = 0L,
    val imported: Int = 0,
    val exported: Int = 0,
    val stepsToday: Long? = null,
    val failed: Boolean = false,
)

/**
 * Two way sync with Health Connect, the hub Android phones, watches, smart scales and other
 * health apps share data through.
 *
 * In: weight and body fat from scales and other apps become measurements (a scale's body fat
 * keeps its own method, so it joins the trend without anchoring calibration), and workouts
 * from watches become activity sessions. Steps for today are shown on the Health apps screen.
 *
 * Out: each measurement's weight, body fat and lean mass, the height, every strength day
 * and logged session as an exercise session, and every ticked meal as nutrition.
 *
 * Nothing loops: records this app wrote are recognised by their origin and never imported,
 * and imported rows are never exported back. Every record either way is tracked in
 * [HealthLinkDao], so an edit or delete on either side reaches the matching record, a restart
 * resumes from the change token, and nothing is duplicated.
 */
@Singleton
class HealthSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val measurementDao: MeasurementDao,
    private val workoutDao: WorkoutDao,
    private val activityDao: ActivityDao,
    private val mealLogDao: MealLogDao,
    private val profileDao: ProfileDao,
    private val linkDao: HealthLinkDao,
    private val composition: BodyCompositionRepository,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _status = MutableStateFlow(
        HealthStatus(
            connected = prefs.getBoolean(KEY_ENABLED, false),
            lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
            imported = prefs.getInt(KEY_LAST_IN, 0),
            exported = prefs.getInt(KEY_LAST_OUT, 0),
            stepsToday = prefs.getLong(KEY_STEPS, -1L).takeIf { it >= 0 && prefs.getLong(KEY_STEPS_DAY, -1L) == LocalDate.now().toEpochDay() },
        ),
    )
    val status: StateFlow<HealthStatus> = _status.asStateFlow()

    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, false)

    fun availability(): HealthAvailability = when (HealthConnectClient.getSdkStatus(context, PROVIDER)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.NEEDS_UPDATE
        else -> HealthAvailability.UNSUPPORTED
    }

    private fun client(): HealthConnectClient? =
        if (availability() == HealthAvailability.AVAILABLE) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null

    suspend fun grantedPermissions(): Set<String> =
        runCatching { client()?.permissionController?.getGrantedPermissions() }.getOrNull().orEmpty()

    /** True when at least one data type can be read or written. */
    suspend fun hasAnyPermission(): Boolean = grantedPermissions().any { it in PERMISSIONS }

    /** Turns sync on once permissions are granted; the first run follows straight away. */
    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _status.update { it.copy(connected = on) }
        if (on) HealthSyncWorker.schedule(context) else HealthSyncWorker.cancel(context)
    }

    /** Disconnects: stops syncing, forgets the change tokens, and hands back every permission. */
    suspend fun disconnect() {
        setEnabled(false)
        prefs.edit().remove(KEY_TOKEN_BODY).remove(KEY_TOKEN_EXERCISE).apply()
        runCatching { client()?.permissionController?.revokeAllPermissions() }
    }

    fun dataEnabled(kind: HealthData): Boolean = prefs.getBoolean("data_${kind.name}", true)

    fun setDataEnabled(kind: HealthData, on: Boolean) {
        prefs.edit().putBoolean("data_${kind.name}", on).apply()
    }

    /** Store page for installing or updating Health Connect. */
    fun installIntent(): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding"))
            .setPackage("com.android.vending")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Health Connect's own screen for this app's data and permissions. */
    fun manageIntent(): Intent =
        HealthConnectClient.getHealthConnectManageDataIntent(context, PROVIDER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * One full pass: pull what changed in Health Connect, push what changed here, refresh
     * today's steps. Safe to call from anywhere and at any time; runs are serialised, and a
     * missing permission skips that part rather than failing the rest.
     */
    suspend fun sync(): Boolean = mutex.withLock {
        if (!enabled) return false
        val client = client() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrNull() ?: return false
        if (granted.none { it in PERMISSIONS }) return false
        _status.update { it.copy(syncing = true, failed = false) }
        var imported = 0
        var exported = 0
        var failed = false
        val profile = profileDao.get()?.toProfile()
        // Each part runs on its own: one that fails is noted and the rest still sync.
        suspend fun part(block: suspend () -> Int): Int = try {
            block()
        } catch (e: SecurityException) {
            0
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Health Connect sync step failed", e)
            failed = true
            0
        }
        if (dataEnabled(HealthData.BODY_IN)) imported += part { importBody(client, granted) }
        if (dataEnabled(HealthData.WORKOUTS_IN)) imported += part { importWorkouts(client, granted, profile) }
        if (dataEnabled(HealthData.BODY_OUT)) exported += part { exportBody(client, granted, profile) }
        if (dataEnabled(HealthData.WORKOUTS_OUT)) exported += part { exportWorkouts(client, granted) }
        if (dataEnabled(HealthData.MEALS_OUT)) exported += part { exportMeals(client, granted) }
        if (dataEnabled(HealthData.STEPS)) part { readSteps(client, granted); 0 }
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_SYNC, now).putInt(KEY_LAST_IN, imported).putInt(KEY_LAST_OUT, exported).apply()
        _status.update { it.copy(syncing = false, lastSyncAt = now, imported = imported, exported = exported, failed = failed) }
        !failed
    }

    /**
     * The most recent weight in Health Connect from any app or scale, for prefilling a weight
     * field before a sync has brought it in. Null when not connected or not allowed.
     */
    suspend fun latestWeightKg(): Double? {
        if (!enabled) return null
        val client = client() ?: return null
        return runCatching {
            if (read<WeightRecord>() !in client.permissionController.getGrantedPermissions()) return null
            client.readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.after(Instant.now().minusSeconds(IMPORT_DAYS * DAY_SECONDS)),
                    ascendingOrder = false,
                    pageSize = 1,
                ),
            ).records.firstOrNull()?.weight?.inKilograms
        }.getOrNull()
    }

    // ---- In ---------------------------------------------------------------------------------

    /** Weight and body fat written by scales and other apps, via the change log. */
    private suspend fun importBody(client: HealthConnectClient, granted: Set<String>): Int {
        val types = buildSet<KClass<out Record>> {
            if (read<WeightRecord>() in granted) add(WeightRecord::class)
            if (read<BodyFatRecord>() in granted) add(BodyFatRecord::class)
        }
        if (types.isEmpty()) return 0
        var count = 0
        val token = prefs.getString(KEY_TOKEN_BODY, null)
        if (token == null) {
            // First run, or the token lapsed: read the recent past directly, then follow changes.
            val since = Instant.now().minusSeconds(IMPORT_DAYS * DAY_SECONDS)
            val next = client.getChangesToken(ChangesTokenRequest(recordTypes = types))
            if (WeightRecord::class in types) readAll(client, WeightRecord::class, since).forEach { if (upsertWeight(it)) count++ }
            if (BodyFatRecord::class in types) readAll(client, BodyFatRecord::class, since).forEach { if (upsertBodyFat(it)) count++ }
            prefs.edit().putString(KEY_TOKEN_BODY, next).apply()
            return count
        }
        var current: String = token
        while (true) {
            val response = client.getChanges(current)
            if (response.changesTokenExpired) {
                prefs.edit().remove(KEY_TOKEN_BODY).apply()
                return count + importBody(client, granted)
            }
            for (change in response.changes) {
                when (change) {
                    is UpsertionChange -> when (val record = change.record) {
                        is WeightRecord -> if (upsertWeight(record)) count++
                        is BodyFatRecord -> if (upsertBodyFat(record)) count++
                        else -> Unit
                    }
                    is DeletionChange -> removeImportedBodyValue(change.recordId)
                }
            }
            current = response.nextChangesToken
            prefs.edit().putString(KEY_TOKEN_BODY, current).apply()
            if (!response.hasMore) break
        }
        return count
    }

    private fun mine(record: Record) = record.metadata.dataOrigin.packageName == context.packageName

    private suspend fun upsertWeight(record: WeightRecord): Boolean {
        if (mine(record)) return false
        val kg = record.weight.inKilograms.takeIf { it in 20.0..400.0 } ?: return false
        val day = record.time.atZone(record.zoneOffset ?: ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val key = "in:${record.metadata.id}"
        linkDao.get(key)?.let { link ->
            val row = measurementDao.byId(link.localId) ?: run { linkDao.remove(key); null }
            if (row != null) {
                if (row.weightKg != kg || row.epochDay != day) measurementDao.update(row.copy(weightKg = kg, epochDay = day))
                return false
            }
        }
        val sameDay = measurementDao.since(day).filter { it.epochDay == day }
        // Already here: the same reading arrived before this ledger existed, or from a restore.
        sameDay.firstOrNull { it.weightKg != null && kotlin.math.abs(it.weightKg - kg) < 0.05 }?.let {
            linkDao.put(HealthLinkEntity(key, KIND_WEIGHT, it.id))
            return false
        }
        // The scale's body fat for this morning may already be waiting for its weight.
        val waiting = sameDay.firstOrNull { it.source == MeasurementSource.BIA_SCALE.name && it.weightKg == null }
        val id = if (waiting != null) {
            measurementDao.update(waiting.copy(weightKg = kg))
            waiting.id
        } else {
            measurementDao.insert(imported(day).copy(weightKg = kg))
        }
        linkDao.put(HealthLinkEntity(key, KIND_WEIGHT, id))
        return true
    }

    private suspend fun upsertBodyFat(record: BodyFatRecord): Boolean {
        if (mine(record)) return false
        val pct = record.percentage.value.takeIf { it in 2.0..70.0 } ?: return false
        val day = record.time.atZone(record.zoneOffset ?: ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val key = "in:${record.metadata.id}"
        linkDao.get(key)?.let { link ->
            val row = measurementDao.byId(link.localId) ?: run { linkDao.remove(key); null }
            if (row != null) {
                if (row.scaleBodyFatPercent != pct) measurementDao.update(row.copy(scaleBodyFatPercent = pct))
                return false
            }
        }
        val sameDay = measurementDao.since(day).filter { it.epochDay == day }
        sameDay.firstOrNull { it.scaleBodyFatPercent != null && kotlin.math.abs(it.scaleBodyFatPercent - pct) < 0.05 }?.let {
            linkDao.put(HealthLinkEntity(key, KIND_BODY_FAT, it.id))
            return false
        }
        // A scale writes weight and body fat together: join them on one row.
        val waiting = sameDay.firstOrNull { it.source == MeasurementSource.BIA_SCALE.name && it.scaleBodyFatPercent == null }
        val id = if (waiting != null) {
            measurementDao.update(waiting.copy(scaleBodyFatPercent = pct))
            waiting.id
        } else {
            measurementDao.insert(imported(day).copy(scaleBodyFatPercent = pct))
        }
        linkDao.put(HealthLinkEntity(key, KIND_BODY_FAT, id))
        return true
    }

    /** A record deleted in another app: its value leaves the row, and an emptied row goes. */
    private suspend fun removeImportedBodyValue(recordId: String) {
        val key = "in:$recordId"
        val link = linkDao.get(key) ?: return
        linkDao.remove(key)
        if (link.kind == KIND_ACTIVITY) {
            activityDao.deleteById(link.localId)
            return
        }
        val row = measurementDao.byId(link.localId) ?: return
        val updated = when (link.kind) {
            KIND_WEIGHT -> row.copy(weightKg = null)
            KIND_BODY_FAT -> row.copy(scaleBodyFatPercent = null)
            else -> row
        }
        if (updated.source == MeasurementSource.BIA_SCALE.name && updated.weightKg == null && updated.scaleBodyFatPercent == null) {
            measurementDao.deleteById(row.id)
        } else if (updated != row) {
            measurementDao.update(updated)
        }
    }

    private fun imported(day: Long) = MeasurementEntity(
        epochDay = day,
        source = MeasurementSource.BIA_SCALE.name,
        weightKg = null,
        neckCm = null, waistCm = null, hipCm = null, chestCm = null, thighCm = null, armCm = null, calfCm = null,
        chestMm = null, abdomenMm = null, thighMm = null, tricepsMm = null, suprailiacMm = null,
        referenceBodyFatPercent = null,
        note = "Health Connect",
    )

    /** Workouts recorded by watches and other apps, via the change log. */
    private suspend fun importWorkouts(client: HealthConnectClient, granted: Set<String>, profile: Profile?): Int {
        if (read<ExerciseSessionRecord>() !in granted) return 0
        val types = setOf<KClass<out Record>>(ExerciseSessionRecord::class)
        var count = 0
        val token = prefs.getString(KEY_TOKEN_EXERCISE, null)
        if (token == null) {
            val since = Instant.now().minusSeconds(IMPORT_DAYS * DAY_SECONDS)
            val next = client.getChangesToken(ChangesTokenRequest(recordTypes = types))
            readAll(client, ExerciseSessionRecord::class, since).forEach { if (upsertSession(client, granted, it, profile)) count++ }
            prefs.edit().putString(KEY_TOKEN_EXERCISE, next).apply()
            return count
        }
        var current: String = token
        while (true) {
            val response = client.getChanges(current)
            if (response.changesTokenExpired) {
                prefs.edit().remove(KEY_TOKEN_EXERCISE).apply()
                return count + importWorkouts(client, granted, profile)
            }
            for (change in response.changes) {
                when (change) {
                    is UpsertionChange -> (change.record as? ExerciseSessionRecord)?.let { if (upsertSession(client, granted, it, profile)) count++ }
                    is DeletionChange -> removeImportedBodyValue(change.recordId)
                }
            }
            current = response.nextChangesToken
            prefs.edit().putString(KEY_TOKEN_EXERCISE, current).apply()
            if (!response.hasMore) break
        }
        return count
    }

    private suspend fun upsertSession(client: HealthConnectClient, granted: Set<String>, record: ExerciseSessionRecord, profile: Profile?): Boolean {
        if (mine(record)) return false
        val minutes = java.time.Duration.between(record.startTime, record.endTime).toMinutes().toInt()
        if (minutes < MIN_SESSION_MINUTES || minutes > 24 * 60) return false
        val sport = sportFor(record.exerciseType)
        val day = record.startTime.atZone(record.startZoneOffset ?: ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val window = TimeRangeFilter.between(record.startTime, record.endTime)
        val distanceKm = if (sport.hasDistance && read<DistanceRecord>() in granted) {
            runCatching {
                client.aggregate(AggregateRequest(metrics = setOf(DistanceRecord.DISTANCE_TOTAL), timeRangeFilter = window))[DistanceRecord.DISTANCE_TOTAL]?.inKilometers
            }.getOrNull()?.takeIf { it > 0.05 }
        } else {
            null
        }
        val measuredKcal = if (read<ActiveCaloriesBurnedRecord>() in granted) {
            runCatching {
                client.aggregate(AggregateRequest(metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), timeRangeFilter = window))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
            }.getOrNull()?.takeIf { it > 1 }?.let { kotlin.math.round(it).toInt() }
        } else {
            null
        }
        val weight = measurementDao.latestWeightKg() ?: DEFAULT_WEIGHT_KG
        val session = ActivitySessionEntity(
            epochDay = day,
            sport = sport.name,
            title = record.title?.takeIf { it.isNotBlank() } ?: sport.label,
            minutes = minutes,
            intensity = Intensity.MODERATE.name,
            distanceKm = distanceKm,
            netKcal = measuredKcal ?: ActivityCalories.netKcal(sport, Intensity.MODERATE, minutes, weight),
        )
        val key = "in:${record.metadata.id}"
        val existing = linkDao.get(key)?.let { activityDao.byId(it.localId) }
        if (existing != null) {
            activityDao.update(session.copy(id = existing.id))
            return false
        }
        val id = activityDao.insert(session)
        linkDao.put(HealthLinkEntity(key, KIND_ACTIVITY, id))
        return true
    }

    private suspend fun readSteps(client: HealthConnectClient, granted: Set<String>) {
        if (read<StepsRecord>() !in granted) return
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val total = client.aggregate(
            AggregateRequest(metrics = setOf(StepsRecord.COUNT_TOTAL), timeRangeFilter = TimeRangeFilter.between(start, Instant.now())),
        )[StepsRecord.COUNT_TOTAL] ?: 0L
        prefs.edit().putLong(KEY_STEPS, total).putLong(KEY_STEPS_DAY, LocalDate.now().toEpochDay()).apply()
        _status.update { it.copy(stepsToday = total) }
    }

    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, since: Instant): List<T> {
        val out = mutableListOf<T>()
        var page: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(recordType = type, timeRangeFilter = TimeRangeFilter.after(since), pageToken = page),
            )
            out += response.records
            page = response.pageToken
        } while (!page.isNullOrEmpty())
        return out
    }

    // ---- Out --------------------------------------------------------------------------------

    /** One record to write, keyed by the client id the app gives it. */
    private class Outgoing(val clientId: String, val kind: String, val localId: Long, val hash: Long, val build: (version: Long) -> Record)

    private suspend fun exportBody(client: HealthConnectClient, granted: Set<String>, profile: Profile?): Int {
        val outgoing = mutableListOf<Outgoing>()
        val importedIds = (linkDao.imports(KIND_WEIGHT) + linkDao.imports(KIND_BODY_FAT)).map { it.localId }.toSet()
        val fatByRow = profile?.let { runCatching { composition.bodyFatByRow(it) }.getOrNull() }.orEmpty()
        val canWeight = write<WeightRecord>() in granted
        val canFat = write<BodyFatRecord>() in granted
        val canLean = write<LeanBodyMassRecord>() in granted
        for (m in measurementDao.since(0)) {
            // A reading that came from Health Connect is already there.
            if (m.id in importedIds || m.source == MeasurementSource.BIA_SCALE.name) continue
            val at = morningOf(m.epochDay)
            val offset = offsetAt(at)
            val weight = m.weightKg
            val fat = fatByRow[m.id]
            if (canWeight && weight != null) {
                outgoing += Outgoing("sq-w-${m.id}", KIND_WEIGHT, m.id, hashOf(m.epochDay, weight)) { v ->
                    WeightRecord(time = at, zoneOffset = offset, weight = Mass.kilograms(weight), metadata = Metadata.manualEntry(clientRecordId = "sq-w-${m.id}", clientRecordVersion = v))
                }
            }
            if (canFat && fat != null) {
                val rounded = kotlin.math.round(fat * 10) / 10.0
                outgoing += Outgoing("sq-bf-${m.id}", KIND_BODY_FAT, m.id, hashOf(m.epochDay, rounded)) { v ->
                    BodyFatRecord(time = at, zoneOffset = offset, percentage = Percentage(rounded), metadata = Metadata.manualEntry(clientRecordId = "sq-bf-${m.id}", clientRecordVersion = v))
                }
            }
            if (canLean && weight != null && fat != null) {
                val lean = kotlin.math.round(weight * (1 - fat / 100.0) * 10) / 10.0
                outgoing += Outgoing("sq-lbm-${m.id}", KIND_LEAN, m.id, hashOf(m.epochDay, lean)) { v ->
                    LeanBodyMassRecord(time = at, zoneOffset = offset, mass = Mass.kilograms(lean), metadata = Metadata.manualEntry(clientRecordId = "sq-lbm-${m.id}", clientRecordVersion = v))
                }
            }
        }
        val height = profileDao.get()?.heightCm
        if (write<HeightRecord>() in granted && height != null && height in 100.0..250.0) {
            val now = Instant.now()
            outgoing += Outgoing("sq-height", KIND_HEIGHT, 0, hashOf(0, height)) { v ->
                HeightRecord(time = now, zoneOffset = offsetAt(now), height = Length.meters(height / 100.0), metadata = Metadata.manualEntry(clientRecordId = "sq-height", clientRecordVersion = v))
            }
        }
        return push(client, outgoing, setOf(KIND_WEIGHT, KIND_BODY_FAT, KIND_LEAN, KIND_HEIGHT), keepStale = setOf(KIND_HEIGHT))
    }

    private suspend fun exportWorkouts(client: HealthConnectClient, granted: Set<String>): Int {
        if (write<ExerciseSessionRecord>() !in granted) return 0
        val outgoing = mutableListOf<Outgoing>()
        // Strength: one session per training day, the length the sets suggest.
        workoutDao.since(0).groupBy { it.epochDay }.forEach { (day, sets) ->
            val minutes = (sets.size * MINUTES_PER_SET).coerceIn(15, 120)
            val start = eveningOf(day)
            val end = start.plusSeconds(minutes * 60L)
            val exercises = sets.map { it.exerciseName }.distinct()
            val title = "Strength training"
            val notes = exercises.take(8).joinToString(", ")
            outgoing += Outgoing("sq-sets-$day", KIND_SETS, day, hashOf(day, sets.size.toDouble(), notes.hashCode().toDouble())) { v ->
                ExerciseSessionRecord(
                    startTime = start, startZoneOffset = offsetAt(start), endTime = end, endZoneOffset = offsetAt(end),
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                    title = title, notes = notes,
                    metadata = Metadata.manualEntry(clientRecordId = "sq-sets-$day", clientRecordVersion = v),
                )
            }
        }
        // Sessions logged here (not the ones that came from Health Connect).
        val importedIds = linkDao.imports(KIND_ACTIVITY).map { it.localId }.toSet()
        activityDao.since(0).filter { it.id !in importedIds }.forEach { s ->
            val start = afternoonOf(s.epochDay)
            val end = start.plusSeconds(s.minutes.coerceAtLeast(1) * 60L)
            val sport = runCatching { Sport.valueOf(s.sport) }.getOrDefault(Sport.OTHER)
            outgoing += Outgoing("sq-act-${s.id}", KIND_ACTIVITY, s.id, hashOf(s.epochDay, s.minutes.toDouble(), s.title.hashCode().toDouble())) { v ->
                ExerciseSessionRecord(
                    startTime = start, startZoneOffset = offsetAt(start), endTime = end, endZoneOffset = offsetAt(end),
                    exerciseType = exerciseTypeFor(sport),
                    title = s.title,
                    metadata = Metadata.manualEntry(clientRecordId = "sq-act-${s.id}", clientRecordVersion = v),
                )
            }
        }
        return push(client, outgoing, setOf(KIND_SETS, KIND_ACTIVITY))
    }

    private suspend fun exportMeals(client: HealthConnectClient, granted: Set<String>): Int {
        if (write<NutritionRecord>() !in granted) return 0
        val outgoing = mealLogDao.since(0).map { meal ->
            val (hour, type) = mealSlot(meal.mealName)
            val start = LocalDate.ofEpochDay(meal.epochDay).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant()
            val end = start.plusSeconds(15 * 60)
            Outgoing(
                "sq-meal-${meal.id}", KIND_MEAL, meal.id,
                hashOf(meal.epochDay, meal.calories.toDouble(), meal.proteinG.toDouble(), meal.carbsG.toDouble(), meal.fatG.toDouble()),
            ) { v ->
                NutritionRecord(
                    startTime = start, startZoneOffset = offsetAt(start), endTime = end, endZoneOffset = offsetAt(end),
                    name = meal.mealName,
                    mealType = type,
                    energy = Energy.kilocalories(meal.calories.toDouble()),
                    protein = Mass.grams(meal.proteinG.toDouble()),
                    totalCarbohydrate = Mass.grams(meal.carbsG.toDouble()),
                    totalFat = Mass.grams(meal.fatG.toDouble()),
                    metadata = Metadata.manualEntry(clientRecordId = "sq-meal-${meal.id}", clientRecordVersion = v),
                )
            }
        }
        return push(client, outgoing, setOf(KIND_MEAL))
    }

    /**
     * Writes what is new or changed, in batches, and deletes from Health Connect what was
     * removed here. The version is the write time, so a later change always wins the upsert.
     */
    private suspend fun push(client: HealthConnectClient, outgoing: List<Outgoing>, kinds: Set<String>, keepStale: Set<String> = emptySet()): Int {
        val known = linkDao.exports().filter { it.kind in kinds }.associateBy { it.key }
        val changed = outgoing.filter { known["out:${it.clientId}"]?.hash != it.hash }
        val version = System.currentTimeMillis()
        changed.chunked(BATCH).forEach { batch ->
            client.insertRecords(batch.map { it.build(version) })
            batch.forEach { linkDao.put(HealthLinkEntity("out:${it.clientId}", it.kind, it.localId, it.hash)) }
        }
        val current = outgoing.map { "out:${it.clientId}" }.toSet()
        val stale = known.values.filter { it.key !in current && it.kind !in keepStale }
        stale.groupBy { typeForKind(it.kind) }.forEach { (type, links) ->
            if (type == null) return@forEach
            links.chunked(BATCH).forEach { batch ->
                runCatching { client.deleteRecords(type, emptyList(), batch.map { it.key.removePrefix("out:") }) }
                batch.forEach { linkDao.remove(it.key) }
            }
        }
        return changed.size
    }

    private fun typeForKind(kind: String): KClass<out Record>? = when (kind) {
        KIND_WEIGHT -> WeightRecord::class
        KIND_BODY_FAT -> BodyFatRecord::class
        KIND_LEAN -> LeanBodyMassRecord::class
        KIND_HEIGHT -> HeightRecord::class
        KIND_SETS, KIND_ACTIVITY -> ExerciseSessionRecord::class
        KIND_MEAL -> NutritionRecord::class
        else -> null
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private fun hashOf(vararg values: Number): Long = values.fold(17L) { acc, v -> acc * 31 + v.toDouble().toBits() }

    private fun at(day: Long, time: LocalTime): Instant = LocalDate.ofEpochDay(day).atTime(time).atZone(ZoneId.systemDefault()).toInstant()

    /** Measurements carry a day, not a time: they are written at the usual weigh-in hour. */
    private fun morningOf(day: Long) = at(day, LocalTime.of(8, 0))
    private fun afternoonOf(day: Long) = at(day, LocalTime.of(17, 0))
    private fun eveningOf(day: Long) = at(day, LocalTime.of(18, 30))
    private fun offsetAt(instant: Instant) = ZonedDateTime.ofInstant(instant, ZoneId.systemDefault()).offset

    private fun mealSlot(name: String): Pair<Int, Int> {
        val n = name.lowercase()
        return when {
            "breakfast" in n -> 8 to MealType.MEAL_TYPE_BREAKFAST
            "lunch" in n -> 13 to MealType.MEAL_TYPE_LUNCH
            "dinner" in n || "supper" in n -> 19 to MealType.MEAL_TYPE_DINNER
            "snack" in n || "shake" in n -> 16 to MealType.MEAL_TYPE_SNACK
            else -> 12 to MealType.MEAL_TYPE_UNKNOWN
        }
    }

    private fun com.squeeze.app.data.db.ProfileEntity.toProfile() = Profile(
        heightCm = heightCm,
        birthYear = birthYear,
        sex = Sex.valueOf(sex),
        trainingAge = runCatching { TrainingAge.valueOf(trainingAge) }.getOrDefault(TrainingAge.NOVICE),
        goal = runCatching { Goal.valueOf(goal) }.getOrDefault(Goal.HYPERTROPHY),
        unitSystem = runCatching { UnitSystem.valueOf(unitSystem) }.getOrDefault(UnitSystem.METRIC),
        targetBodyFatPercent = targetBodyFatPercent,
        targetWeightKg = targetWeightKg,
        targetEpochDay = targetEpochDay,
    )

    companion object {
        const val PROVIDER = "com.google.android.apps.healthdata"
        private const val TAG = "HealthSync"
        private const val PREFS = "health_sync"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LAST_IN = "last_in"
        private const val KEY_LAST_OUT = "last_out"
        private const val KEY_TOKEN_BODY = "token_body"
        private const val KEY_TOKEN_EXERCISE = "token_exercise"
        private const val KEY_STEPS = "steps"
        private const val KEY_STEPS_DAY = "steps_day"

        private const val KIND_WEIGHT = "weight"
        private const val KIND_BODY_FAT = "bodyfat"
        private const val KIND_LEAN = "lean"
        private const val KIND_HEIGHT = "height"
        private const val KIND_SETS = "sets"
        private const val KIND_ACTIVITY = "activity"
        private const val KIND_MEAL = "meal"

        /** How far back the first sync reads. */
        private const val IMPORT_DAYS = 90L
        private const val DAY_SECONDS = 86_400L
        private const val MIN_SESSION_MINUTES = 5
        private const val MINUTES_PER_SET = 3
        private const val BATCH = 100
        private const val DEFAULT_WEIGHT_KG = 75.0

        /** Read background data, so sync keeps running with the app closed. */
        const val BACKGROUND_PERMISSION = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

        inline fun <reified T : Record> read() = HealthPermission.getReadPermission(T::class)
        inline fun <reified T : Record> write() = HealthPermission.getWritePermission(T::class)

        /** Every permission the app asks for, all listed in the manifest. */
        val PERMISSIONS: Set<String> = setOf(
            read<WeightRecord>(), write<WeightRecord>(),
            read<BodyFatRecord>(), write<BodyFatRecord>(),
            write<LeanBodyMassRecord>(),
            write<HeightRecord>(),
            read<ExerciseSessionRecord>(), write<ExerciseSessionRecord>(),
            read<DistanceRecord>(),
            read<ActiveCaloriesBurnedRecord>(),
            read<StepsRecord>(),
            write<NutritionRecord>(),
        )

        /** Health Connect exercise types, mapped to the sports the app logs. */
        fun sportFor(type: Int): Sport = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Sport.RUNNING
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Sport.CYCLING
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Sport.SWIMMING
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> Sport.WALKING
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Sport.HIKING
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> Sport.ROWING
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER, ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AMERICAN -> Sport.FOOTBALL
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> Sport.BASKETBALL
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> Sport.TENNIS
            ExerciseSessionRecord.EXERCISE_TYPE_SQUASH, ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> Sport.PADEL
            ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL -> Sport.VOLLEYBALL
            ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS, ExerciseSessionRecord.EXERCISE_TYPE_BOXING -> Sport.MARTIAL_ARTS
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> Sport.HIIT
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA, ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> Sport.YOGA
            ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING -> Sport.CLIMBING
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> Sport.DANCE
            ExerciseSessionRecord.EXERCISE_TYPE_SKIING, ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING -> Sport.SKIING
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> Sport.STRENGTH
            else -> Sport.OTHER
        }

        fun exerciseTypeFor(sport: Sport): Int = when (sport) {
            Sport.STRENGTH -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
            Sport.RUNNING -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
            Sport.CYCLING -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
            Sport.SWIMMING -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
            Sport.WALKING -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
            Sport.HIKING -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
            Sport.ROWING -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING
            Sport.FOOTBALL -> ExerciseSessionRecord.EXERCISE_TYPE_SOCCER
            Sport.BASKETBALL -> ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL
            Sport.TENNIS -> ExerciseSessionRecord.EXERCISE_TYPE_TENNIS
            Sport.PADEL -> ExerciseSessionRecord.EXERCISE_TYPE_SQUASH
            Sport.VOLLEYBALL -> ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL
            Sport.MARTIAL_ARTS -> ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS
            Sport.HIIT -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
            Sport.CROSSFIT -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
            Sport.YOGA -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
            Sport.CLIMBING -> ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING
            Sport.DANCE -> ExerciseSessionRecord.EXERCISE_TYPE_DANCING
            Sport.SKIING -> ExerciseSessionRecord.EXERCISE_TYPE_SKIING
            Sport.OTHER -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
        }
    }
}

/** The kinds of data the user can switch on and off, each direction separately. */
enum class HealthData { BODY_IN, BODY_OUT, WORKOUTS_IN, WORKOUTS_OUT, MEALS_OUT, STEPS }
