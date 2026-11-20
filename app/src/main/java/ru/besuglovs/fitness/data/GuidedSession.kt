package ru.besuglovs.fitness.data

/** Снимок плана на момент старта: дальнейшие правки шаблона не влияют на идущую тренировку. */
data class GuidedSetPlan(
    val weightKg: Double,
    val reps: Int
)

data class GuidedPlanExercise(
    val exerciseId: Long,
    val name: String,
    val muscleGroup: String,
    val sets: Int,
    val reps: Int,
    val weightKg: Double,
    val groupIndex: Int = 0,
    val setPlans: List<GuidedSetPlan> = emptyList()
) {
    /** Плановые подходы; для старых сессий без setPlans — одинаковые sets/reps/weightKg. */
    val plannedSets: List<GuidedSetPlan>
        get() = setPlans.ifEmpty {
            List(sets.coerceAtLeast(1)) { GuidedSetPlan(weightKg = weightKg, reps = reps) }
        }
}

data class GuidedRecordedSet(
    val exerciseId: Long,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val durationSeconds: Int,
    val restSeconds: Int?,
    val doneAt: Long?,
    val startTime: Long?,
    val avgHeartRate: Int?,
    val maxHeartRate: Int?
)

data class GuidedSessionState(
    val planName: String,
    val restLimitSeconds: Int,
    val exercises: List<GuidedPlanExercise>,
    val exerciseIndex: Int,
    val setIndex: Int,
    /** READY | WORK | REST */
    val phase: String,
    val workElapsed: Long,
    val restElapsed: Long,
    val weightText: String,
    val repsText: String,
    val workStartedAt: Long,
    val completed: List<GuidedRecordedSet>,
    /** Индекс шага в плоской последовательности (суперсеты чередуют упражнения). */
    val stepIndex: Int = -1
)
