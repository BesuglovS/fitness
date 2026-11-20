package ru.besuglovs.fitness.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.besuglovs.fitness.FitnessApp
import ru.besuglovs.fitness.ble.HeartRateSensor
import ru.besuglovs.fitness.ble.HeartRateStatus
import ru.besuglovs.fitness.ble.ScannedDevice
import ru.besuglovs.fitness.data.ExerciseWithSets
import ru.besuglovs.fitness.data.FitnessRepository
import ru.besuglovs.fitness.data.GuidedPlanExercise
import ru.besuglovs.fitness.data.GuidedRecordedSet
import ru.besuglovs.fitness.data.GuidedSessionState
import ru.besuglovs.fitness.data.HeartRateSample
import ru.besuglovs.fitness.data.SetEntry
import ru.besuglovs.fitness.data.decodeGuidedSession
import ru.besuglovs.fitness.data.encodeGuidedSession
import ru.besuglovs.fitness.util.weightLabel

enum class GuidedPhase { READY, WORK, REST }

class GuidedWorkoutViewModel(
    app: Application,
    private val workoutId: Long
) : AndroidViewModel(app) {

    private val fitnessApp = getApplication<FitnessApp>()
    private val repository: FitnessRepository = fitnessApp.repository

    var restLimitSeconds = fitnessApp.settings.defaultRestSeconds
        private set

    private val _planName = MutableStateFlow("Тренировка по плану")
    val planName: StateFlow<String> = _planName.asStateFlow()

    private val _exercises = MutableStateFlow<List<GuidedPlanExercise>>(emptyList())
    val exercises: StateFlow<List<GuidedPlanExercise>> = _exercises.asStateFlow()

    private val _exerciseIndex = MutableStateFlow(0)
    val exerciseIndex: StateFlow<Int> = _exerciseIndex.asStateFlow()

    private val _setIndex = MutableStateFlow(0)
    val setIndex: StateFlow<Int> = _setIndex.asStateFlow()

    private val _stepIndex = MutableStateFlow(0)

    private data class GuidedStep(val exerciseIndex: Int, val setIndex: Int)

    private var steps: List<GuidedStep> = emptyList()

    private val _phase = MutableStateFlow(GuidedPhase.READY)
    val phase: StateFlow<GuidedPhase> = _phase.asStateFlow()

    private val _workElapsed = MutableStateFlow(0L)
    val workElapsed: StateFlow<Long> = _workElapsed.asStateFlow()

    private val _restElapsed = MutableStateFlow(0L)
    val restElapsed: StateFlow<Long> = _restElapsed.asStateFlow()

    private val _workPaused = MutableStateFlow(false)
    val workPaused: StateFlow<Boolean> = _workPaused.asStateFlow()

    private val _pauseElapsed = MutableStateFlow(0L)
    val pauseElapsed: StateFlow<Long> = _pauseElapsed.asStateFlow()

    private val _weightText = MutableStateFlow("")
    val weightText: StateFlow<String> = _weightText.asStateFlow()

    private val _repsText = MutableStateFlow("")
    val repsText: StateFlow<String> = _repsText.asStateFlow()

    private val _completed = MutableStateFlow<List<GuidedRecordedSet>>(emptyList())
    val completed: StateFlow<List<GuidedRecordedSet>> = _completed.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    private val _exited = MutableStateFlow(false)
    val exited: StateFlow<Boolean> = _exited.asStateFlow()

    private val heartRateSensor = HeartRateSensor(getApplication())

    private val _heartRateBpm = MutableStateFlow<Int?>(null)
    val heartRateBpm: StateFlow<Int?> = _heartRateBpm.asStateFlow()

    private val _heartRateStatus = MutableStateFlow(HeartRateStatus.DISCONNECTED)
    val heartRateStatus: StateFlow<HeartRateStatus> = _heartRateStatus.asStateFlow()

    private val _heartRateDeviceName = MutableStateFlow<String?>(null)
    val heartRateDeviceName: StateFlow<String?> = _heartRateDeviceName.asStateFlow()

    private val _heartRateRecorded = MutableStateFlow(0)
    val heartRateRecorded: StateFlow<Int> = _heartRateRecorded.asStateFlow()

    private val _heartRateDevices = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val heartRateDevices: StateFlow<List<ScannedDevice>> = _heartRateDevices.asStateFlow()

    private val hrSampleList = mutableListOf<HeartRateSample>()
    private var heartRateSavedCount = 0
    private val hrLoaded = CompletableDeferred<Unit>()

    private val completedSets = mutableListOf<GuidedRecordedSet>()

    private var workJob: Job? = null
    private var restJob: Job? = null
    private var workRunningSeconds = 0L
    private var setStartTime = 0L

    init {
        viewModelScope.launch {
            heartRateSensor.bpm.collect { _heartRateBpm.value = it }
        }
        viewModelScope.launch {
            heartRateSensor.status.collect { _heartRateStatus.value = it }
        }
        viewModelScope.launch {
            heartRateSensor.deviceName.collect { _heartRateDeviceName.value = it }
        }
        viewModelScope.launch {
            heartRateSensor.discoveredDevices.collect { _heartRateDevices.value = it }
        }
        viewModelScope.launch {
            heartRateSensor.readings.collect { bpm ->
                hrLoaded.await()
                hrSampleList.add(
                    HeartRateSample(
                        workoutId = workoutId,
                        timestamp = System.currentTimeMillis(),
                        bpm = bpm
                    )
                )
                _heartRateRecorded.value = hrSampleList.size
            }
        }
        viewModelScope.launch {
            try {
                hrSampleList.addAll(repository.heartRateSamplesOnce(workoutId))
                heartRateSavedCount = hrSampleList.size
                _heartRateRecorded.value = hrSampleList.size
            } finally {
                hrLoaded.complete(Unit)
            }
        }
        viewModelScope.launch {
            val workout = repository.getWorkoutOnce(workoutId)
            val state = decodeGuidedSession(workout?.sessionJson)
            if (state == null) {
                _error.value = "Не удалось загрузить план тренировки"
                _loaded.value = true
                return@launch
            }
            restLimitSeconds = state.restLimitSeconds
            _planName.value = state.planName
            _exercises.value = state.exercises
            steps = buildSteps(state.exercises)
            val restoredStep = if (state.stepIndex in steps.indices) {
                state.stepIndex
            } else {
                steps.indexOfFirst {
                    it.exerciseIndex == state.exerciseIndex && it.setIndex == state.setIndex
                }.takeIf { it >= 0 } ?: 0
            }
            _stepIndex.value = restoredStep
            steps.getOrNull(restoredStep)?.let {
                _exerciseIndex.value = it.exerciseIndex
                _setIndex.value = it.setIndex
            }
            _phase.value = runCatching { GuidedPhase.valueOf(state.phase) }
                .getOrDefault(GuidedPhase.READY)
            _workElapsed.value = state.workElapsed
            _restElapsed.value = state.restElapsed
            setStartTime = state.workStartedAt
            _weightText.value = state.weightText.ifBlank {
                weightLabel(plannedWeight())
            }
            _repsText.value = state.repsText.ifBlank { plannedReps().toString() }
            completedSets.clear()
            completedSets.addAll(state.completed)
            _completed.value = completedSets.toList()
            _loaded.value = true
            startTimerForPhase()
        }
    }

    fun connectHeartRate() {
        viewModelScope.launch { heartRateSensor.connect() }
    }

    fun disconnectHeartRate() {
        heartRateSensor.disconnect()
    }

    fun selectHeartRateDevice(device: ScannedDevice) {
        viewModelScope.launch { heartRateSensor.connect(device.address) }
    }

    fun scanHeartRateDevices() {
        heartRateSensor.disconnect()
        heartRateSensor.scanForDevices()
    }

    fun forgetHeartRateDevice() {
        heartRateSensor.forgetLastDevice()
    }

    override fun onCleared() {
        heartRateSensor.disconnect()
        super.onCleared()
    }

    private fun startTimerForPhase() {
        when (_phase.value) {
            GuidedPhase.WORK -> startWorkTimer(initialElapsed = _workElapsed.value)
            GuidedPhase.REST -> startRestTimer(initialElapsed = _restElapsed.value)
            GuidedPhase.READY -> Unit
        }
    }

    fun currentExercise(): GuidedPlanExercise? =
        _exercises.value.getOrNull(_exerciseIndex.value)

    fun totalSets(): Int = steps.size

    fun isLastSet(): Boolean =
        steps.isNotEmpty() && _stepIndex.value == steps.lastIndex

    private fun buildSteps(exercises: List<GuidedPlanExercise>): List<GuidedStep> {
        if (exercises.isEmpty()) return emptyList()
        val groups = LinkedHashMap<String, MutableList<Int>>()
        exercises.forEachIndexed { index, exercise ->
            val key = if (exercise.groupIndex > 0) "g${exercise.groupIndex}" else "s$index"
            groups.getOrPut(key) { mutableListOf() }.add(index)
        }
        val result = mutableListOf<GuidedStep>()
        groups.values.forEach { group ->
            val maxSets = group.maxOf { exercises[it].plannedSets.size }
            for (round in 0 until maxSets) {
                group.forEach { exerciseIndex ->
                    if (round < exercises[exerciseIndex].plannedSets.size) {
                        result.add(GuidedStep(exerciseIndex, round))
                    }
                }
            }
        }
        return result
    }

    private fun currentStep(): GuidedStep? = steps.getOrNull(_stepIndex.value)

    private fun isSupersetContinuation(next: GuidedStep): Boolean {
        val current = currentExercise() ?: return false
        val nextExercise = _exercises.value.getOrNull(next.exerciseIndex) ?: return false
        return current.groupIndex > 0 &&
            nextExercise.groupIndex == current.groupIndex &&
            next.setIndex == _setIndex.value &&
            next.exerciseIndex != _exerciseIndex.value
    }

    fun nextStepLabel(): String {
        val next = steps.getOrNull(_stepIndex.value + 1)
            ?: return "Это последний подход в плане"
        val exercise = _exercises.value.getOrNull(next.exerciseIndex) ?: return ""
        val prefix = if (isSupersetContinuation(next)) "Без отдыха: " else "Дальше: "
        return "$prefix${exercise.name} · подход ${next.setIndex + 1}"
    }

    private fun advanceStep(): Boolean {
        val next = _stepIndex.value + 1
        if (next >= steps.size) return false
        _stepIndex.value = next
        _exerciseIndex.value = steps[next].exerciseIndex
        _setIndex.value = steps[next].setIndex
        applyPlannedValues()
        return true
    }

    private fun startWorkForCurrentStep() {
        setStartTime = System.currentTimeMillis()
        _workElapsed.value = 0L
        _pauseElapsed.value = 0L
        _phase.value = GuidedPhase.WORK
        startWorkTimer()
    }

    fun startSet() {
        if (_phase.value != GuidedPhase.READY) return
        currentExercise() ?: return
        startWorkForCurrentStep()
    }

    fun completeSet() {
        if (_phase.value != GuidedPhase.WORK) return
        stopWorkTimer()
        val ex = currentExercise() ?: return
        val doneAt = System.currentTimeMillis()
        val (avg, max) = computeSetHrStats(setStartTime, doneAt)
        completedSets.add(
            GuidedRecordedSet(
                exerciseId = ex.exerciseId,
                setNumber = _setIndex.value + 1,
                weightKg = weightValue(),
                reps = repsValue(),
                durationSeconds = _workElapsed.value.toInt(),
                restSeconds = null,
                doneAt = doneAt,
                startTime = setStartTime.takeIf { it > 0 },
                avgHeartRate = avg,
                maxHeartRate = max
            )
        )
        _completed.value = completedSets.toList()

        val next = steps.getOrNull(_stepIndex.value + 1)
        if (next != null && isSupersetContinuation(next)) {
            // Внутри суперсета отдыха нет: сразу переходим ко второму упражнению пары.
            attachRestToLast(0)
            advanceStep()
            startWorkForCurrentStep()
            return
        }

        _phase.value = GuidedPhase.REST
        _restElapsed.value = 0L
        startRestTimer()
    }

    fun nextSet() {
        if (_phase.value != GuidedPhase.REST) return
        stopRestTimer()
        attachRestToLast(_restElapsed.value.toInt())
        if (!advanceStep()) return
        startWorkForCurrentStep()
    }

    private fun attachRestToLast(restSeconds: Int) {
        if (completedSets.isEmpty()) return
        val last = completedSets.last()
        completedSets[completedSets.lastIndex] = last.copy(restSeconds = restSeconds)
        _completed.value = completedSets.toList()
    }

    fun changeWeight(delta: Double) {
        val current = _weightText.value.replace(',', '.').toDoubleOrNull() ?: plannedWeight()
        _weightText.value = weightLabel((current + delta).coerceIn(0.0, 500.0))
    }

    fun changeReps(delta: Int) {
        val current = _repsText.value.toIntOrNull() ?: plannedReps()
        _repsText.value = (current + delta).coerceIn(1, 200).toString()
    }

    fun toggleWorkPause() {
        if (_phase.value != GuidedPhase.WORK) return
        _workPaused.value = !_workPaused.value
    }

    private fun plannedWeight(): Double =
        currentExercise()?.plannedSets?.getOrNull(_setIndex.value)?.weightKg
            ?: currentExercise()?.weightKg ?: 0.0

    private fun plannedReps(): Int =
        currentExercise()?.plannedSets?.getOrNull(_setIndex.value)?.reps
            ?: currentExercise()?.reps ?: 10

    private fun weightValue(): Double =
        _weightText.value.replace(',', '.').toDoubleOrNull() ?: plannedWeight()

    private fun repsValue(): Int =
        _repsText.value.toIntOrNull()?.coerceAtLeast(1) ?: plannedReps()

    private fun applyPlannedValues() {
        _weightText.value = weightLabel(plannedWeight())
        _repsText.value = plannedReps().toString()
    }

    private fun startWorkTimer(initialElapsed: Long = 0L) {
        workJob?.cancel()
        workRunningSeconds = initialElapsed
        _workElapsed.value = initialElapsed
        _workPaused.value = false
        workJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (_phase.value == GuidedPhase.WORK) {
                delay(500)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick) / 1000
                if (delta <= 0) continue
                lastTick += delta * 1000
                if (_workPaused.value) {
                    _pauseElapsed.value += delta
                } else {
                    workRunningSeconds += delta
                    _workElapsed.value = workRunningSeconds
                }
            }
        }
    }

    private fun startRestTimer(initialElapsed: Long = 0L) {
        restJob?.cancel()
        _restElapsed.value = initialElapsed
        restJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (_phase.value == GuidedPhase.REST) {
                delay(500)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick) / 1000
                if (delta <= 0) continue
                lastTick += delta * 1000
                _restElapsed.value += delta
            }
        }
    }

    private fun stopWorkTimer() {
        workJob?.cancel()
        workJob = null
    }

    private fun stopRestTimer() {
        restJob?.cancel()
        restJob = null
    }

    private fun stopTimers() {
        stopWorkTimer()
        stopRestTimer()
    }

    private fun computeSetHrStats(start: Long, end: Long): Pair<Int?, Int?> {
        if (start <= 0 || end <= start) return null to null
        val samples = hrSampleList.filter { it.timestamp in start..end }
        if (samples.isEmpty()) return null to null
        return samples.map { it.bpm }.average().toInt() to samples.maxOf { it.bpm }
    }

    private fun currentState(): GuidedSessionState =
        GuidedSessionState(
            planName = _planName.value,
            restLimitSeconds = restLimitSeconds,
            exercises = _exercises.value,
            exerciseIndex = _exerciseIndex.value,
            setIndex = _setIndex.value,
            phase = _phase.value.name,
            workElapsed = _workElapsed.value,
            restElapsed = _restElapsed.value,
            weightText = _weightText.value,
            repsText = _repsText.value,
            workStartedAt = setStartTime,
            completed = completedSets.toList(),
            stepIndex = _stepIndex.value
        )

    fun saveAndExit() {
        viewModelScope.launch {
            stopTimers()
            repository.saveSession(
                workoutId = workoutId,
                sessionJson = encodeGuidedSession(currentState()),
                isCircuit = false,
                isGuided = true
            )
            savePendingHeartRate()
            heartRateSensor.disconnect()
            _exited.value = true
        }
    }

    fun finishWorkout() {
        viewModelScope.launch {
            stopTimers()
            if (_phase.value == GuidedPhase.REST) {
                attachRestToLast(_restElapsed.value.toInt())
            }
            val groups = _exercises.value.mapNotNull { ex ->
                val sets = completedSets.filter { it.exerciseId == ex.exerciseId }
                if (sets.isEmpty()) {
                    null
                } else {
                    ExerciseWithSets(
                        exerciseId = ex.exerciseId,
                        sets = sets.mapIndexed { index, s ->
                            SetEntry(
                                setNumber = index + 1,
                                weightKg = s.weightKg,
                                reps = s.reps,
                                restSeconds = s.restSeconds,
                                durationSeconds = s.durationSeconds.takeIf { it > 0 },
                                doneAt = s.doneAt ?: System.currentTimeMillis(),
                                setStartTime = s.startTime,
                                avgHeartRate = s.avgHeartRate,
                                maxHeartRate = s.maxHeartRate
                            )
                        }
                    )
                }
            }
            repository.saveWorkoutWithSets(
                workoutId = workoutId,
                endTime = System.currentTimeMillis(),
                notes = "",
                exercises = groups,
                isGuided = true
            )
            savePendingHeartRate()
            heartRateSensor.disconnect()
            _saved.value = true
        }
    }

    private suspend fun savePendingHeartRate() {
        val pending = hrSampleList.drop(heartRateSavedCount)
        if (pending.isNotEmpty()) {
            repository.saveHeartRateSamples(pending)
            heartRateSavedCount = hrSampleList.size
        }
    }
}
