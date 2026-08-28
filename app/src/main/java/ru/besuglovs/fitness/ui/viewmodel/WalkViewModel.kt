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
import org.json.JSONArray
import org.json.JSONObject
import ru.besuglovs.fitness.FitnessApp
import ru.besuglovs.fitness.ble.HeartRateSensor
import ru.besuglovs.fitness.ble.HeartRateStatus
import ru.besuglovs.fitness.ble.ScannedDevice
import ru.besuglovs.fitness.data.ExerciseWithSets
import ru.besuglovs.fitness.data.FitnessRepository
import ru.besuglovs.fitness.data.HeartRateSample

enum class WalkPhase { SETUP, WALKING }

enum class WalkSpeedType { SLOW, FAST }

data class WalkInterval(
    val type: WalkSpeedType,
    val speedKmh: Double,
    val durationSeconds: Int,
    val minHeartRate: Int? = null,
    val avgHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val startTime: Long? = null,
    val endTime: Long? = null
)

class WalkViewModel(
    app: Application,
    private val workoutId: Long
) : AndroidViewModel(app) {

    private val fitnessApp = getApplication<FitnessApp>()
    private val repository: FitnessRepository = fitnessApp.repository

    private val _phase = MutableStateFlow(WalkPhase.SETUP)
    val phase: StateFlow<WalkPhase> = _phase.asStateFlow()

    private val _slowSpeedText = MutableStateFlow("3")
    val slowSpeedText: StateFlow<String> = _slowSpeedText.asStateFlow()

    private val _fastSpeedText = MutableStateFlow("6")
    val fastSpeedText: StateFlow<String> = _fastSpeedText.asStateFlow()

    private val _intervalText = MutableStateFlow("180")
    val intervalText: StateFlow<String> = _intervalText.asStateFlow()

    private val _slowSpeed = MutableStateFlow(3.0)
    val slowSpeed: StateFlow<Double> = _slowSpeed.asStateFlow()

    private val _fastSpeed = MutableStateFlow(6.0)
    val fastSpeed: StateFlow<Double> = _fastSpeed.asStateFlow()

    private val _intervalSeconds = MutableStateFlow(180)
    val intervalSeconds: StateFlow<Int> = _intervalSeconds.asStateFlow()

    private val _intervalIndex = MutableStateFlow(1)
    val intervalIndex: StateFlow<Int> = _intervalIndex.asStateFlow()

    private val _currentType = MutableStateFlow(WalkSpeedType.SLOW)
    val currentType: StateFlow<WalkSpeedType> = _currentType.asStateFlow()

    private val _currentElapsed = MutableStateFlow(0L)
    val currentElapsed: StateFlow<Long> = _currentElapsed.asStateFlow()

    private val _totalElapsed = MutableStateFlow(0L)
    val totalElapsed: StateFlow<Long> = _totalElapsed.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _pauseElapsed = MutableStateFlow(0L)
    val pauseElapsed: StateFlow<Long> = _pauseElapsed.asStateFlow()

    private val _autoSwitch = MutableStateFlow(true)
    val autoSwitch: StateFlow<Boolean> = _autoSwitch.asStateFlow()

    private val _startType = MutableStateFlow(WalkSpeedType.FAST)
    val startType: StateFlow<WalkSpeedType> = _startType.asStateFlow()

    private val _intervals = MutableStateFlow<List<WalkInterval>>(emptyList())
    val intervals: StateFlow<List<WalkInterval>> = _intervals.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    private val _exited = MutableStateFlow(false)
    val exited: StateFlow<Boolean> = _exited.asStateFlow()

    private val _resumeGapSeconds = MutableStateFlow<Long?>(null)
    val resumeGapSeconds: StateFlow<Long?> = _resumeGapSeconds.asStateFlow()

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

    private val heartRateSamples = mutableListOf<HeartRateSample>()
    private var heartRateSavedCount = 0
    private val hrLoaded = CompletableDeferred<Unit>()

    private val currentIntervalHrSamples = mutableListOf<HeartRateSample>()
    private val _currentIntervalHeartRateSamples = MutableStateFlow<List<HeartRateSample>>(emptyList())
    val currentIntervalHeartRateSamples: StateFlow<List<HeartRateSample>> =
        _currentIntervalHeartRateSamples.asStateFlow()

    private var timerJob: Job? = null
    private var pendingIntervalStart = 0L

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
                val sample = HeartRateSample(
                    workoutId = workoutId,
                    timestamp = System.currentTimeMillis(),
                    bpm = bpm
                )
                heartRateSamples.add(sample)
                _heartRateRecorded.value = heartRateSamples.size
                if (_phase.value == WalkPhase.WALKING) {
                    currentIntervalHrSamples.add(sample)
                    _currentIntervalHeartRateSamples.value = currentIntervalHrSamples.toList()
                }
            }
        }
        viewModelScope.launch {
            try {
                val existing = repository.heartRateSamplesOnce(workoutId)
                heartRateSamples.addAll(existing)
                heartRateSavedCount = heartRateSamples.size
                _heartRateRecorded.value = heartRateSamples.size
            } finally {
                hrLoaded.complete(Unit)
            }
        }
        viewModelScope.launch {
            val workout = repository.getWorkoutOnce(workoutId)
            val sessionJson = workout?.sessionJson
            if (workout?.endTime == null && !sessionJson.isNullOrBlank()) {
                val wasRestore = restoreSession(sessionJson)
                val gap = workout.pausedAt?.let { (System.currentTimeMillis() - it) / 1000 } ?: 0L
                _resumeGapSeconds.value = gap.takeIf { it > 30 }
                if (wasRestore && _resumeGapSeconds.value == null) startTimer()
            }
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

    fun heartRateSamplesForInterval(interval: WalkInterval): List<HeartRateSample> {
        val s = interval.startTime ?: return emptyList()
        val e = interval.endTime ?: return emptyList()
        if (e <= s) return emptyList()
        return heartRateSamples.filter { it.timestamp in s..e }
    }

    override fun onCleared() {
        heartRateSensor.disconnect()
        super.onCleared()
    }

    fun updateSlowSpeed(value: String) {
        _slowSpeedText.value = value.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
    }

    fun updateFastSpeed(value: String) {
        _fastSpeedText.value = value.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
    }

    fun updateInterval(value: String) {
        _intervalText.value = value.filter(Char::isDigit).take(4)
    }

    fun startWalking() {
        val slow = _slowSpeedText.value.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return
        val fast = _fastSpeedText.value.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return
        val interval = _intervalText.value.toIntOrNull()?.coerceIn(10, 3600) ?: return
        if (fast <= slow) return
        _slowSpeed.value = slow
        _fastSpeed.value = fast
        _intervalSeconds.value = interval
        _intervalIndex.value = 1
        _currentType.value = _startType.value
        _currentElapsed.value = 0L
        _totalElapsed.value = 0L
        _pauseElapsed.value = 0L
        _intervals.value = emptyList()
        _phase.value = WalkPhase.WALKING
        pendingIntervalStart = System.currentTimeMillis()
        currentIntervalHrSamples.clear()
        _currentIntervalHeartRateSamples.value = emptyList()
        startTimer()
    }

    fun togglePause() {
        if (_phase.value != WalkPhase.WALKING) return
        _paused.value = !_paused.value
    }

    fun setAutoSwitch(value: Boolean) {
        _autoSwitch.value = value
    }

    fun setStartType(value: WalkSpeedType) {
        _startType.value = value
    }

    fun updateCurrentSpeed(speedKmh: Double) {
        if (_phase.value != WalkPhase.WALKING) return
        if (speedKmh <= 0) return
        if (_currentType.value == WalkSpeedType.SLOW) _slowSpeed.value = speedKmh
        else _fastSpeed.value = speedKmh
    }

    fun updateIntervalSpeed(startTime: Long?, speedKmh: Double) {
        if (speedKmh <= 0) return
        _intervals.value = _intervals.value.map { iv ->
            if (iv.startTime == startTime) iv.copy(speedKmh = speedKmh) else iv
        }
    }

    fun switchInterval() {
        if (_phase.value != WalkPhase.WALKING) return
        finalizeCurrentInterval()
    }

    private fun finalizeCurrentInterval() {
        val now = System.currentTimeMillis()
        val dur = _currentElapsed.value.toInt()
        val speed = if (_currentType.value == WalkSpeedType.SLOW) _slowSpeed.value else _fastSpeed.value
        val (min, avg, max) = computeHr(pendingIntervalStart, now)
        _intervals.value = _intervals.value + WalkInterval(
            type = _currentType.value,
            speedKmh = speed,
            durationSeconds = dur,
            minHeartRate = min,
            avgHeartRate = avg,
            maxHeartRate = max,
            startTime = pendingIntervalStart,
            endTime = now
        )
        _intervalIndex.value += 1
        _currentType.value = if (_currentType.value == WalkSpeedType.SLOW) WalkSpeedType.FAST else WalkSpeedType.SLOW
        _currentElapsed.value = 0L
        pendingIntervalStart = now
        currentIntervalHrSamples.clear()
        _currentIntervalHeartRateSamples.value = emptyList()
    }

    private fun computeHr(start: Long, end: Long): Triple<Int?, Int?, Int?> {
        if (start <= 0L || end <= start) return Triple(null, null, null)
        val samples = heartRateSamples.filter { it.timestamp in start..end }
        if (samples.isEmpty()) return Triple(null, null, null)
        val bpms = samples.map { it.bpm }
        return Triple(bpms.minOf { it }, bpms.average().toInt(), bpms.maxOf { it })
    }

    private fun startTimer(
        initialElapsed: Long = 0L,
        initialPaused: Boolean = false,
        initialPauseElapsed: Long = 0L
    ) {
        timerJob?.cancel()
        _currentElapsed.value = initialElapsed
        _totalElapsed.value = _intervals.value.sumOf { it.durationSeconds.toLong() } + initialElapsed
        _paused.value = initialPaused
        _pauseElapsed.value = initialPauseElapsed
        timerJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (_phase.value == WalkPhase.WALKING) {
                delay(500)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick) / 1000
                if (delta <= 0) continue
                lastTick += delta * 1000
                if (_paused.value) {
                    _pauseElapsed.value += delta
                } else {
                    _currentElapsed.value += delta
                    _totalElapsed.value += delta
                    if (_autoSwitch.value && _currentElapsed.value >= _intervalSeconds.value) {
                        finalizeCurrentInterval()
                    }
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    fun finishWorkout() {
        viewModelScope.launch {
            if (_phase.value != WalkPhase.WALKING) return@launch
            stopTimer()
            finalizeCurrentInterval()
            val notes = buildNotesJson()
            repository.saveWorkoutWithSets(
                workoutId = workoutId,
                endTime = System.currentTimeMillis(),
                notes = notes,
                exercises = emptyList(),
                isWalk = true
            )
            savePendingHeartRate()
            heartRateSensor.disconnect()
            _saved.value = true
        }
    }

    fun saveAndExit() {
        viewModelScope.launch {
            stopTimer()
            repository.saveSession(
                workoutId = workoutId,
                sessionJson = buildSessionJson(),
                isCircuit = false,
                isWalk = true
            )
            savePendingHeartRate()
            _exited.value = true
        }
    }

    private suspend fun savePendingHeartRate() {
        val pending = heartRateSamples.drop(heartRateSavedCount)
        if (pending.isNotEmpty()) {
            repository.saveHeartRateSamples(pending)
            heartRateSavedCount = heartRateSamples.size
        }
    }

    fun onResumeGapDecided(countGapAsRest: Boolean) {
        val gap = _resumeGapSeconds.value ?: return
        _resumeGapSeconds.value = null
        if (countGapAsRest) {
            startTimer(initialPaused = true, initialPauseElapsed = gap)
        } else {
            startTimer(initialElapsed = _currentElapsed.value)
        }
    }

    private fun buildNotesJson(): String {
        val root = JSONObject()
        root.put("type", "japanese_walk")
        root.put("slow", _slowSpeed.value)
        root.put("fast", _fastSpeed.value)
        root.put("interval", _intervalSeconds.value)
        val arr = JSONArray()
        _intervals.value.forEach { iv ->
            val io = JSONObject()
            io.put("t", if (iv.type == WalkSpeedType.SLOW) "SLOW" else "FAST")
            io.put("s", iv.speedKmh)
            io.put("d", iv.durationSeconds)
            if (iv.minHeartRate != null) io.put("n", iv.minHeartRate)
            if (iv.avgHeartRate != null) io.put("a", iv.avgHeartRate)
            if (iv.maxHeartRate != null) io.put("m", iv.maxHeartRate)
            if (iv.startTime != null) io.put("start", iv.startTime)
            if (iv.endTime != null) io.put("end", iv.endTime)
            arr.put(io)
        }
        root.put("intervals", arr)
        return root.toString()
    }

    private fun buildSessionJson(): String {
        val root = JSONObject()
        root.put("phase", _phase.value.name)
        root.put("slowSpeed", _slowSpeed.value)
        root.put("fastSpeed", _fastSpeed.value)
        root.put("intervalSeconds", _intervalSeconds.value)
        root.put("intervalIndex", _intervalIndex.value)
        root.put("currentType", _currentType.value.name)
        root.put("currentElapsed", _currentElapsed.value)
        root.put("totalElapsed", _totalElapsed.value)
        root.put("paused", _paused.value)
        root.put("pauseElapsed", _pauseElapsed.value)
        root.put("autoSwitch", _autoSwitch.value)
        root.put("pendingIntervalStart", pendingIntervalStart)
        val arr = JSONArray()
        _intervals.value.forEach { iv ->
            val io = JSONObject()
            io.put("t", iv.type.name)
            io.put("s", iv.speedKmh)
            io.put("d", iv.durationSeconds)
            if (iv.minHeartRate != null) io.put("n", iv.minHeartRate)
            if (iv.avgHeartRate != null) io.put("a", iv.avgHeartRate)
            if (iv.maxHeartRate != null) io.put("m", iv.maxHeartRate)
            if (iv.startTime != null) io.put("start", iv.startTime)
            if (iv.endTime != null) io.put("end", iv.endTime)
            arr.put(io)
        }
        root.put("intervals", arr)
        return root.toString()
    }

    private fun restoreSession(json: String): Boolean {
        val root = try {
            JSONObject(json)
        } catch (_: Exception) {
            return false
        }
        return try {
            restoreSessionInner(root)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun restoreSessionInner(root: JSONObject) {
        _slowSpeed.value = root.optDouble("slowSpeed", 3.0)
        _fastSpeed.value = root.optDouble("fastSpeed", 6.0)
        _intervalSeconds.value = root.optInt("intervalSeconds", 180)
        _slowSpeedText.value = _slowSpeed.value.toString()
        _fastSpeedText.value = _fastSpeed.value.toString()
        _intervalText.value = _intervalSeconds.value.toString()
        _intervalIndex.value = root.optInt("intervalIndex", 1)
        _currentType.value = try {
            WalkSpeedType.valueOf(root.optString("currentType", WalkSpeedType.SLOW.name))
        } catch (_: Exception) {
            WalkSpeedType.SLOW
        }
        _currentElapsed.value = root.optLong("currentElapsed", 0L)
        _totalElapsed.value = root.optLong("totalElapsed", 0L)
        _paused.value = root.optBoolean("paused", false)
        _pauseElapsed.value = root.optLong("pauseElapsed", 0L)
        _autoSwitch.value = root.optBoolean("autoSwitch", false)
        pendingIntervalStart = root.optLong("pendingIntervalStart", 0L)

        val restored = mutableListOf<WalkInterval>()
        root.optJSONArray("intervals")?.let { arr ->
            for (i in 0 until arr.length()) {
                val io = arr.getJSONObject(i)
                restored.add(
                    WalkInterval(
                        type = try {
                            WalkSpeedType.valueOf(io.optString("t", WalkSpeedType.SLOW.name))
                        } catch (_: Exception) {
                            WalkSpeedType.SLOW
                        },
                        speedKmh = io.optDouble("s", _slowSpeed.value),
                        durationSeconds = io.optInt("d", 0),
                        minHeartRate = if (io.has("n")) io.getInt("n") else null,
                        avgHeartRate = if (io.has("a")) io.getInt("a") else null,
                        maxHeartRate = if (io.has("m")) io.getInt("m") else null,
                        startTime = if (io.has("start")) io.getLong("start") else null,
                        endTime = if (io.has("end")) io.getLong("end") else null
                    )
                )
            }
        }
        _intervals.value = restored
    }
}
