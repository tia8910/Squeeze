package com.squeeze.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A stored measurement session.
 *
 * [source] is persisted rather than derived because the trend engine weights observations
 * by how noisy their method is, and because mixing a tape reading with a photo estimate
 * without recording which was which silently corrupts the trend.
 */
@Entity(tableName = "measurements", indices = [Index("epochDay")])
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val source: String,
    val weightKg: Double?,
    val neckCm: Double?,
    val waistCm: Double?,
    val hipCm: Double?,
    val chestCm: Double?,
    val thighCm: Double?,
    val armCm: Double?,
    val calfCm: Double?,
    val chestMm: Double?,
    val abdomenMm: Double?,
    val thighMm: Double?,
    val tricepsMm: Double?,
    val suprailiacMm: Double?,
    /** A DEXA or BodPod result entered by hand; anchors personal calibration. */
    val referenceBodyFatPercent: Double?,
    val note: String?,
    /**
     * Identifier of the encrypted scan photograph, when one was kept.
     *
     * Null for tape entries and for any scan recorded before photographs were stored. The
     * file lives in the app's private storage under this name; see ScanPhotoStore.
     */
    val photoId: String? = null,
    /**
     * The appearance band the user matched themselves to, if they did.
     *
     * Defaulted so existing construction sites and migrated rows both mean "not asked",
     * which is the truth for every measurement taken before this column existed.
     */
    val visualBodyFatPercent: Double? = null,
    /**
     * Body fat read from the silhouette's proportions alone; see SilhouetteBodyFat.
     *
     * Stored rather than recomputed because it needs the pixel width profile, which lives
     * only for the duration of the scan.
     */
    val shapeBodyFatPercent: Double? = null,
    /**
     * Body fat read from the abdomen's side-on depth; see AbdominalProfile.
     *
     * Present only when a side photograph was taken. Stored separately from the shape figure
     * because the two measure different axes and carry different offsets — the front view
     * measures the axis abdominal fat moves along least, which is why it needed a companion
     * rather than a correction.
     */
    val abdominalBodyFatPercent: Double? = null,
    /**
     * How wide the shape figure's interval was when it was recorded.
     *
     * Stored because it is the only thing that distinguishes a measurement of adiposity from
     * a bound, and it was being thrown away. The scan produced an estimate carrying ±9 when
     * the outline could not resolve the body; only the percentage was written, and the
     * repository rebuilt the estimate at the method's ordinary ±5 — so a reading that had
     * said "I cannot tell" re-entered the fusion claiming full precision, and outweighed
     * methods that had actually measured something.
     *
     * Null on rows written before this column existed. See PlateauPrior.isBounded for what
     * those fall back to.
     */
    val shapeStandardErrorPercent: Double? = null,
    /**
     * Body fat a bioimpedance smart scale reported, read from Health Connect.
     *
     * Its own column rather than the reference field: a scale is not a lab measurement and
     * must not anchor the personal calibration. Null on every row the app measured itself.
     */
    val scaleBodyFatPercent: Double? = null,
)

/**
 * One Health Connect record the app has seen or written, and the local row it stands for.
 *
 * Imports are keyed by the record's Health Connect id so an edit or a delete in another app
 * reaches the right row, and a record is never imported twice. Exports are keyed by the
 * client id the app gave the record, so a local change updates it in place and a local
 * delete removes it.
 *
 * @param key "in:<health connect id>" for an import, "out:<client record id>" for an export
 * @param kind what the local row is: "measurement", "activity", "sets", "meal", "height"
 * @param localId the local row's id; for exports whose source is a day, the epoch day
 * @param hash for an export, a hash of what was written, so an unchanged row is not
 *   written again and a changed one is
 */
@Entity(tableName = "health_links", indices = [Index("kind")])
data class HealthLinkEntity(
    @PrimaryKey val key: String,
    val kind: String,
    val localId: Long,
    val hash: Long = 0,
)

/**
 * A logged set.
 *
 * @param rir reps left in reserve as judged by the lifter. The programme prescribes RIR
 *   rather than a load, so this is what closes the loop on whether the prescription landed.
 */
@Entity(tableName = "logged_sets", indices = [Index("epochDay"), Index("exerciseName")])
data class LoggedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val exerciseName: String,
    val muscleGroup: String,
    val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    val programWeekIndex: Int?,
)

/**
 * A generated training block, stored so it survives regeneration and can be exported.
 *
 * @param payload the mesocycle serialised as JSON. Programmes are portable files by
 *   design: sharing one is how a coach hands work to a client without a server, and how
 *   the app spreads without a referral backend.
 */
@Entity(tableName = "mesocycles")
data class MesocycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdEpochDay: Long,
    val name: String,
    val goal: String,
    val payload: String,
    val isActive: Boolean,
)

