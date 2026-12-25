package com.squeeze.app.data

import android.graphics.Bitmap
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.PhysiqueDao
import com.squeeze.app.data.db.PhysiqueReadEntity
import com.squeeze.app.data.db.WorkoutDao
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.scan.BodyDetector
import com.squeeze.app.scan.ClipAppearance
import com.squeeze.core.scan.AppearanceEstimator
import com.squeeze.core.scan.BodySizes
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.MuscleProgress
import com.squeeze.core.scan.PhysiqueRegions
import com.squeeze.core.scan.ProgressReport
import com.squeeze.core.scan.ScanPoint
import com.squeeze.core.workout.DatedSet
import com.squeeze.core.workout.LoggedSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** What one scan photo says about size and body fat, read the same way for every scan. */
data class ScanMarks(val sizes: BodySizes?, val fat: Double?)

/**
 * Muscle progress over all saved scans.
 *
 * Every saved photo is read once more with today's reader, so scans from before this existed count
 * too and a change in how the app reads bodies does not look like a change in the body. The result
 * is kept beside the scan's scores; the photos stay encrypted on the phone.
 */
@Singleton
class MuscleHistory @Inject constructor(
    private val physiqueDao: PhysiqueDao,
    private val measurementDao: MeasurementDao,
    private val workoutDao: WorkoutDao,
    private val photos: ScanPhotoStore,
    private val detector: BodyDetector,
    private val clip: ClipAppearance,
    private val coach: CoachRepository,
    private val scope: CoroutineScope,
) {
    private val reading = Mutex()

    /** Reads a front photo already the right way up. */
    suspend fun marks(photo: Bitmap): ScanMarks = withContext(Dispatchers.Default) {
        val look = detector.sizes(photo)
        val fat = look?.first?.let { pose ->
            val belly = PhysiqueRegions.regions(pose, photo.width.toDouble() / photo.height)[MuscleGroup.ABS]
            clip.read(photo, AppearanceEstimator.region(pose), belly = belly)?.percent
        }
        ScanMarks(look?.second, fat)
    }

    /** Reads the saved photos that have not been read yet, newest first, away from any screen. */
    fun catchUp() {
        scope.launch { runCatching { catchUpNow() } }
    }

    private suspend fun catchUpNow() = reading.withLock {
        val since = LocalDate.now().toEpochDay() - WINDOW
        val shots = withContext(Dispatchers.IO) { measurementDao.since(since) }.filter { it.photoId != null }.associateBy { it.epochDay }
        val left = physiqueDao.all().filter { it.epochDay >= since && READ !in it.scores && it.epochDay in shots }.sortedByDescending { it.epochDay }
        for (read in left.take(MOST)) {
            val photo = withContext(Dispatchers.IO) { shots.getValue(read.epochDay).photoId?.let { photos.load(it) } } ?: continue
            val marks = try {
                marks(photo)
            } finally {
                photo.recycle()
            }
            // The day may have been scanned again or deleted while its photo was being read.
            val now = physiqueDao.on(read.epochDay)?.takeIf { it.scores == read.scores } ?: continue
            physiqueDao.upsert(now.copy(scores = now.scores + "," + encode(marks)))
        }
    }

    /**
     * @param today a scan that is on screen and not saved yet; it stands in for a saved one of the same day
     */
    suspend fun progress(today: ScanPoint? = null): ProgressReport? {
        runCatching { catchUpNow() }
        val teen = coach.isTeen()
        val saved = physiqueDao.all().filter { coach.comparable(it) && it.epochDay != today?.day }.map { point(it) }
        val points = saved + listOfNotNull(today)
        val last = points.maxOfOrNull { it.day } ?: return null
        val first = points.filter { it.day >= last - WINDOW }.minOf { it.day }
        val rows = workoutDao.since(first)
        val groups = rows.mapNotNull { r -> runCatching { com.squeeze.core.program.MuscleGroup.valueOf(r.muscleGroup) }.getOrNull()?.let { r.exerciseName to it } }.toMap()
        return withContext(Dispatchers.Default) {
            val log = MuscleProgress.training(rows.map { DatedSet(it.epochDay, it.exerciseName, LoggedSet(it.weightKg, it.reps, it.rir)) }, groups, first, last)
            MuscleProgress.report(points, log, sayFat = !teen)
        }
    }

    /** One saved scan. Sizes count only where the photo showed the muscle and not a sleeve over it. */
    private fun point(read: PhysiqueReadEntity): ScanPoint {
        val values = read.scores.split(",").mapNotNull { p -> p.split("=").takeIf { it.size == 2 }?.let { (k, v) -> v.toDoubleOrNull()?.let { k to it } } }.toMap()
        val looks = MuscleGroup.entries.mapNotNull { g -> values[g.name]?.let { g to it } }.toMap()
        val sizes = BodySizes(values[ARM], values[SHOULDERS], values[WAIST], values[THIGH])
        return ScanPoint(read.epochDay, looks, seen(sizes, looks.keys), values[FAT])
    }

    private fun encode(m: ScanMarks): String = (
        listOf(ARM to m.sizes?.arm, SHOULDERS to m.sizes?.shoulders, WAIST to m.sizes?.waist, THIGH to m.sizes?.thigh, FAT to m.fat)
            .mapNotNull { (k, v) -> v?.takeIf { it.isFinite() }?.let { "$k=$it" } } + READ
        ).joinToString(",")

    companion object {
        private const val WINDOW = 200L

        /** Old photos read in one go; the rest follow next time. */
        private const val MOST = 6

        /** Marks a scan as read. A change in how photos are read moves the number, and all are read again. */
        private const val READ_BY = 1
        private const val MARKS = "MARKS"
        private const val READ = "$MARKS=$READ_BY"
        private const val ARM = "SIZE_ARM"
        private const val SHOULDERS = "SIZE_SHOULDERS"
        private const val WAIST = "SIZE_WAIST"
        private const val THIGH = "SIZE_THIGH"
        private const val FAT = "FAT"

        /** [sizes] of the parts that were bare enough to be judged. */
        fun seen(sizes: BodySizes?, bare: Set<MuscleGroup>): BodySizes? = sizes?.let {
            BodySizes(
                arm = it.arm.takeIf { MuscleGroup.ARMS in bare },
                shoulders = it.shoulders.takeIf { MuscleGroup.SHOULDERS in bare },
                waist = it.waist.takeIf { MuscleGroup.ABS in bare },
                thigh = it.thigh.takeIf { MuscleGroup.LEGS in bare },
            )
        }
    }
}
