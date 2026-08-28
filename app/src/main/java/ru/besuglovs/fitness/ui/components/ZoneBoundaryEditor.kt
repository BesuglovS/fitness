package ru.besuglovs.fitness.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.besuglovs.fitness.data.HeartRateSample
import ru.besuglovs.fitness.data.SetEntry
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

enum class ZoneType { SET, REST, SLOW, FAST }

sealed interface BoundaryAnchor {
    data class SetStart(val setId: Long) : BoundaryAnchor
    data class SetEnd(val setId: Long) : BoundaryAnchor
    data class WalkStart(val intervalStart: Long) : BoundaryAnchor
    data class WalkEnd(val intervalStart: Long) : BoundaryAnchor
}

data class EditableZone(
    val id: String,
    val type: ZoneType,
    val startMs: Long,
    val endMs: Long,
    val leftAnchor: BoundaryAnchor,
    val rightAnchor: BoundaryAnchor,
    val label: String = ""
)

data class AnchorOverride(val anchor: BoundaryAnchor, val newTimeMs: Long)

private const val MIN_DUR_MS = 1000L

private fun zoneTypeLabel(type: ZoneType): String = when (type) {
    ZoneType.SET -> "Подход"
    ZoneType.REST -> "Отдых"
    ZoneType.SLOW -> "Медленно"
    ZoneType.FAST -> "Быстро"
}

