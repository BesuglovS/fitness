package ru.besuglovs.fitness.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.besuglovs.fitness.data.SetEntry
import ru.besuglovs.fitness.data.HeartRateSample
import ru.besuglovs.fitness.data.WorkoutWithDetails
import ru.besuglovs.fitness.data.WorkoutExerciseWithExercise
import ru.besuglovs.fitness.ui.AppViewModelProvider
import ru.besuglovs.fitness.ui.components.ChartZone
import ru.besuglovs.fitness.ui.components.LineChart
import ru.besuglovs.fitness.ui.components.AnchorOverride
import ru.besuglovs.fitness.ui.components.BoundaryAnchor
import ru.besuglovs.fitness.ui.components.EditableZone
import ru.besuglovs.fitness.ui.components.ZoneBoundaryEditorDialog
import ru.besuglovs.fitness.ui.components.buildSetTimeline
import ru.besuglovs.fitness.ui.components.ZoneType
import ru.besuglovs.fitness.ui.viewmodel.WorkoutDetailViewModel
import ru.besuglovs.fitness.util.formatDateTime
import ru.besuglovs.fitness.util.formatDuration
import ru.besuglovs.fitness.util.formatTimer
import ru.besuglovs.fitness.util.weightLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(workoutId: Long, onBack: () -> Unit) {
    val vm: WorkoutDetailViewModel = viewModel(
        key = "detail_$workoutId",
        factory = AppViewModelProvider.Factory
    )
    val details by vm.details.collectAsStateWithLifecycle()
    val heartRateSamples by vm.heartRateSamples.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Детали тренировки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        val workout = details?.workout
        if (workout == null) {
            Text(
                "Тренировка не найдена",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp)
            )
            return@Scaffold
        }

        val totalVolume = details!!.exercises.sumOf { we ->
            we.sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
        }
        val crossRestKeys = remember(details!!.exercises) {
            computeCrossExerciseRests(details!!.exercises)
        }

        var editingZoneId by remember { mutableStateOf<String?>(null) }
        val onZoneLongPress: (String) -> Unit = { editingZoneId = it }

        val orderedSets = remember(details) {
            details?.let { chronologicalSets(it) } ?: emptyList()
        }
        val timeline = remember(details, heartRateSamples, workout) {
            if (workout.isWalk) {
                parseWalkNotes(workout.notes)?.let { buildWalkTimeline(it, heartRateSamples) } ?: emptyList()
            } else {
                details?.let { buildWorkoutTimeline(it, heartRateSamples) } ?: emptyList()
            }
        }
        val detailSetColor = MaterialTheme.colorScheme.primary
        val detailRestColor = MaterialTheme.colorScheme.tertiary
        val detailChart = remember(details, heartRateSamples, workout, detailSetColor, detailRestColor) {
            if (workout.isWalk) {
                parseWalkNotes(workout.notes)?.let {
                    buildWalkChartData(it, heartRateSamples, detailSetColor, detailRestColor)
                }
                    ?: HrChartData(emptyList(), emptyList(), emptyList())
            } else {
                val os = details?.let { chronologicalSets(it) } ?: emptyList()
                buildChartData(
                    buildWholeWorkoutPhases(heartRateSamples, os),
                    detailSetColor,
                    detailRestColor
                )
            }
        }

        when {
            workout.isCircuit -> CircuitDetailList(
                details = details!!,
                totalVolume = totalVolume,
                heartRateSamples = heartRateSamples,
                onUpdateSet = vm::updateSetValues,
                onZoneLongPress = onZoneLongPress,
                detailValues = detailChart.values,
                detailLabels = detailChart.labels,
                detailZones = detailChart.zones,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )

            workout.isWalk -> WalkDetailList(
                workout = workout,
                notes = workout.notes,
                heartRateSamples = heartRateSamples,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                onZoneLongPress = onZoneLongPress,
                detailValues = detailChart.values,
                detailLabels = detailChart.labels,
                detailZones = detailChart.zones
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    WorkoutDetailHeader(workout, totalVolume)
                }

                item {
                    HeartRateDetailCard(
                        samples = heartRateSamples,
                        values = detailChart.values,
                        labels = detailChart.labels,
                        zones = detailChart.zones,
                        onZoneLongPress = onZoneLongPress
                    )
                }

                details!!.exercises.forEach { we ->
                    item {
                        ExerciseDetailCard(
                            we,
                            crossRestKeys,
                            heartRateSamples,
                            onUpdateSet = vm::updateSetValues,
                            onZoneLongPress = onZoneLongPress
                        )
                    }
                    val crossRest = we.sets.firstOrNull {
                        SetRestKey(we.workoutExercise.id, it.setNumber) in crossRestKeys
                    }
                    if (crossRest != null) {
                        item {
                            CrossExerciseRestBlock(restSeconds = crossRest.restSeconds)
                        }
                    }
                }
            }
        }

        editingZoneId?.let { id ->
            val idx = timeline.indexOfFirst { it.id == id }
            if (idx >= 0) {
                ZoneBoundaryEditorDialog(
                    zones = timeline,
                    selectedIndex = idx,
                    samples = heartRateSamples,
                    onDismiss = { editingZoneId = null },
                    onApply = { overrides ->
                        editingZoneId = null
                        if (workout.isWalk) {
                            parseWalkNotes(workout.notes)?.let { w ->
                                vm.updateWorkoutNotes(rebuildWalkNotes(w, overrides, heartRateSamples))
                            }
                        } else {
                            vm.applySetBoundaryEdits(overrides, orderedSets, heartRateSamples)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun WorkoutDetailHeader(
    workout: ru.besuglovs.fitness.data.Workout,
    totalVolume: Double
) {
    Column {
        Text(
            formatDateTime(workout.startTime),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Длительность ${formatDuration(workout.startTime, workout.endTime)} · " +
                "Общий объём ${weightLabel(totalVolume)} кг",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HeartRateDetailCard(
    samples: List<HeartRateSample>,
    values: List<Float>,
    labels: List<String>,
    zones: List<ChartZone> = emptyList(),
    onZoneLongPress: ((String) -> Unit)? = null
) {
    if (samples.isEmpty()) return
    val (chartValues, chartLabels) = if (values.isEmpty()) {
        remember(samples) { downsampleHeartRate(samples) }
    } else {
        values to labels
    }
    val min = samples.minOf { it.bpm }
    val max = samples.maxOf { it.bpm }
    val avg = samples.map { it.bpm }.average().toInt()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                "Частота сердечных сокращений",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Средняя $avg · Мин $min · Макс $max уд/мин",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LineChart(values = chartValues, xLabels = chartLabels, zones = zones, onZoneLongPress = onZoneLongPress)
        }
    }
}

private fun downsampleHeartRate(
    samples: List<HeartRateSample>,
    maxPoints: Int = 30
): Pair<List<Float>, List<String>> {
    if (samples.isEmpty()) return emptyList<Float>() to emptyList()
    val first = samples.first().timestamp
    val step = kotlin.math.ceil(samples.size.toDouble() / maxPoints).toInt().coerceAtLeast(1)
    val indices = samples.indices step step
    val values = indices.map { samples[it].bpm.toFloat() }
    val labels = indices.map {
        val m = (samples[it].timestamp - first) / 60000
        "${m}м"
    }
    return values to labels
}

internal fun samplesForSet(
    samples: List<HeartRateSample>,
    set: SetEntry
): List<HeartRateSample> {
    val start = set.setStartTime ?: return emptyList()
    val end = set.doneAt
    if (end < start) return emptyList()
    return samples.filter { it.timestamp in start..end }
}

internal data class HrPhase(
    val samples: List<HeartRateSample>,
    val isRest: Boolean,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val id: String? = null
)

internal fun restSamplesForSet(
    samples: List<HeartRateSample>,
    set: SetEntry,
    nextSetStart: Long? = null
): List<HeartRateSample> {
    val restSec = set.restSeconds ?: return emptyList()
    val start = set.doneAt
    if (start <= 0L) return emptyList()
    var end = start + restSec * 1000L
    if (nextSetStart != null && nextSetStart > start) end = minOf(end, nextSetStart)
    if (end <= start) return emptyList()
    return samples.filter { it.timestamp in start..end }
}

internal fun buildSetPhases(
    samples: List<HeartRateSample>,
    set: SetEntry,
    nextSetStart: Long? = null
): List<HrPhase> {
    val phases = mutableListOf(
        HrPhase(
            samples = samplesForSet(samples, set),
            isRest = false,
            weightKg = set.weightKg,
            reps = set.reps,
            id = "set:${set.id}"
        )
    )
    val rest = restSamplesForSet(samples, set, nextSetStart)
    if (set.restSeconds != null || rest.isNotEmpty()) {
        phases.add(HrPhase(rest, isRest = true, id = "rest:${set.id}"))
    }
    return phases
}

internal fun buildExercisePhases(
    samples: List<HeartRateSample>,
    sets: List<SetEntry>
): List<HrPhase> {
    val ordered = sets.sortedBy { it.setNumber }
    val phases = mutableListOf<HrPhase>()
    ordered.forEachIndexed { i, set ->
        val nextStart = ordered.getOrNull(i + 1)?.setStartTime
        phases.addAll(buildSetPhases(samples, set, nextStart))
    }
    return phases
}

private fun buildCirclePhases(
    samples: List<HeartRateSample>,
    circleSets: List<SetEntry>
): List<HrPhase> {
    val ordered = circleSets.sortedBy { it.doneAt }
    val phases = mutableListOf<HrPhase>()
    ordered.forEachIndexed { i, set ->
        val nextStart = ordered.getOrNull(i + 1)?.setStartTime
        phases.addAll(buildSetPhases(samples, set, nextStart))
    }
    return phases
}

internal data class HrChartData(
    val values: List<Float>,
    val labels: List<String>,
    val zones: List<ChartZone>
)

internal fun downsampleWithBase(
    samples: List<HeartRateSample>,
    base: Long,
    maxPoints: Int = 8
): Pair<List<Float>, List<String>> {
    if (samples.isEmpty()) return emptyList<Float>() to emptyList()
    val step = kotlin.math.ceil(samples.size.toDouble() / maxPoints).toInt().coerceAtLeast(1)
    val indices = samples.indices step step
    val values = indices.map { samples[it].bpm.toFloat() }
    val labels = indices.map {
        val sec = (samples[it].timestamp - base) / 1000
        val m = sec / 60
        val s = sec % 60
        if (m > 0) "${m}м${s.toString().padStart(2, '0')}" else "${s}с"
    }
    return values to labels
}

internal fun buildChartData(
    phases: List<HrPhase>,
    setColor: androidx.compose.ui.graphics.Color,
    restColor: androidx.compose.ui.graphics.Color
): HrChartData {
    val base = phases.firstNotNullOfOrNull { it.samples.firstOrNull()?.timestamp }
        ?: return HrChartData(emptyList(), emptyList(), emptyList())
    var offset = 0
    val values = mutableListOf<Float>()
    val labels = mutableListOf<String>()
    val zones = mutableListOf<ChartZone>()
    phases.forEach { phase ->
        val (vals, lbls) = downsampleWithBase(phase.samples, base)
        if (vals.isEmpty()) return@forEach
        val phaseMin = phase.samples.minOf { it.bpm }
        val phaseMax = phase.samples.maxOf { it.bpm }
        val phaseAvg = phase.samples.map { it.bpm }.average().toInt()
        values.addAll(vals)
        labels.addAll(lbls)
        zones.add(
            ChartZone(
                startIndex = offset,
                endIndex = offset + vals.size,
                color = if (phase.isRest) restColor else setColor,
                label = if (phase.isRest) "Отдых" else "Подход",
                id = phase.id ?: "",
                topLabel = "$phaseMin/$phaseAvg/$phaseMax",
                bottomLabel = if (!phase.isRest) {
                    "${weightLabel(phase.weightKg)}/${phase.reps ?: "-"}"
                } else {
                    null
                }
            )
        )
        offset += vals.size
    }
    return HrChartData(values, labels, zones)
}

private fun chronologicalSets(details: WorkoutWithDetails): List<SetEntry> {
    val pairs = details.exercises.flatMap { we -> we.sets.map { we to it } }
    if (pairs.isEmpty()) return emptyList()
    val hasReliableTimes = (pairs.maxOfOrNull { it.second.doneAt } ?: 0L) -
        (pairs.minOfOrNull { it.second.doneAt } ?: 0L) >= 1000
    val ordered = if (hasReliableTimes) {
        pairs.sortedBy { it.second.doneAt }
    } else {
        pairs.sortedWith(
            compareBy<Pair<WorkoutExerciseWithExercise, SetEntry>> { it.first.workoutExercise.orderIndex }
                .thenBy { it.second.setNumber }
        )
    }
    return ordered.map { it.second }
}

private fun buildWorkoutTimeline(
    details: WorkoutWithDetails,
    samples: List<HeartRateSample>
): List<EditableZone> {
    return buildSetTimeline(chronologicalSets(details))
}

internal fun buildWholeWorkoutPhases(
    samples: List<HeartRateSample>,
    sets: List<SetEntry>
): List<HrPhase> {
    val phases = mutableListOf<HrPhase>()
    sets.forEachIndexed { i, set ->
        phases.add(
            HrPhase(
                samples = samplesForSet(samples, set),
                isRest = false,
                weightKg = set.weightKg,
                reps = set.reps,
                id = "set:${set.id}"
            )
        )
        val next = sets.getOrNull(i + 1)
        val rest = restSamplesForSet(samples, set, next?.setStartTime)
        if (next != null && (set.restSeconds != null || rest.isNotEmpty())) {
            phases.add(HrPhase(rest, isRest = true, id = "rest:${set.id}"))
        }
    }
    return phases
}

private fun buildWalkTimeline(
    walk: WalkNotes,
    samples: List<HeartRateSample>
): List<EditableZone> {
    return walk.intervals.mapNotNull { iv ->
        val start = iv.startTime ?: return@mapNotNull null
        val end = iv.endTime ?: return@mapNotNull null
        if (end <= start) return@mapNotNull null
        EditableZone(
            id = "walk:$start",
            type = if (iv.type == "SLOW") ZoneType.SLOW else ZoneType.FAST,
            startMs = start,
            endMs = end,
            leftAnchor = BoundaryAnchor.WalkStart(start),
            rightAnchor = BoundaryAnchor.WalkEnd(start)
        )
    }
}

private fun buildWalkChartData(
    walk: WalkNotes,
    samples: List<HeartRateSample>,
    setColor: androidx.compose.ui.graphics.Color,
    restColor: androidx.compose.ui.graphics.Color
): HrChartData {
    val all = walk.intervals.flatMap { iv ->
        val s = iv.startTime ?: return@flatMap emptyList<HeartRateSample>()
        val e = iv.endTime ?: return@flatMap emptyList<HeartRateSample>()
        samples.filter { it.timestamp in s..e }
    }
    val base = all.firstOrNull()?.timestamp ?: return HrChartData(emptyList(), emptyList(), emptyList())
    var offset = 0
    val values = mutableListOf<Float>()
    val labels = mutableListOf<String>()
    val zones = mutableListOf<ChartZone>()
    walk.intervals.forEach { iv ->
        val s = iv.startTime ?: return@forEach
        val e = iv.endTime ?: return@forEach
        if (e <= s) return@forEach
        val ivSamples = samples.filter { it.timestamp in s..e }
        val (vals, lbls) = downsampleWithBase(ivSamples, base)
        if (vals.isEmpty()) return@forEach
        values.addAll(vals)
        labels.addAll(lbls)
        zones.add(
            ChartZone(
                startIndex = offset,
                endIndex = offset + vals.size,
                color = if (iv.type == "SLOW") setColor else restColor,
                label = if (iv.type == "SLOW") "Медл." else "Быстр.",
                id = "walk:$s"
            )
        )
        offset += vals.size
    }
    return HrChartData(values, labels, zones)
}

private fun rebuildWalkNotes(
    walk: WalkNotes,
    overrides: List<AnchorOverride>,
    samples: List<HeartRateSample>
): String {
    val startMap = mutableMapOf<Long, Long>()
    val endMap = mutableMapOf<Long, Long>()
    overrides.forEach { (anchor, t) ->
        when (anchor) {
            is BoundaryAnchor.WalkStart -> startMap[anchor.intervalStart] = t
            is BoundaryAnchor.WalkEnd -> endMap[anchor.intervalStart] = t
            else -> {}
        }
    }
    val intervals = walk.intervals.map { iv ->
        val s = startMap[iv.startTime] ?: iv.startTime
        val e = endMap[iv.startTime] ?: iv.endTime
        val (min, avg, max) = if (s != null && e != null && e > s) {
            val ss = samples.filter { it.timestamp in s..e }
            if (ss.isEmpty()) Triple(iv.minHeartRate, iv.avgHeartRate, iv.maxHeartRate)
            else {
                val bpms = ss.map { it.bpm }
                Triple(bpms.minOf { it }, bpms.average().toInt(), bpms.maxOf { it })
            }
        } else Triple(iv.minHeartRate, iv.avgHeartRate, iv.maxHeartRate)
        iv.copy(
            startTime = s,
            endTime = e,
            durationSeconds = if (s != null && e != null && e > s) ((e - s) / 1000).toInt() else iv.durationSeconds,
            minHeartRate = min,
            avgHeartRate = avg,
            maxHeartRate = max
        )
    }
    val root = org.json.JSONObject()
    root.put("type", "japanese_walk")
    root.put("slow", walk.slowSpeed)
    root.put("fast", walk.fastSpeed)
    root.put("interval", walk.intervalSeconds)
    val arr = org.json.JSONArray()
    intervals.forEach { iv ->
        val io = org.json.JSONObject()
        io.put("t", iv.type)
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

private fun heartRateLabel(set: SetEntry): String =
    if (set.avgHeartRate != null || set.maxHeartRate != null) {
        "${set.avgHeartRate ?: "-"}/${set.maxHeartRate ?: "-"}"
    } else {
        "-"
    }

@Composable
internal fun HeartRateSection(
    label: String,
    phases: List<HrPhase>,
    modifier: Modifier = Modifier,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    val allSamples = phases.flatMap { it.samples }
    if (allSamples.isEmpty()) {
        Text(
            "Нет данных о пульсе",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }
    val setColor = MaterialTheme.colorScheme.primary
    val restColor = MaterialTheme.colorScheme.tertiary
    val chartData = remember(phases, setColor, restColor) { buildChartData(phases, setColor, restColor) }
    val min = allSamples.minOf { it.bpm }
    val max = allSamples.maxOf { it.bpm }
    val avg = allSamples.map { it.bpm }.average().toInt()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "$label · ср $avg · мин $min · макс $max уд/мин",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        LineChart(
            values = chartData.values,
            xLabels = chartData.labels,
            zones = chartData.zones,
            onZoneLongPress = onZoneLongPress
        )
    }
}

@Composable
internal fun CurrentSetHrChart(
    samples: List<HeartRateSample>,
    modifier: Modifier = Modifier
) {
    if (samples.isEmpty()) {
        Text(
            "Нет данных о пульсе текущего подхода",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }
    val base = samples.first().timestamp
    val (values, labels) = downsampleWithBase(samples, base, maxPoints = 10)
    val min = samples.minOf { it.bpm }
    val max = samples.maxOf { it.bpm }
    val avg = samples.map { it.bpm }.average().toInt()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "Пульс подхода · ср $avg · мин $min · макс $max уд/мин",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        LineChart(values = values, xLabels = labels)
    }
}

private enum class CircuitViewMode { BY_CIRCLE, BY_EXERCISE }

@Composable
private fun CircuitDetailList(
    details: WorkoutWithDetails,
    totalVolume: Double,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null,
    detailValues: List<Float> = emptyList(),
    detailLabels: List<String> = emptyList(),
    detailZones: List<ChartZone> = emptyList(),
    modifier: Modifier = Modifier
) {
    val exercises = details.exercises.sortedBy { it.workoutExercise.orderIndex }
    val maxCircles = exercises.maxOfOrNull { it.sets.size } ?: 0
    var mode by rememberSaveable { mutableStateOf(CircuitViewMode.BY_CIRCLE) }

    LazyColumn(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            WorkoutDetailHeader(details.workout, totalVolume)
        }
        item {
            HeartRateDetailCard(
                samples = heartRateSamples,
                values = detailValues,
                labels = detailLabels,
                zones = detailZones,
                onZoneLongPress = onZoneLongPress
            )
        }
        item {
            Text(
                "Круговая тренировка · $maxCircles ${pluralCircles(maxCircles)} · " +
                    "${exercises.size} ${pluralExercises(exercises.size)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        item {
            CircuitViewModeToggle(
                mode = mode,
                onModeChange = { mode = it }
            )
        }
        if (mode == CircuitViewMode.BY_CIRCLE) {
            for (circle in 1..maxCircles) {
                item {
                    CircuitCircleCard(
                        circleNumber = circle,
                        exercises = exercises,
                        heartRateSamples = heartRateSamples,
                        onUpdateSet = onUpdateSet,
                        onZoneLongPress = onZoneLongPress
                    )
                }
                // Отдых после последнего круга не показываем — «между кругами» его нет.
                val restSeconds = if (circle < maxCircles) interRoundRestSeconds(exercises, circle) else null
                if (restSeconds != null) {
                    item {
                        CircuitRoundRestBlock(restSeconds = restSeconds)
                    }
                }
            }
        } else {
            exercises.forEach { we ->
                item {
                    CircuitExerciseCard(we = we, heartRateSamples = heartRateSamples, onUpdateSet = onUpdateSet, onZoneLongPress = onZoneLongPress)
                }
            }
        }
    }
}

@Composable
private fun CircuitViewModeToggle(
    mode: CircuitViewMode,
    onModeChange: (CircuitViewMode) -> Unit
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = mode == CircuitViewMode.BY_CIRCLE,
            onClick = { onModeChange(CircuitViewMode.BY_CIRCLE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
        ) {
            Text("По кругам")
        }
        SegmentedButton(
            selected = mode == CircuitViewMode.BY_EXERCISE,
            onClick = { onModeChange(CircuitViewMode.BY_EXERCISE) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
        ) {
            Text("По упражнениям")
        }
    }
}

@Composable
private fun CircuitExerciseCard(
    we: WorkoutExerciseWithExercise,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                we.exerciseName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (we.muscleGroup.isNotBlank()) {
                Text(
                    we.muscleGroup,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Круг",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Вес",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Повторения",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Пульс ср/макс",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Время",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Отдых",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            we.sets.sortedBy { it.setNumber }.forEach { set ->
                val key = "cset_${we.workoutExercise.id}_${set.setNumber}"
                CircuitExerciseCardRow(
                    circleNumber = set.setNumber,
                    set = set,
                    heartRateSamples = heartRateSamples,
                    onUpdateSet = onUpdateSet,
                    expanded = expandedKey == key,
                    onToggle = { expandedKey = if (expandedKey == key) null else key },
                    onZoneLongPress = onZoneLongPress
                )
            }
        }
    }
}

@Composable
private fun CircuitExerciseCardRow(
    circleNumber: Int,
    set: SetEntry,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var editing by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                circleNumber.toString(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            EditableValueText(
                text = weightLabel(set.weightKg),
                modifier = Modifier.weight(1f),
                alignEnd = true,
                onClick = { editing = true }
            )
            EditableValueText(
                text = set.reps?.toString() ?: "-",
                modifier = Modifier.weight(1f),
                alignEnd = true,
                onClick = { editing = true }
            )
            Text(
                heartRateLabel(set),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
            Text(
                set.durationSeconds?.let { formatTimer(it.toLong()) } ?: "-",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
            Text(
                set.restSeconds?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "-",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            HeartRateSection(
                label = "Пульс подхода $circleNumber",
                phases = buildSetPhases(heartRateSamples, set),
                onZoneLongPress = onZoneLongPress
            )
        }
    }
    if (editing) {
        EditSetDialog(
            set = set,
            onDismiss = { editing = false },
            onSave = { weightKg, reps ->
                editing = false
                onUpdateSet(set.id, weightKg, reps)
            }
        )
    }
}

@Composable
private fun CircuitCircleCard(
    circleNumber: Int,
    exercises: List<WorkoutExerciseWithExercise>,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var circleExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val circleSets = remember(exercises, circleNumber) {
        exercises.mapNotNull { we -> we.sets.firstOrNull { it.setNumber == circleNumber } }
    }
    val circleDuration = remember(circleSets) { circleDurationSeconds(circleSets) }
    val lastDoneAt = circleSets.maxOfOrNull { it.doneAt }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { circleExpanded = !circleExpanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Круг $circleNumber",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    circleDuration?.let { formatTimer(it.toLong()) } ?: "-",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (circleExpanded) {
                Spacer(Modifier.height(8.dp))
                HeartRateSection(
                    label = "Пульс круга $circleNumber",
                    phases = buildCirclePhases(
                        heartRateSamples,
                        exercises.mapNotNull { we ->
                            we.sets.firstOrNull { it.setNumber == circleNumber }
                        }
                    ),
                    onZoneLongPress = onZoneLongPress
                )
            }
            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Название",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Вес",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Повторения",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Пульс ср/макс",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Время",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Отдых",
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            exercises
                .mapNotNull { we ->
                    val set = we.sets.firstOrNull { it.setNumber == circleNumber }
                    if (set != null) we to set else null
                }
                .sortedBy { (_, set) -> set.doneAt }
                .forEach { (we, set) ->
                    val key = "rset_${we.workoutExercise.id}_${set.setNumber}"
                    CircuitExerciseRow(
                        we = we,
                        set = set,
                        heartRateSamples = heartRateSamples,
                        onUpdateSet = onUpdateSet,
                        isLastInCircle = set.doneAt == lastDoneAt,
                        expanded = expandedKey == key,
                        onToggle = { expandedKey = if (expandedKey == key) null else key },
                        onZoneLongPress = onZoneLongPress
                    )
                }
        }
    }
}

@Composable
private fun CircuitExerciseRow(
    we: WorkoutExerciseWithExercise,
    set: SetEntry,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    isLastInCircle: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var editing by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                we.exerciseName,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            EditableValueText(
                text = weightLabel(set.weightKg),
                modifier = Modifier.weight(1f),
                alignEnd = true,
                onClick = { editing = true }
            )
            EditableValueText(
                text = set.reps?.toString() ?: "-",
                modifier = Modifier.weight(1f),
                alignEnd = true,
                onClick = { editing = true }
            )
            Text(
                heartRateLabel(set),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
            Text(
                set.durationSeconds?.let { formatTimer(it.toLong()) } ?: "-",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
            Text(
                if (isLastInCircle) "-"
                else (set.restSeconds?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "-"),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            HeartRateSection(
                label = "Пульс подхода ${set.setNumber}",
                phases = buildSetPhases(heartRateSamples, set),
                onZoneLongPress = onZoneLongPress
            )
        }
    }
    if (editing) {
        EditSetDialog(
            set = set,
            onDismiss = { editing = false },
            onSave = { weightKg, reps ->
                editing = false
                onUpdateSet(set.id, weightKg, reps)
            }
        )
    }
}

private fun circleSets(
    exercises: List<WorkoutExerciseWithExercise>,
    circleNumber: Int
): List<SetEntry> =
    exercises.mapNotNull { we -> we.sets.firstOrNull { it.setNumber == circleNumber } }

private fun circleDurationSeconds(sets: List<SetEntry>): Int? {
    if (sets.isEmpty()) return null
    val end = sets.maxOfOrNull { it.doneAt } ?: return null
    val start = sets.mapNotNull { it.setStartTime }.minOrNull()
    if (start == null || end <= start) return null
    return ((end - start) / 1000).toInt().coerceAtLeast(0)
}

private fun interRoundRestSeconds(
    exercises: List<WorkoutExerciseWithExercise>,
    circleNumber: Int
): Int? {
    val sets = circleSets(exercises, circleNumber)
    if (sets.isEmpty()) return null
    return sets.maxByOrNull { it.doneAt }?.restSeconds
}

@Composable
private fun CircuitRoundRestBlock(restSeconds: Int?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Отдых между кругами",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                restSeconds?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "-",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun pluralCircles(count: Int): String = pluralize(
    count,
    one = "круг",
    few = "круга",
    many = "кругов"
)

private fun pluralExercises(count: Int): String = pluralize(
    count,
    one = "упражнение",
    few = "упражнения",
    many = "упражнений"
)

private fun pluralize(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    if (mod100 in 11..14) return many
    return when (count % 10) {
        1 -> one
        in 2..4 -> few
        else -> many
    }
}

private data class WalkIntervalInfo(
    val type: String,
    val speedKmh: Double,
    val durationSeconds: Int,
    val minHeartRate: Int?,
    val avgHeartRate: Int?,
    val maxHeartRate: Int?,
    val startTime: Long?,
    val endTime: Long?
)

private data class WalkNotes(
    val slowSpeed: Double,
    val fastSpeed: Double,
    val intervalSeconds: Int,
    val intervals: List<WalkIntervalInfo>
)

private fun parseWalkNotes(notes: String?): WalkNotes? {
    if (notes.isNullOrBlank()) return null
    val root = try {
        org.json.JSONObject(notes)
    } catch (_: Exception) {
        return null
    }
    if (root.optString("type", "") != "japanese_walk") return null
    val intervals = mutableListOf<WalkIntervalInfo>()
    root.optJSONArray("intervals")?.let { arr ->
        for (i in 0 until arr.length()) {
            val io = arr.getJSONObject(i)
            intervals.add(
                WalkIntervalInfo(
                    type = io.optString("t", "SLOW"),
                    speedKmh = io.optDouble("s", 0.0),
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
    return WalkNotes(
        slowSpeed = root.optDouble("slow", 0.0),
        fastSpeed = root.optDouble("fast", 0.0),
        intervalSeconds = root.optInt("interval", 0),
        intervals = intervals
    )
}

@Composable
private fun WalkDetailList(
    workout: ru.besuglovs.fitness.data.Workout,
    notes: String,
    heartRateSamples: List<HeartRateSample>,
    modifier: Modifier = Modifier,
    onZoneLongPress: ((String) -> Unit)? = null,
    detailValues: List<Float> = emptyList(),
    detailLabels: List<String> = emptyList(),
    detailZones: List<ChartZone> = emptyList()
) {
    val walk = parseWalkNotes(notes)
    var expandedInterval by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                WorkoutDetailHeader(workout, 0.0)
            }
            item {
                HeartRateDetailCard(
                    samples = heartRateSamples,
                    values = detailValues,
                    labels = detailLabels,
                    zones = detailZones,
                    onZoneLongPress = onZoneLongPress
                )
            }
            if (walk != null) {
                val totalSeconds = walk.intervals.sumOf { it.durationSeconds }
                val distanceKm = walk.intervals.sumOf { it.speedKmh * it.durationSeconds / 3600.0 }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "Японская ходьба",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Медленная ${weightLabel(walk.slowSpeed)} км/ч · " +
                                    "Быстрая ${weightLabel(walk.fastSpeed)} км/ч · " +
                                    "Интервал ${formatTimer(walk.intervalSeconds.toLong())}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Всего ${formatTimer(totalSeconds.toLong())} · " +
                                    "Дистанция ${"%.2f".format(distanceKm)} км · " +
                                    "Подходов ${walk.intervals.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("№", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(30.dp))
                                Text("Темп", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                Text("Скорость", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                Text("Время", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                Text("Пульс мин/ср/макс", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1.4f))
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            walk.intervals.forEachIndexed { i, iv ->
                                val hrText = if (iv.minHeartRate != null || iv.avgHeartRate != null || iv.maxHeartRate != null) {
                                    "${iv.minHeartRate ?: "-"}/${iv.avgHeartRate ?: "-"}/${iv.maxHeartRate ?: "-"}"
                                } else {
                                    "-"
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedInterval = if (expandedInterval == i) null else i
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Text(
                                            (i + 1).toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.width(30.dp)
                                        )
                                        Text(
                                            if (iv.type == "SLOW") "Медл." else "Быстр.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            weightLabel(iv.speedKmh),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            formatTimer(iv.durationSeconds.toLong()),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            hrText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1.4f)
                                        )
                                    }
                                    if (expandedInterval == i) {
                                        Spacer(Modifier.height(6.dp))
                                        val samples = walkIntervalSamples(workout, walk, heartRateSamples, i)
                                        HeartRateSection(
                                            label = "Пульс интервала",
                                            phases = listOf(
                                                HrPhase(
                                                    samples,
                                                    isRest = false,
                                                    id = iv.startTime?.let { "walk:$it" }
                                                )
                                            ),
                                            onZoneLongPress = onZoneLongPress
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun walkIntervalSamples(
    workout: ru.besuglovs.fitness.data.Workout,
    walk: WalkNotes,
    samples: List<HeartRateSample>,
    index: Int
): List<HeartRateSample> {
    if (index < 0 || index >= walk.intervals.size) return emptyList()
    val iv = walk.intervals[index]
    val s = iv.startTime
    val e = iv.endTime
    if (s != null && e != null && e > s) {
        return samples.filter { it.timestamp in s..e }
    }
    var cursor = workout.startTime
    for (k in 0 until index) cursor += walk.intervals[k].durationSeconds * 1000L
    val start = cursor
    val end = cursor + iv.durationSeconds * 1000L
    return samples.filter { it.timestamp in start..end }
}

@Composable
private fun CrossExerciseRestBlock(restSeconds: Int?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Отдых между упражнениями",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                restSeconds?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "-",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private data class SetRestKey(
    val workoutExerciseId: Long,
    val setNumber: Int
)

private fun computeCrossExerciseRests(
    exercises: List<WorkoutExerciseWithExercise>
): Set<SetRestKey> {
    val pairs = exercises.flatMap { we ->
        we.sets.map { set -> we to set }
    }
    if (pairs.isEmpty()) return emptySet()

    // Новые тренировки записывают doneAt в момент завершения подхода — времена
    // достоверно различаются. Старые сохраняли одно время на все подходы.
    val hasReliableTimes = (pairs.maxOfOrNull { it.second.doneAt } ?: 0L) -
        (pairs.minOfOrNull { it.second.doneAt } ?: 0L) >= 1000

    val ordered = if (hasReliableTimes) {
        pairs.sortedBy { it.second.doneAt }
    } else {
        pairs.sortedWith(
            compareBy<Pair<WorkoutExerciseWithExercise, SetEntry>> { it.first.workoutExercise.orderIndex }
                .thenBy { it.second.setNumber }
        )
    }

    // Отдых между упражнениями — отдых последнего подхода упражнения перед
    // следующим упражнением. В суперсете подходы чередуются, поэтому отдых
    // промежуточных остаётся в таблице, а не подменяет переход.
    val result = mutableSetOf<SetRestKey>()
    val lastIndexByExercise = mutableMapOf<Long, Int>()
    ordered.forEachIndexed { index, pair ->
        lastIndexByExercise[pair.first.workoutExercise.id] = index
    }
    lastIndexByExercise.forEach { (exerciseId, index) ->
        val current = ordered[index]
        val next = ordered.getOrNull(index + 1)
        if (next != null && next.first.workoutExercise.id != exerciseId) {
            result.add(SetRestKey(exerciseId, current.second.setNumber))
        }
    }
    return result
}

@Composable
private fun ExerciseDetailCard(
    we: ru.besuglovs.fitness.data.WorkoutExerciseWithExercise,
    crossRestKeys: Set<SetRestKey>,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseExpanded by rememberSaveable { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { exerciseExpanded = !exerciseExpanded }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        we.exerciseName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (exerciseExpanded) "▲" else "▼",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (we.muscleGroup.isNotBlank()) {
                    Text(
                        we.muscleGroup,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (exerciseExpanded) {
                HeartRateSection(
                    label = "Пульс упражнения целиком",
                    phases = buildExercisePhases(heartRateSamples, we.sets),
                    onZoneLongPress = onZoneLongPress
                )
                Spacer(Modifier.height(8.dp))
            }

            // header
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("№", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(30.dp))
                Text("Вес", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Повт", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Пульс ср/макс", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Время", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Отдых", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            we.sets.sortedBy { it.setNumber }.forEach { set ->
                val isCrossRest = SetRestKey(we.workoutExercise.id, set.setNumber) in crossRestKeys
                val key = "set_${we.workoutExercise.id}_${set.setNumber}"
                SetDetailRow(
                    set = set,
                    isCrossRest = isCrossRest,
                    heartRateSamples = heartRateSamples,
                    onUpdateSet = onUpdateSet,
                    expanded = expandedKey == key,
                    onToggle = { expandedKey = if (expandedKey == key) null else key },
                    onZoneLongPress = onZoneLongPress
                )
            }
        }
    }
}

@Composable
private fun SetDetailRow(
    set: SetEntry,
    isCrossRest: Boolean,
    heartRateSamples: List<HeartRateSample>,
    onUpdateSet: (setId: Long, weightKg: Double?, reps: Int?) -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit,
    onZoneLongPress: ((String) -> Unit)? = null
) {
    var editing by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(set.setNumber.toString(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(30.dp))
            EditableValueText(
                text = weightLabel(set.weightKg),
                modifier = Modifier.weight(1f),
                onClick = { editing = true }
            )
            EditableValueText(
                text = set.reps?.toString() ?: "-",
                modifier = Modifier.weight(1f),
                onClick = { editing = true }
            )
            Text(
                heartRateLabel(set),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                set.durationSeconds?.let { formatTimer(it.toLong()) } ?: "-",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (isCrossRest) "-" else (set.restSeconds?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "-"),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            HeartRateSection(
                label = "Пульс подхода ${set.setNumber}",
                phases = buildSetPhases(heartRateSamples, set),
                onZoneLongPress = onZoneLongPress
            )
        }
    }
    if (editing) {
        EditSetDialog(
            set = set,
            onDismiss = { editing = false },
            onSave = { weightKg, reps ->
                editing = false
                onUpdateSet(set.id, weightKg, reps)
            }
        )
    }
}

@Composable
private fun EditableValueText(
    text: String,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    onClick: () -> Unit
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Unspecified,
        modifier = modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun EditSetDialog(
    set: SetEntry,
    onDismiss: () -> Unit,
    onSave: (weightKg: Double?, reps: Int?) -> Unit
) {
    var weightText by remember(set.id) {
        mutableStateOf(set.weightKg?.let { weightLabel(it) } ?: "")
    }
    var repsText by remember(set.id) {
        mutableStateOf(set.reps?.toString() ?: "")
    }

    val weightValue = weightText.replace(',', '.').trim().toDoubleOrNull()
    val repsValue = repsText.trim().toIntOrNull()
    val valid = (weightText.isBlank() || (weightValue != null && weightValue >= 0.0)) &&
        (repsText.isBlank() || (repsValue != null && repsValue > 0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Подход ${set.setNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(7) },
                    label = { Text("Вес, кг") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = repsText,
                    onValueChange = { repsText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Повторения") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        if (weightText.isBlank()) null else weightValue,
                        if (repsText.isBlank()) null else repsValue
                    )
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
