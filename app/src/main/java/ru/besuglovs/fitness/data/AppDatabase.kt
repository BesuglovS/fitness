package ru.besuglovs.fitness.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Exercise::class,
        Workout::class,
        WorkoutExercise::class,
        SetEntry::class,
        HeartRateSample::class,
        WorkoutPlan::class,
        PlanExercise::class,
        PlanSet::class
    ],
    version = 13,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun statsDao(): StatsDao
    abstract fun heartRateDao(): HeartRateDao
    abstract fun planDao(): PlanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `set_entries_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`workoutExerciseId` INTEGER NOT NULL, " +
                        "`setNumber` INTEGER NOT NULL, " +
                        "`weightKg` REAL, " +
                        "`reps` INTEGER, " +
                        "`restSeconds` INTEGER, " +
                        "`doneAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`workoutExerciseId`) REFERENCES `workout_exercises`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO `set_entries_new` (`id`, `workoutExerciseId`, `setNumber`, " +
                        "`weightKg`, `reps`, `restSeconds`, `doneAt`) " +
                        "SELECT `id`, `workoutExerciseId`, `setNumber`, `weightKg`, `reps`, " +
                        "`restSeconds`, `doneAt` FROM `set_entries`"
                )
                db.execSQL("DROP TABLE `set_entries`")
                db.execSQL("ALTER TABLE `set_entries_new` RENAME TO `set_entries`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_set_entries_workoutExerciseId` " +
                        "ON `set_entries`(`workoutExerciseId`)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `workouts` ADD COLUMN `isCircuit` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `set_entries` ADD COLUMN `durationSeconds` INTEGER"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workouts` ADD COLUMN `sessionJson` TEXT")
                db.execSQL("ALTER TABLE `workouts` ADD COLUMN `pausedAt` INTEGER")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `heart_rate_samples` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`workoutId` INTEGER NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`bpm` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`workoutId`) REFERENCES `workouts`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_heart_rate_samples_workoutId` " +
                        "ON `heart_rate_samples`(`workoutId`)"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `set_entries` ADD COLUMN `setStartTime` INTEGER")
                db.execSQL("ALTER TABLE `set_entries` ADD COLUMN `avgHeartRate` INTEGER")
                db.execSQL("ALTER TABLE `set_entries` ADD COLUMN `maxHeartRate` INTEGER")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `workouts` ADD COLUMN `isWalk` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `workout_plans` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_exercises` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`planId` INTEGER NOT NULL, " +
                        "`exerciseId` INTEGER NOT NULL, " +
                        "`orderIndex` INTEGER NOT NULL, " +
                        "`sets` INTEGER NOT NULL, " +
                        "`reps` INTEGER NOT NULL, " +
                        "`weightKg` REAL NOT NULL, " +
                        "FOREIGN KEY(`planId`) REFERENCES `workout_plans`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plan_exercises_planId` " +
                        "ON `plan_exercises`(`planId`)"
                )
                db.execSQL(
                    "ALTER TABLE `workouts` ADD COLUMN `isGuided` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_sets` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`planExerciseId` INTEGER NOT NULL, " +
                        "`setNumber` INTEGER NOT NULL, " +
                        "`reps` INTEGER NOT NULL, " +
                        "`weightKg` REAL NOT NULL, " +
                        "FOREIGN KEY(`planExerciseId`) REFERENCES `plan_exercises`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_plan_sets_planExerciseId` " +
                        "ON `plan_sets`(`planExerciseId`)"
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `workout_plans` ADD COLUMN `restSeconds` INTEGER NOT NULL DEFAULT 90"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `plan_exercises` ADD COLUMN `groupIndex` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fitness.db"
                )
                    .addMigrations(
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
                        MIGRATION_12_13
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