@Composable
fun ZoneBoundaryEditorDialog(
    zones: List<EditableZone>,
    selectedIndex: Int,
    samples: List<HeartRateSample>,
    onDismiss: () -> Unit,
    onApply: (List<AnchorOverride>) -> Unit
) {
    if (selectedIndex !in zones.indices) {
        onDismiss()
        return
    }
    val selected = zones[selectedIndex]
    val prev = zones.getOrNull(selectedIndex - 1)
    val next = zones.getOrNull(selectedIndex + 1)
    val windowZones = buildList {
        prev?.let { add(it) }
        add(selected)
        next?.let { add(it) }
    }

    var overrideLeft by remember { mutableStateOf<Long?>(null) }
    var overrideRight by remember { mutableStateOf<Long?>(null) }
    var activeHandle by remember { mutableStateOf<Handle?>(null) }

    val leftBoundary = overrideLeft ?: selected.startMs
    val rightBoundary = overrideRight ?: selected.endMs

    val margin = max(1000L, (selected.endMs - selected.startMs).coerceAtLeast(1L) / 5)
    val winStart = prev?.startMs ?: (selected.startMs - margin)
    val winEnd = next?.endMs ?: (selected.endMs + margin)
    val span = (winEnd - winStart).coerceAtLeast(1L)

    val leftBoundaryState = rememberUpdatedState(leftBoundary)
    val rightBoundaryState = rememberUpdatedState(rightBoundary)

    fun effectiveStart(z: EditableZone): Long = when {
        z === selected -> leftBoundary
        z === prev -> z.startMs
        else -> rightBoundary
    }
    fun effectiveEnd(z: EditableZone): Long = when {
        z === selected -> rightBoundary
        z === next -> z.endMs
        else -> leftBoundary
    }

    val setColor = MaterialTheme.colorScheme.primary
    val restColor = MaterialTheme.colorScheme.tertiary

    val chart = remember(windowZones, overrideLeft, overrideRight, samples, setColor, restColor) {
        buildEditorChart(windowZones, ::effectiveStart, ::effectiveEnd, samples, setColor, restColor)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Границы зоны: ${zoneTypeLabel(selected.type)}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Перетащите чёрные метки, чтобы сдвинуть границы выбранной зоны и соседей.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .pointerInput(winStart, winEnd, prev, next) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val w = size.width.toFloat()
                                    val xL = ((leftBoundaryState.value - winStart).toFloat() / span) * w
                                    val xR = ((rightBoundaryState.value - winStart).toFloat() / span) * w
                                    activeHandle = if (abs(offset.x - xL) <= abs(offset.x - xR)) Handle.LEFT else Handle.RIGHT
                                },
                                onDrag = { change, _ ->
                                    val w = size.width.toFloat()
                                    val frac = (change.position.x / w).coerceIn(0f, 1f)
                                    val t = winStart + (frac * span).toLong()
                                    when (activeHandle) {
                                        Handle.LEFT -> {
                                            val hi = (rightBoundaryState.value - MIN_DUR_MS).coerceAtLeast(winStart)
                                            overrideLeft = t.coerceIn(winStart, hi)
                                        }
                                        Handle.RIGHT -> {
                                            val lo = (leftBoundaryState.value + MIN_DUR_MS).coerceAtMost(winEnd)
                                            overrideRight = t.coerceIn(lo, winEnd)
                                        }
                                        null -> {}
                                    }
                                },
                                onDragEnd = { activeHandle = null }
                            )
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        fun xOf(t: Long) = ((t - winStart).toFloat() / span) * w
                        windowZones.forEach { z ->
                            val s = effectiveStart(z)
                            val e = effectiveEnd(z)
                            if (e <= s) return@forEach
                            val color = if (z.type == ZoneType.SET || z.type == ZoneType.SLOW) setColor else restColor
                            drawRect(
                                color = color.copy(alpha = 0.25f),
                                topLeft = Offset(xOf(s), 0f),
                                size = Size(xOf(e) - xOf(s), h)
                            )
                        }
                        val handleColor = Color.Black
                        drawLine(handleColor, Offset(xOf(leftBoundary), 0f), Offset(xOf(leftBoundary), h), strokeWidth = 3f)
                        drawLine(handleColor, Offset(xOf(rightBoundary), 0f), Offset(xOf(rightBoundary), h), strokeWidth = 3f)
                    }
                }

                windowZones.forEach { z ->
                    val s = effectiveStart(z)
                    val e = effectiveEnd(z)
                    val durSec = if (e > s) (e - s) / 1000 else 0
                    val hr = samples.filter { it.timestamp in s..e }
                    val hrText = if (hr.isNotEmpty()) {
                        val bpms = hr.map { it.bpm }
                        " · пульс ${bpms.minOf { it }}/${bpms.average().toInt()}/${bpms.maxOf { it }}"
                    } else ""
                    val title = if (z === selected) "▸ ${zoneTypeLabel(z.type)}" else zoneTypeLabel(z.type)
                    Text(
                        "$title: ${formatSeconds(durSec)}$hrText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (z === selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (chart.values.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    LineChart(values = chart.values, xLabels = chart.labels, zones = chart.zones)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val edits = mutableListOf<AnchorOverride>()
                    overrideLeft?.let { t ->
                        edits.add(AnchorOverride(selected.leftAnchor, t))
                        prev?.rightAnchor?.let { if (it != selected.leftAnchor) edits.add(AnchorOverride(it, t)) }
                    }
                    overrideRight?.let { t ->
                        edits.add(AnchorOverride(selected.rightAnchor, t))
                        next?.leftAnchor?.let { if (it != selected.rightAnchor) edits.add(AnchorOverride(it, t)) }
                    }
                    onApply(edits)
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private enum class Handle { LEFT, RIGHT }

private fun formatSeconds(totalSec: Long): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return if (m > 0) "${m}м${s.toString().padStart(2, '0')}с" else "${s}с"
}

private data class EditorChartData(
    val values: List<Float>,
    val labels: List<String>,
    val zones: List<ChartZone>
)

private fun downsampleZone(
    samples: List<HeartRateSample>,
    base: Long,
    maxPoints: Int = 8
): Pair<List<Float>, List<String>> {
    if (samples.isEmpty()) return emptyList<Float>() to emptyList()
    val step = ceil(samples.size.toDouble() / maxPoints).toInt().coerceAtLeast(1)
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

private fun buildEditorChart(
    windowZones: List<EditableZone>,
    effectiveStart: (EditableZone) -> Long,
    effectiveEnd: (EditableZone) -> Long,
    samples: List<HeartRateSample>,
    setColor: Color,
    restColor: Color
): EditorChartData {
    val all = windowZones.flatMap { z ->
        val s = effectiveStart(z)
        val e = effectiveEnd(z)
        samples.filter { it.timestamp in s..e }
    }
    val base = all.firstOrNull()?.timestamp ?: return EditorChartData(emptyList(), emptyList(), emptyList())
    var offset = 0
    val values = mutableListOf<Float>()
    val labels = mutableListOf<String>()
    val zones = mutableListOf<ChartZone>()
    windowZones.forEach { z ->
        val s = effectiveStart(z)
        val e = effectiveEnd(z)
        if (e <= s) return@forEach
        val zSamples = samples.filter { it.timestamp in s..e }
        val (vals, lbls) = downsampleZone(zSamples, base)
        if (vals.isEmpty()) return@forEach
        val color = if (z.type == ZoneType.SET || z.type == ZoneType.SLOW) setColor else restColor
        values.addAll(vals)
        labels.addAll(lbls)
        zones.add(
            ChartZone(
                startIndex = offset,
                endIndex = offset + vals.size,
                color = color,
                label = zoneTypeLabel(z.type)
            )
        )
        offset += vals.size
    }
    return EditorChartData(values, labels, zones)
}

fun buildSetTimeline(sets: List<SetEntry>): List<EditableZone> {
    val zones = mutableListOf<EditableZone>()
    sets.forEachIndexed { i, set ->
        val start = set.setStartTime ?: set.doneAt
        val end = set.doneAt
        zones.add(
            EditableZone(
                id = "set:${set.id}",
                type = ZoneType.SET,
                startMs = start,
                endMs = end,
                leftAnchor = BoundaryAnchor.SetStart(set.id),
                rightAnchor = BoundaryAnchor.SetEnd(set.id)
            )
        )
        val next = sets.getOrNull(i + 1)
        if (next != null) {
            val restStart = end
            val restEnd = next.setStartTime ?: next.doneAt
            if (restEnd > restStart) {
                zones.add(
                    EditableZone(
                        id = "rest:${set.id}",
                        type = ZoneType.REST,
                        startMs = restStart,
                        endMs = restEnd,
                        leftAnchor = BoundaryAnchor.SetEnd(set.id),
                        rightAnchor = BoundaryAnchor.SetStart(next.id)
                    )
                )
            }
        }
    }
    return zones
}

fun recomputeSetBoundaries(
    orderedSets: List<SetEntry>,
    overrides: List<AnchorOverride>,
    samples: List<HeartRateSample>
): List<SetEntry> {
    val startMap = mutableMapOf<Long, Long>()
    val endMap = mutableMapOf<Long, Long>()
    overrides.forEach { (anchor, t) ->
        when (anchor) {
            is BoundaryAnchor.SetStart -> startMap[anchor.setId] = t
            is BoundaryAnchor.SetEnd -> endMap[anchor.setId] = t
            else -> {}
        }
    }
    val updated = orderedSets.map { set ->
        val st = startMap[set.id] ?: set.setStartTime
        val en = endMap[set.id] ?: set.doneAt
        val (avg, max) = if (st != null && en > st) {
            val s = samples.filter { it.timestamp in st..en }
            if (s.isEmpty()) null to null else s.map { it.bpm }.let { bpms -> bpms.average().toInt() to bpms.maxOf { it } }
        } else null to null
        set.copy(
            setStartTime = st,
            doneAt = en,
            durationSeconds = if (st != null && en > st) ((en - st) / 1000).toInt() else set.durationSeconds,
            avgHeartRate = avg ?: set.avgHeartRate,
            maxHeartRate = max ?: set.maxHeartRate
        )
    }
    return updated.mapIndexed { i, set ->
        val next = updated.getOrNull(i + 1)
        val rest = if (next?.setStartTime != null && set.doneAt < next.setStartTime)
            ((next.setStartTime - set.doneAt) / 1000).toInt().coerceAtLeast(0)
        else set.restSeconds
        set.copy(restSeconds = rest)
    }
}
