package ru.besuglovs.fitness.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.besuglovs.fitness.FitnessApp
import ru.besuglovs.fitness.data.FitnessRepository
import ru.besuglovs.fitness.data.GuidedPlanExercise
import ru.besuglovs.fitness.data.GuidedSetPlan
import ru.besuglovs.fitness.data.GuidedSessionState
import ru.besuglovs.fitness.data.PlanWithExercises
import ru.besuglovs.fitness.data.Workout
import ru.besuglovs.fitness.data.encodeGuidedSession
import ru.besuglovs.fitness.util.weightLabel

class PlanListViewModel(app: Application) : AndroidViewModel(app) {

    private val fitnessApp = getApplication<FitnessApp>()
    private val repository: FitnessRepository = fitnessApp.repository

    val plans = repository.plans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<PlanWithExercises>())

    val unfinished = repository.unfinishedWorkout()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null as Workout?)

    private val _startedWorkoutId = MutableStateFlow<Long?>(null)
    val startedWorkoutId: StateFlow<Long?> = _startedWorkoutId.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var starting = false

    fun startPlan(plan: PlanWithExercises) {
        if (starting) return
        val exercises = plan.orderedExercises.map {
            val planned = it.plannedSets
            GuidedPlanExercise(
                exerciseId = it.planExercise.exerciseId,
                name = it.exerciseName,
                muscleGroup = it.muscleGroup,
                sets = planned.size,
                reps = planned.first().reps,
                weightKg = planned.first().weightKg,
                groupIndex = it.planExercise.groupIndex,
                setPlans = planned.map { set ->
                    GuidedSetPlan(weightKg = set.weightKg, reps = set.reps)
                }
            )
        }
        if (exercises.isEmpty()) {
            _error.value = "В плане нет упражнений"
            return
        }
        starting = true
        viewModelScope.launch {
            try {
                val first = exercises.first()
                val state = GuidedSessionState(
                    planName = plan.plan.name,
                    restLimitSeconds = plan.plan.restSeconds.coerceIn(10, 600),
                    exercises = exercises,
                    exerciseIndex = 0,
                    setIndex = 0,
                    phase = GuidedPhase.READY.name,
                    workElapsed = 0L,
                    restElapsed = 0L,
                    weightText = weightLabel(first.weightKg),
                    repsText = first.reps.toString(),
                    workStartedAt = 0L,
                    completed = emptyList(),
                    stepIndex = 0
                )
                val workoutId = repository.createWorkout(isGuided = true)
                repository.saveSession(
                    workoutId = workoutId,
                    sessionJson = encodeGuidedSession(state),
                    isCircuit = false,
                    isGuided = true
                )
                _startedWorkoutId.value = workoutId
            } catch (e: Exception) {
                _error.value = "Не удалось начать тренировку: ${e.message}"
            } finally {
                starting = false
            }
        }
    }

    fun onStartedHandled() {
        _startedWorkoutId.value = null
    }

    fun clearError() {
        _error.value = null
    }
}
