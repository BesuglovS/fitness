package ru.besuglovs.fitness.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PlanDao {

    @Transaction
    @Query("SELECT * FROM workout_plans ORDER BY createdAt DESC")
    abstract fun getAll(): Flow<List<PlanWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_plans ORDER BY createdAt DESC")
    abstract suspend fun getAllOnce(): List<PlanWithExercises>

    @Transaction
    @Query("SELECT * FROM workout_plans WHERE id = :id")
    abstract suspend fun getOnce(id: Long): PlanWithExercises?

    @Insert
    abstract suspend fun insertPlan(plan: WorkoutPlan): Long

    @Query("UPDATE workout_plans SET name = :name, restSeconds = :restSeconds WHERE id = :planId")
    abstract suspend fun updatePlan(planId: Long, name: String, restSeconds: Int)

    @Query("DELETE FROM workout_plans WHERE id = :id")
    abstract suspend fun deletePlan(id: Long)

    @Query("DELETE FROM plan_exercises WHERE planId = :planId")
    abstract suspend fun deleteExercises(planId: Long)

    @Insert
    abstract suspend fun insertExercise(item: PlanExercise): Long

    @Insert
    abstract suspend fun insertSets(items: List<PlanSet>)

    @Transaction
    open suspend fun replaceExercises(planId: Long, items: List<PlanExerciseInput>) {
        deleteExercises(planId)
        items.forEach { input ->
            val sets = input.sets.ifEmpty { listOf(PlanSetInput(reps = 1, weightKg = 0.0)) }
            val first = sets.first()
            val exerciseId = insertExercise(
                PlanExercise(
                    planId = planId,
                    exerciseId = input.exerciseId,
                    orderIndex = input.orderIndex,
                    groupIndex = input.groupIndex,
                    sets = sets.size,
                    reps = first.reps,
                    weightKg = first.weightKg
                )
            )
            insertSets(
                sets.mapIndexed { index, set ->
                    PlanSet(
                        planExerciseId = exerciseId,
                        setNumber = index + 1,
                        reps = set.reps,
                        weightKg = set.weightKg
                    )
                }
            )
        }
    }
}