/** The single-row user profile. */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val heightCm: Double,
    val birthYear: Int,
    val sex: String,
    val trainingAge: String,
    val goal: String,
    val unitSystem: String,
    /** Target body fat and its deadline; see [com.squeeze.core.model.Profile]. */
    val targetBodyFatPercent: Double? = null,
    /** A bodyweight to arrive at. Null when the goal is not about weight. */
    val targetWeightKg: Double? = null,
    val targetEpochDay: Long? = null,
    /**
     * Sessions a week, as the training programme was last generated with. Read by the
     * nutrition plan for its activity factor, so the two cannot disagree about how hard the
     * user trains. Null until a programme has been generated.
     */
    val trainingDaysPerWeek: Int? = null,
    /** The sports the user trains, comma-separated `Discipline` names; null until chosen. */
    val disciplines: String? = null,
    /** Favourite foods, `|`-separated names from the food library; null until chosen. */
    val favouriteFoods: String? = null,
    /** When the user usually trains, a `TrainingTime` name; null until asked. */
    val trainingTime: String? = null,
)

/**
 * One human judgement about one region of one scan photograph.
 *
 * Keyed by the hash of the image bytes rather than by the photo's storage id, and that is what
 * makes the corpus portable. A storage id means something only to the device that minted it; a
 * hash of the pixels means the same thing everywhere, so a labels file exported from this
 * phone can be checked against the same photographs on the machine that trains the model, and
 * a mislabelled file cannot quietly attach itself to the wrong judgement.
 *
 * The photograph itself never leaves the device. See com.squeeze.core.corpus.LabelFile.
 *
 * @param region the [com.squeeze.core.corpus.DefinitionRegion] name
 * @param visible whether separation is visible with the subject relaxed
 * @param unusable set when the photograph cannot answer the question at all. Stored rather
 *   than discarded, because how many photographs are unusable is itself worth measuring.
 */
@Entity(
    tableName = "definition_labels",
    primaryKeys = ["photoHash", "region"],
    indices = [Index("photoHash")],
)
data class DefinitionLabelEntity(
    val photoHash: String,
    val region: String,
    val capturedEpochDay: Long,
    val visible: Boolean,
    val unusable: Boolean,
    /** When the judgement was made, so a revision can be told from an original. */
    val labelledEpochDay: Long,
)

/**
 * One AI physique read: how developed each muscle group looked on a saved scan's front photo.
 *
 * Kept so the rest of the app can act on it — the training programme prioritises the weak
 * groups, the nutrition plan explains itself in terms of them, and the next scan can show
 * what moved. One row per day; a second scan on the same day replaces the first.
 *
 * @param scores `GROUP=score` pairs separated by commas, e.g. `CHEST=0.42,ARMS=0.31`
 * @param goal the goal the read was ranked against
 */
@Entity(tableName = "physique_reads")
data class PhysiqueReadEntity(
    @PrimaryKey val epochDay: Long,
    val goal: String,
    val scores: String,
)

/**
 * One logged session of any sport — a run, a Pilates class, a match, a gym session.
 *
 * Strength sets are logged set by set in [LoggedSetEntity]; this row carries the session's
 * duration and energy so the nutrition plan can count what was actually done.
 *
 * @param sport a `Sport` name
 * @param netKcal calories above rest, worked out at logging time from the bodyweight then
 */
@Entity(tableName = "activity_sessions")
data class ActivitySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val sport: String,
    val title: String,
    val minutes: Int,
    val intensity: String,
    val distanceKm: Double?,
    val netKcal: Int,
)

/**
 * A meal from the Fuel plan the user ticked as eaten.
 *
 * The figures are copied from the plan at the moment of ticking, so a plan rebuilt later
 * (new favourites, a new weight) does not rewrite what was already eaten.
 */
@Entity(tableName = "meal_logs", indices = [Index("epochDay")])
data class MealLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val mealName: String,
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
)

/**
 * One photo of a physique check: the pose and the encrypted photo it points at.
 *
 * The photo itself lives in [com.squeeze.app.data.photo.ScanPhotoStore], encrypted; this row
 * only says which pose it is and which day it was taken, so two checks can be put side by side.
 *
 * A finished check's report is kept in the same table, so no new table is needed: [pose] is
 * [REPORT] and [photoId] holds the report's numbers as text
 * ([com.squeeze.core.physique.PhysiqueCheckReports.encode]), not a photo. Code that treats rows
 * as photos skips those.
 */
@Entity(tableName = "physique_checks", indices = [Index("epochDay")])
data class PhysiqueCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val pose: String,
    val photoId: String,
) {
    companion object {
        /** The [pose] of a row that holds a finished check's report. */
        const val REPORT = "REPORT"
    }
}
