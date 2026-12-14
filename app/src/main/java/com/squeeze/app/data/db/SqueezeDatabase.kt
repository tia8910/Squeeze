package com.squeeze.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.squeeze.app.data.crypto.DatabaseKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        MeasurementEntity::class,
        LoggedSetEntity::class,
        MesocycleEntity::class,
        ProfileEntity::class,
        DefinitionLabelEntity::class,
        PhysiqueReadEntity::class,
        ActivitySessionEntity::class,
        MealLogEntity::class,
        PhysiqueCheckEntity::class,
        HealthLinkEntity::class,
    ],
    version = 15,
    exportSchema = true,
)
abstract class SqueezeDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun mesocycleDao(): MesocycleDao
    abstract fun profileDao(): ProfileDao
    abstract fun definitionLabelDao(): DefinitionLabelDao
    abstract fun physiqueDao(): PhysiqueDao
    abstract fun activityDao(): ActivityDao
    abstract fun mealLogDao(): MealLogDao
    abstract fun physiqueCheckDao(): PhysiqueCheckDao
    abstract fun healthLinkDao(): HealthLinkDao
}

/**
 * Builds the database on top of SQLCipher.
 *
 * Whole-file encryption is used rather than per-column encryption because the metadata is
 * as revealing as the values: knowing that someone measured their waist every morning for
 * six months says a lot even without the numbers. Encrypting the file leaves nothing
 * legible on disk if the device is compromised or the storage is recovered.
 */
object SqueezeDatabaseFactory {

    private const val DATABASE_NAME = "squeeze.db"

    /**
     * Adds the scan photograph reference.
     *
     * Written out rather than relying on destructive fallback. This app's entire value is an
     * accumulated history with no cloud copy to restore from, so a schema change that wipes
     * it is not a migration failure — it is the worst thing the app could do to someone.
     * Existing rows get NULL, which is exactly right: those scans never kept a photograph.
     */
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN photoId TEXT")
        }
    }

    /**
     * Adds the dated body-fat goal.
     *
     * Both columns are nullable and start NULL, which says the right thing about existing
     * users: they have no goal, rather than a goal of zero by a deadline of the epoch.
     */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profile ADD COLUMN targetBodyFatPercent REAL")
            db.execSQL("ALTER TABLE profile ADD COLUMN targetEpochDay INTEGER")
        }
    }

    /**
     * Adds the visual appearance match.
     *
     * NULL on existing rows, which is correct rather than merely convenient: those
     * measurements were taken before the question was ever asked, and inventing an answer
     * would put a fabricated estimate into the fusion for every historical entry.
     */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN visualBodyFatPercent REAL")
        }
    }

    /** Adds the scale-free silhouette estimate. NULL means the scan predates it. */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN shapeBodyFatPercent REAL")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN abdominalBodyFatPercent REAL")
        }
    }

    /**
     * Adds the shape figure's interval.
     *
     * NULL on existing rows, and that is the honest value rather than a convenient one: those
     * scans genuinely did not record how wide their reading was. What they cannot say is
     * whether the figure was a measurement or a bound, so the repository infers it from the
     * value instead — see PlateauPrior.isBounded.
     */
    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN shapeStandardErrorPercent REAL")
        }
    }

    /**
     * Adds the target bodyweight.
     *
     * NULL on existing rows, which is right: a goal set before this column existed was a body
     * fat goal, and inventing a weight for it would put a target the user never chose into
     * every progress verdict.
     */
    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profile ADD COLUMN targetWeightKg REAL")
        }
    }

    /**
     * Adds the definition-label corpus.
     *
     * A new table rather than columns on `measurements`, because a label is about a
     * photograph and not about a measurement session — the same photograph can be judged
     * again later, and a scan can exist with no photograph to judge.
     */
    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS definition_labels (
                    photoHash TEXT NOT NULL,
                    region TEXT NOT NULL,
                    capturedEpochDay INTEGER NOT NULL,
                    visible INTEGER NOT NULL,
                    unusable INTEGER NOT NULL,
                    labelledEpochDay INTEGER NOT NULL,
                    PRIMARY KEY (photoHash, region)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_definition_labels_photoHash " +
                    "ON definition_labels (photoHash)",
            )
        }
    }

    /** Training days on the profile, and the AI physique reads that feed training and nutrition. */
    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profile ADD COLUMN trainingDaysPerWeek INTEGER")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS physique_reads (" +
                    "epochDay INTEGER NOT NULL, goal TEXT NOT NULL, scores TEXT NOT NULL, " +
                    "PRIMARY KEY(epochDay))",
            )
        }
    }

    /** Chosen sports and favourite foods on the profile, and a log for every sport. */
    private val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profile ADD COLUMN disciplines TEXT")
            db.execSQL("ALTER TABLE profile ADD COLUMN favouriteFoods TEXT")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS activity_sessions (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, epochDay INTEGER NOT NULL, " +
                    "sport TEXT NOT NULL, title TEXT NOT NULL, minutes INTEGER NOT NULL, " +
                    "intensity TEXT NOT NULL, distanceKm REAL, netKcal INTEGER NOT NULL)",
            )
        }
    }

    /** The user's usual training time, which times the meals around the session. */
    private val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profile ADD COLUMN trainingTime TEXT")
        }
    }

    /** Meals ticked as eaten in Fuel. A new table, so nothing existing is touched. */
    private val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS meal_logs (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, epochDay INTEGER NOT NULL, " +
                    "mealName TEXT NOT NULL, calories INTEGER NOT NULL, proteinG INTEGER NOT NULL, " +
                    "carbsG INTEGER NOT NULL, fatG INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_meal_logs_epochDay ON meal_logs (epochDay)")
        }
    }

    /** Physique check photos. A new table, so nothing existing is touched. */
    private val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS physique_checks (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, epochDay INTEGER NOT NULL, " +
                    "pose TEXT NOT NULL, photoId TEXT NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_physique_checks_epochDay ON physique_checks (epochDay)")
        }
    }

    /** Health Connect: the scale's own body fat on a measurement, and the sync ledger. */
    private val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE measurements ADD COLUMN scaleBodyFatPercent REAL")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `health_links` (" +
                    "`key` TEXT NOT NULL, `kind` TEXT NOT NULL, `localId` INTEGER NOT NULL, `hash` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`key`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_health_links_kind` ON `health_links` (`kind`)")
        }
    }

    fun create(context: Context, keyManager: DatabaseKeyManager): SqueezeDatabase {
        System.loadLibrary("sqlcipher")

        val passphrase = keyManager.getOrCreatePassphrase()
        // The array is handed to SQLCipher by reference and read again every time the pool
        // opens a connection (Room opens several in WAL mode), so it must stay intact for
        // the life of the database. Zeroing it here is what used to key every install with
        // 32 zero bytes.
        val key = DatabaseRekey.keyToOpen(context, context.getDatabasePath(DATABASE_NAME), passphrase)
        return Room.databaseBuilder(context, SqueezeDatabase::class.java, DATABASE_NAME)
            .openHelperFactory(SupportOpenHelperFactory(key))
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
            )
            // No fallbackToDestructiveMigration: silently wiping a user's measurement
            // history on a schema change would destroy the one thing this app exists to
            // accumulate. Every schema change must ship a real migration.
            .build()
    }
}
