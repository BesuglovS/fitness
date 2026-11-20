package ru.besuglovs.fitness.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Шаблон тренировки: набор упражнений с плановыми подходами, повторами и весом. */
@Entity(tableName = "workout_plans")
data class WorkoutPlan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Целевой отдых между подходами/парами, секунд. */
    val restSeconds: Int = 90,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "plan_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlan::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("planId")]
)
data class PlanExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val exerciseId: Long,
    val orderIndex: Int,
    /** 0 — обычное упражнение; одинаковый номер > 0 объединяет упражнения в суперсет. */
    val groupIndex: Int = 0,
    /** Резервные значения для старых планов без plan_sets. */
    val sets: Int,
    val reps: Int,
    val weightKg: Double
)

/** Плановые параметры одного подхода: у подходов может быть разный вес и число повторов. */
@Entity(
    tableName = "plan_sets",
    foreignKeys = [
        ForeignKey(
            entity = PlanExercise::class,
            parentColumns = ["id"],
            childColumns = ["planExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("planExerciseId")]
)
data class PlanSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planExerciseId: Long,
    val setNumber: Int,
    val reps: Int,
    val weightKg: Double
)

data class PlanSetInput(
    val reps: Int,
    val weightKg: Double
)

data class PlanExerciseInput(
    val exerciseId: Long,
    val orderIndex: Int,
    val groupIndex: Int = 0,
    val sets: List<PlanSetInput>
)
