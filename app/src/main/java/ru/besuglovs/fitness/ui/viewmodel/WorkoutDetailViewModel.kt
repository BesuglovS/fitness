package ru.besuglovs.fitness.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.besuglovs.fitness.FitnessApp
import ru.besuglovs.fitness.data.FitnessRepository
import ru.besuglovs.fitness.data.HeartRateSample
import ru.besuglovs.fitness.data.SetEntry
import ru.besuglovs.fitness.ui.components.AnchorOverride
import ru.besuglovs.fitness.ui.components.recomputeSetBoundaries

class WorkoutDetailViewModel(
    app: FitnessApp,
    private val repository: FitnessRepository,
    private val workoutId: Long
) : ViewModel() {

    val details = repository.workoutDetails(workoutId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val heartRateSamples: kotlinx.coroutines.flow.StateFlow<List<HeartRateSample>> =
        repository.heartRateSamples(workoutId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateSetValues(setId: Long, weightKg: Double?, reps: Int?) {
        viewModelScope.launch {
            repository.updateSetValues(setId, weightKg, reps)
        }
    }

    fun applySetBoundaryEdits(
        overrides: List<AnchorOverride>,
        orderedSets: List<SetEntry>,
        samples: List<HeartRateSample>
    ) {
        viewModelScope.launch {
            val updated = recomputeSetBoundaries(orderedSets, overrides, samples)
            updated.forEachIndexed { i, set ->
                val original = orderedSets.getOrNull(i)
                if (original == null || set != original) {
                    repository.updateSetBoundaries(set)
                }
            }
        }
    }

    fun updateWorkoutNotes(notes: String) {
        viewModelScope.launch {
            repository.updateWorkoutNotes(workoutId, notes)
        }
    }
}
