package ru.besuglovs.fitness.data

import androidx.room.Embedded
import androidx.room.Relation

data class ExerciseWithSets(
    val exerciseId: Long,
    val sets: List<SetEntry>
)

data class PlanExerciseWithExercise(
    @Embedded val planExercise: PlanExercise,
    @Relation(
        parentColumn = "exerciseId",
        entityColumn = "id",
        entity = Exercise::class
    )
    val exercise: List<Exercise>,
    @Relation(
        parentColumn = "id",
        entityColumn = "planExerciseId",
        entity = PlanSet::class
    )
    val setsPlan: List<PlanSet>
) {
    val exerciseName: String get() = exercise.firstOrNull()?.name ?: "?"
    val muscleGroup: String get() = exercise.firstOrNull()?.muscleGroup ?: ""

    /** Плановые подходы; для старых планов без plan_sets — из резервных sets/reps/weightKg. */
    val plannedSets: List<PlanSet>
        get() = setsPlan.sortedBy { it.setNumber }.ifEmpty {
            (1..planExercise.sets.coerceAtLeast(1)).map { number ->
                PlanSet(
                    planExerciseId = planExercise.id,
                    setNumber = number,
                    reps = planExercise.reps,
                    weightKg = planExercise.weightKg
                )
            }
        }

    val setsCount: Int get() = plannedSets.size
}

data class PlanWithExercises(
    @Embedded val plan: WorkoutPlan,
    @Relation(
        parentColumn = "id",
        entityColumn = "planId",
        entity = PlanExercise::class
    )
    val exercises: List<PlanExerciseWithExercise>
) {
    val totalSets: Int get() = exercises.sumOf { it.setsCount }
    val orderedExercises: List<PlanExerciseWithExercise>
        get() = exercises.sortedBy { it.planExercise.orderIndex }
}

data class WorkoutWithDetails(
    @Embedded val workout: Workout,
    @Relation(
        parentColumn = "id",
        entityColumn = "workoutId",
        entity = WorkoutExercise::class
    )
    val exercises: List<WorkoutExerciseWithExercise>
)

data class WorkoutExerciseWithExercise(
    @Embedded val workoutExercise: WorkoutExercise,
    @Relation(
        parentColumn = "exerciseId",
        entityColumn = "id",
        entity = Exercise::class
    )
    val exercise: List<Exercise>,
    @Relation(
        parentColumn = "id",
        entityColumn = "workoutExerciseId"
    )
    val sets: List<SetEntry>
) {
    val exerciseName: String get() = exercise.firstOrNull()?.name ?: "?"
    val muscleGroup: String get() = exercise.firstOrNull()?.muscleGroup ?: ""
}

data class ProgressPoint(
    val workoutStart: Long,
    val maxWeight: Double?,
    val maxReps: Int?,
    val volume: Double?
)

data class WorkoutSummary(
    val id: Long,
    val startTime: Long,
    val endTime: Long?,
    val isCircuit: Boolean = false,
    val isWalk: Boolean = false,
    val isGuided: Boolean = false,
    val exerciseCount: Int,
    val setCount: Int,
    val volume: Double?
)
