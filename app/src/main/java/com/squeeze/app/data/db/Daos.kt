package com.squeeze.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MeasurementDao {

    @Query("SELECT * FROM measurements ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<MeasurementEntity>>

    /** Reference scans only, used to fit personal calibration. */
    @Query("SELECT * FROM measurements WHERE referenceBodyFatPercent IS NOT NULL ORDER BY epochDay ASC")
    suspend fun referenceScans(): List<MeasurementEntity>

    @Query("SELECT * FROM measurements WHERE epochDay >= :sinceEpochDay ORDER BY epochDay ASC")
    suspend fun since(sinceEpochDay: Long): List<MeasurementEntity>

    /**
     * The most recent recorded bodyweight, if there is one.
     *
     * The scan needs it before the user has typed anything: what the outline reports on its
     * plateau depends on the body's build, and the last weight is a far better answer to
     * "what does this person weigh" than no answer at all. Overridden the moment a weight is
     * entered on the result screen.
     */
    @Query(
        """
        SELECT weightKg FROM measurements
        WHERE weightKg IS NOT NULL
        ORDER BY epochDay DESC, id DESC
        LIMIT 1
        """,
    )
    suspend fun latestWeightKg(): Double?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(measurement: MeasurementEntity): Long

    @Query("SELECT * FROM measurements WHERE id = :id")
    suspend fun byId(id: Long): MeasurementEntity?

    @Query("DELETE FROM measurements WHERE id = :id")
    suspend fun deleteById(id: Long)

    @androidx.room.Update
    suspend fun update(measurement: MeasurementEntity)

    @Delete
    suspend fun delete(measurement: MeasurementEntity)

    @Query("DELETE FROM measurements")
    suspend fun deleteAll()
}

@Dao
interface WorkoutDao {

    @Query("SELECT * FROM logged_sets ORDER BY epochDay DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<LoggedSetEntity>>

    @Query("SELECT * FROM logged_sets WHERE epochDay = :epochDay ORDER BY id ASC")
    fun observeDay(epochDay: Long): Flow<List<LoggedSetEntity>>

    /**
     * Best set for an exercise, ranked by weight then reps. Drives progression prompts:
     * the app suggests adding load once the user beats this at the prescribed RIR.
     */
    @Query(
        """
        SELECT * FROM logged_sets
        WHERE exerciseName = :exerciseName
        ORDER BY weightKg DESC, reps DESC
        LIMIT 1
        """,
    )
    suspend fun bestSet(exerciseName: String): LoggedSetEntity?

    @Query("SELECT COUNT(*) FROM logged_sets WHERE muscleGroup = :group AND epochDay >= :sinceEpochDay")
    suspend fun setCountSince(group: String, sinceEpochDay: Long): Int

    @Insert
    suspend fun insert(set: LoggedSetEntity): Long

    @Query("SELECT * FROM logged_sets WHERE epochDay >= :sinceEpochDay ORDER BY epochDay ASC, id ASC")
    suspend fun since(sinceEpochDay: Long): List<LoggedSetEntity>

    /** The sets of [exerciseName] from the last day it was logged before [beforeEpochDay]. */
    @Query(
        """
        SELECT * FROM logged_sets WHERE exerciseName = :exerciseName AND epochDay = (
            SELECT MAX(epochDay) FROM logged_sets
            WHERE exerciseName = :exerciseName AND epochDay < :beforeEpochDay
        ) ORDER BY id ASC
        """,
    )
    suspend fun lastSession(exerciseName: String, beforeEpochDay: Long): List<LoggedSetEntity>

    @Delete
    suspend fun delete(set: LoggedSetEntity)

    @Query("DELETE FROM logged_sets")
    suspend fun deleteAll()
}

@Dao
interface MesocycleDao {

    @Query("SELECT * FROM mesocycles WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<MesocycleEntity?>

    @Query("SELECT * FROM mesocycles ORDER BY createdEpochDay DESC")
    fun observeAll(): Flow<List<MesocycleEntity>>

    @Query("SELECT * FROM mesocycles ORDER BY id ASC")
    suspend fun all(): List<MesocycleEntity>

    @Query("UPDATE mesocycles SET isActive = 0")
    suspend fun clearActive()

    @Insert
    suspend fun insert(mesocycle: MesocycleEntity): Long

    @Query("DELETE FROM mesocycles")
    suspend fun deleteAll()
}

@Dao
interface ProfileDao {

    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Upsert
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profile")
    suspend fun deleteAll()
}

@Dao
interface DefinitionLabelDao {

    @Query("SELECT * FROM definition_labels ORDER BY photoHash ASC, region ASC")
    suspend fun all(): List<DefinitionLabelEntity>

    @Query("SELECT * FROM definition_labels WHERE photoHash = :photoHash")
    suspend fun forPhoto(photoHash: String): List<DefinitionLabelEntity>

    /** How many photographs have been judged at all, which is the corpus's real size. */
    @Query("SELECT COUNT(DISTINCT photoHash) FROM definition_labels")
    fun observePhotoCount(): Flow<Int>

    /**
     * Replaces rather than ignores on conflict.
     *
     * A second judgement about the same photograph and region is someone changing their mind,
     * and the later one is the one to keep. Ignoring it would silently discard a correction,
     * which is the worst outcome for a set whose whole value is that a person stands behind
     * every row.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(labels: List<DefinitionLabelEntity>)

    @Query("DELETE FROM definition_labels WHERE photoHash = :photoHash")
    suspend fun clearPhoto(photoHash: String)

    @Query("DELETE FROM definition_labels")
    suspend fun deleteAll()
}

@Dao
interface PhysiqueDao {

    @Query("SELECT * FROM physique_reads ORDER BY epochDay ASC")
    suspend fun all(): List<PhysiqueReadEntity>

    @Query("SELECT * FROM physique_reads ORDER BY epochDay DESC LIMIT 1")
    suspend fun latest(): PhysiqueReadEntity?

    @Query("SELECT * FROM physique_reads WHERE epochDay = :epochDay")
    suspend fun on(epochDay: Long): PhysiqueReadEntity?

    @Query("SELECT * FROM physique_reads WHERE epochDay < :epochDay ORDER BY epochDay DESC LIMIT 1")
    suspend fun before(epochDay: Long): PhysiqueReadEntity?

    @Upsert
    suspend fun upsert(read: PhysiqueReadEntity)

    @Query("DELETE FROM physique_reads")
    suspend fun deleteAll()

    @Query("DELETE FROM physique_reads WHERE epochDay = :epochDay")
    suspend fun deleteOn(epochDay: Long)
}

@Dao
interface ActivityDao {

    @Query("SELECT * FROM activity_sessions WHERE epochDay >= :sinceEpochDay ORDER BY epochDay DESC, id DESC")
    suspend fun since(sinceEpochDay: Long): List<ActivitySessionEntity>

    @Insert
    suspend fun insert(session: ActivitySessionEntity): Long

    @Delete
    suspend fun delete(session: ActivitySessionEntity)

    @Query("SELECT * FROM activity_sessions WHERE id = :id")
    suspend fun byId(id: Long): ActivitySessionEntity?

    @Query("DELETE FROM activity_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @androidx.room.Update
    suspend fun update(session: ActivitySessionEntity)

    @Query("DELETE FROM activity_sessions")
    suspend fun deleteAll()
}

@Dao
interface MealLogDao {

    @Query("SELECT * FROM meal_logs WHERE epochDay = :epochDay ORDER BY id ASC")
    suspend fun forDay(epochDay: Long): List<MealLogEntity>

    @Query("SELECT * FROM meal_logs WHERE epochDay >= :sinceEpochDay ORDER BY epochDay ASC")
    suspend fun since(sinceEpochDay: Long): List<MealLogEntity>

    @Query("SELECT DISTINCT epochDay FROM meal_logs WHERE epochDay >= :sinceEpochDay")
    suspend fun daysLoggedSince(sinceEpochDay: Long): List<Long>

    @Insert
    suspend fun insert(entry: MealLogEntity)

    @Query("DELETE FROM meal_logs WHERE epochDay = :epochDay AND mealName = :mealName")
    suspend fun remove(epochDay: Long, mealName: String)

    @Query("DELETE FROM meal_logs")
    suspend fun deleteAll()
}

@Dao
interface PhysiqueCheckDao {

    @Query("SELECT * FROM physique_checks WHERE epochDay = :epochDay ORDER BY id ASC")
    suspend fun forDay(epochDay: Long): List<PhysiqueCheckEntity>

    /** The latest day with check photos before [epochDay], or null when there is none. */
    @Query("SELECT MAX(epochDay) FROM physique_checks WHERE epochDay < :epochDay AND pose != 'REPORT'")
    suspend fun dayBefore(epochDay: Long): Long?

    @Insert
    suspend fun insert(entry: PhysiqueCheckEntity)

    /** Every row of one kind, newest first; used for the saved reports (see PhysiqueCheckEntity). */
    @Query("SELECT * FROM physique_checks WHERE pose = :pose ORDER BY id DESC")
    suspend fun withPose(pose: String): List<PhysiqueCheckEntity>

    @Query("DELETE FROM physique_checks WHERE id = :id")
    suspend fun removeById(id: Long)

    @Query("DELETE FROM physique_checks WHERE epochDay = :epochDay AND pose = :pose")
    suspend fun remove(epochDay: Long, pose: String)
}

/** The ledger of what was imported from and written to Health Connect; see HealthLinkEntity. */
@Dao
interface HealthLinkDao {

    @Query("SELECT * FROM health_links WHERE `key` = :key")
    suspend fun get(key: String): HealthLinkEntity?

    @Query("SELECT * FROM health_links WHERE `key` LIKE 'out:%'")
    suspend fun exports(): List<HealthLinkEntity>

    @Query("SELECT * FROM health_links WHERE `key` LIKE 'in:%' AND kind = :kind")
    suspend fun imports(kind: String): List<HealthLinkEntity>

    @Upsert
    suspend fun put(link: HealthLinkEntity)

    @Query("DELETE FROM health_links WHERE `key` = :key")
    suspend fun remove(key: String)

    @Query("DELETE FROM health_links")
    suspend fun deleteAll()
}
