package ru.besuglovs.fitness.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.besuglovs.fitness.FitnessApp
import ru.besuglovs.fitness.data.Exercise
import ru.besuglovs.fitness.data.FitnessRepository
import ru.besuglovs.fitness.data.PlanExerciseInput
import ru.besuglovs.fitness.data.PlanSetInput
import ru.besuglovs.fitness.util.weightLabel

data class PlanSetDraft(
    val weightText: String,
    val repsText: String
)

data class PlanItemDraft(
    val exerciseId: Long,
    val name: String,
    val muscleGroup: String,
    val groupIndex: Int,
    val sets: List<PlanSetDraft>
)

class PlanEditViewModel(
    app: Application,
    private val planId: Long
) : AndroidViewModel(app) {

    private val repository: FitnessRepository = getApplication<FitnessApp>().repository

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _restText = MutableStateFlow("90")
    val restText: StateFlow<String> = _restText.asStateFlow()

    private val _items = MutableStateFlow<List<PlanItemDraft>>(emptyList())
    val items: StateFlow<List<PlanItemDraft>> = _items.asStateFlow()

    private val _allExercises = MutableStateFlow<List<Exercise>>(emptyList())
    val allExercises: StateFlow<List<Exercise>> = _allExercises.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val isExisting: Boolean get() = planId > 0

    init {
        viewModelScope.launch {
            repository.exercises().collect { _allExercises.value = it }
        }
        viewModelScope.launch {
            if (planId > 0) {
                repository.getPlanOnce(planId)?.let { plan ->
                    _name.value = plan.plan.name
                    _restText.value = plan.plan.restSeconds.toString()
                    _items.value = plan.orderedExercises.map { item ->
                        PlanItemDraft(
                            exerciseId = item.planExercise.exerciseId,
                            name = item.exerciseName,
                            muscleGroup = item.muscleGroup,
                            groupIndex = item.planExercise.groupIndex,
                            sets = item.plannedSets.map { set ->
                                PlanSetDraft(
                                    weightText = weightLabel(set.weightKg),
                                    repsText = set.reps.toString()
                                )
                            }
                        )
                    }
                }
            }
            _loaded.value = true
        }
    }

    fun updateName(value: String) {
        _name.value = value
    }

    fun updateRest(value: String) {
        _restText.value = value.filter(Char::isDigit).take(4)
    }

    fun updateGroup(exerciseId: Long, value: String) {
        val number = value.filter(Char::isDigit).take(2).toIntOrNull() ?: 0
        _items.value = _items.value.map {
            if (it.exerciseId == exerciseId) it.copy(groupIndex = number) else it
        }
    }

    fun addExercise(exercise: Exercise) {
        if (_items.value.any { it.exerciseId == exercise.id }) return
        _items.value = _items.value + PlanItemDraft(
            exerciseId = exercise.id,
            name = exercise.name,
            muscleGroup = exercise.muscleGroup,
            groupIndex = 0,
            sets = List(3) { PlanSetDraft(weightText = "0", repsText = "12") }
        )
    }

    fun removeExercise(exerciseId: Long) {
        _items.value = _items.value.filterNot { it.exerciseId == exerciseId }
    }

    fun addSet(exerciseId: Long) {
        _items.value = _items.value.map { item ->
            if (item.exerciseId != exerciseId) {
                item
            } else {
                val last = item.sets.lastOrNull() ?: PlanSetDraft("0", "12")
                item.copy(sets = item.sets + last)
            }
        }
    }

    fun removeSet(exerciseId: Long, setIndex: Int) {
        _items.value = _items.value.map { item ->
            if (item.exerciseId != exerciseId || item.sets.size <= 1) {
                item
            } else {
                item.copy(sets = item.sets.filterIndexed { index, _ -> index != setIndex })
            }
        }
    }

    fun updateSetWeight(exerciseId: Long, setIndex: Int, value: String) {
        val filtered = value.filter { it.isDigit() || it == ',' || it == '.' }.take(6)
        updateSet(exerciseId, setIndex) { it.copy(weightText = filtered) }
    }

    fun updateSetReps(exerciseId: Long, setIndex: Int, value: String) {
        val filtered = value.filter(Char::isDigit).take(3)
        updateSet(exerciseId, setIndex) { it.copy(repsText = filtered) }
    }

    private fun updateSet(exerciseId: Long, setIndex: Int, transform: (PlanSetDraft) -> PlanSetDraft) {
        _items.value = _items.value.map { item ->
            if (item.exerciseId != exerciseId) {
                item
            } else {
                item.copy(
                    sets = item.sets.mapIndexed { index, set ->
                        if (index == setIndex) transform(set) else set
                    }
                )
            }
        }
    }

    fun canSave(): Boolean =
        _name.value.isNotBlank() && _items.value.isNotEmpty()

    fun save() {
        if (!canSave()) return
        val inputs = _items.value.mapIndexed { index, item ->
            PlanExerciseInput(
                exerciseId = item.exerciseId,
                orderIndex = index,
                groupIndex = item.groupIndex,
                sets = item.sets.map { set ->
                    PlanSetInput(
                        reps = set.repsText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        weightKg = set.weightText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    )
                }
            )
        }
        viewModelScope.launch {
            repository.savePlan(
                planId = planId.takeIf { it > 0 },
                name = _name.value.trim(),
                restSeconds = _restText.value.toIntOrNull()?.coerceIn(10, 600) ?: 90,
                items = inputs
            )
            _saved.value = true
        }
    }

    fun delete() {
        if (planId <= 0) return
        viewModelScope.launch {
            repository.deletePlan(planId)
            _deleted.value = true
        }
    }
}
