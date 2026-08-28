package ru.besuglovs.fitness.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.besuglovs.fitness.data.HeartRateSample
import ru.besuglovs.fitness.ui.AppViewModelProvider
import ru.besuglovs.fitness.ui.components.HeartRateWidget
import ru.besuglovs.fitness.ui.components.LineChart
import ru.besuglovs.fitness.ui.viewmodel.WalkPhase
import ru.besuglovs.fitness.ui.viewmodel.WalkSpeedType
import ru.besuglovs.fitness.ui.viewmodel.WalkViewModel
import ru.besuglovs.fitness.util.formatTimer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalkScreen(
    onFinish: () -> Unit,
    onExit: () -> Unit
) {
    val vm: WalkViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val phase by vm.phase.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val exited by vm.exited.collectAsStateWithLifecycle()
    val resumeGap by vm.resumeGapSeconds.collectAsStateWithLifecycle()

    if (saved || exited) {
        onExit()
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Японская ходьба") },
                navigationIcon = {
                    IconButton(onClick = { vm.saveAndExit() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Выход")
                    }
                }
            )
        }
    ) { padding ->
        if (resumeGap != null) {
            ResumeGapDialog(
                gapSeconds = resumeGap!!,
                onConfirm = { countAsRest -> vm.onResumeGapDecided(countAsRest) }
            )
        }
        when (phase) {
            WalkPhase.SETUP -> WalkSetup(vm, Modifier.fillMaxSize().padding(padding))
            WalkPhase.WALKING -> WalkTraining(vm, Modifier.fillMaxSize().padding(padding))
        }
    }
}

@Composable
private fun ResumeGapDialog(gapSeconds: Long, onConfirm: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onConfirm(false) },
        title = { Text("Перерыв в тренировке") },
        text = { Text("С момента выхода прошло ${formatTimer(gapSeconds)}. Засчитать это время как паузу?") },
        confirmButton = {
            TextButton(onClick = { onConfirm(true) }) { Text("Да, как паузу") }
        },
        dismissButton = {
            TextButton(onClick = { onConfirm(false) }) { Text("Нет") }
        }
    )
}

@Composable
private fun WalkSetup(vm: WalkViewModel, modifier: Modifier = Modifier) {
    val slow by vm.slowSpeedText.collectAsStateWithLifecycle()
    val fast by vm.fastSpeedText.collectAsStateWithLifecycle()
    val interval by vm.intervalText.collectAsStateWithLifecycle()
    val startType by vm.startType.collectAsStateWithLifecycle()

    val hrBpm by vm.heartRateBpm.collectAsStateWithLifecycle()
    val hrStatus by vm.heartRateStatus.collectAsStateWithLifecycle()
    val hrName by vm.heartRateDeviceName.collectAsStateWithLifecycle()
    val hrRecorded by vm.heartRateRecorded.collectAsStateWithLifecycle()
    val hrDevices by vm.heartRateDevices.collectAsStateWithLifecycle()

    val slowVal = slow.replace(',', '.').toDoubleOrNull()
    val fastVal = fast.replace(',', '.').toDoubleOrNull()
    val intervalVal = interval.toIntOrNull()
    val valid = slowVal != null && slowVal > 0 &&
        fastVal != null && fastVal > 0 &&
        intervalVal != null && intervalVal in 10..3600 &&
        (fastVal ?: 0.0) > (slowVal ?: 0.0)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HeartRateWidget(
            bpm = hrBpm,
            status = hrStatus,
            deviceName = hrName,
            recordedCount = hrRecorded,
            devices = hrDevices,
            onConnect = vm::connectHeartRate,
            onDisconnect = vm::disconnectHeartRate,
            onSelectDevice = vm::selectHeartRateDevice,
            onScanAgain = vm::scanHeartRateDevices,
            onForget = vm::forgetHeartRateDevice,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Японская ходьба чередует интервалы медленной и быстрой ходьбы. " +
                "Переключайте интервалы вручную, ориентируясь на указанное время.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = slow,
            onValueChange = vm::updateSlowSpeed,
            label = { Text("Медленная скорость, км/ч") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = fast,
            onValueChange = vm::updateFastSpeed,
            label = { Text("Быстрая скорость, км/ч") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = interval,
            onValueChange = vm::updateInterval,
            label = { Text("Время одного интервала, сек") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Начать с интервала",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = startType == WalkSpeedType.FAST,
                onClick = { vm.setStartType(WalkSpeedType.FAST) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text("Быстрого")
            }
            SegmentedButton(
                selected = startType == WalkSpeedType.SLOW,
                onClick = { vm.setStartType(WalkSpeedType.SLOW) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text("Медленного")
            }
        }
        if (slowVal != null && fastVal != null && fastVal <= slowVal) {
            Text(
                "Быстрая скорость должна быть больше медленной.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = { vm.startWalking() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Начать ходьбу", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun WalkTraining(vm: WalkViewModel, modifier: Modifier = Modifier) {
    val index by vm.intervalIndex.collectAsStateWithLifecycle()
    val type by vm.currentType.collectAsStateWithLifecycle()
    val slow by vm.slowSpeed.collectAsStateWithLifecycle()
    val fast by vm.fastSpeed.collectAsStateWithLifecycle()
    val interval by vm.intervalSeconds.collectAsStateWithLifecycle()
    val elapsed by vm.currentElapsed.collectAsStateWithLifecycle()
    val total by vm.totalElapsed.collectAsStateWithLifecycle()
    val paused by vm.paused.collectAsStateWithLifecycle()
    val autoSwitch by vm.autoSwitch.collectAsStateWithLifecycle()
    val intervals by vm.intervals.collectAsStateWithLifecycle()

    val hrBpm by vm.heartRateBpm.collectAsStateWithLifecycle()
    val hrStatus by vm.heartRateStatus.collectAsStateWithLifecycle()
    val hrName by vm.heartRateDeviceName.collectAsStateWithLifecycle()
    val hrRecorded by vm.heartRateRecorded.collectAsStateWithLifecycle()
    val hrDevices by vm.heartRateDevices.collectAsStateWithLifecycle()
    val currentIntervalHr by vm.currentIntervalHeartRateSamples.collectAsStateWithLifecycle()

    var selectedInterval by remember { mutableStateOf<ru.besuglovs.fitness.ui.viewmodel.WalkInterval?>(null) }
    var editingCurrentSpeed by remember { mutableStateOf(false) }
    var speedInterval by remember { mutableStateOf<ru.besuglovs.fitness.ui.viewmodel.WalkInterval?>(null) }

    val speed = if (type == WalkSpeedType.SLOW) slow else fast
    val overTarget = elapsed > interval
    val progress = (elapsed.toFloat() / interval).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HeartRateWidget(
            bpm = hrBpm,
            status = hrStatus,
            deviceName = hrName,
            recordedCount = hrRecorded,
            devices = hrDevices,
            onConnect = vm::connectHeartRate,
            onDisconnect = vm::disconnectHeartRate,
            onSelectDevice = vm::selectHeartRateDevice,
            onScanAgain = vm::scanHeartRateDevices,
                onForget = vm::forgetHeartRateDevice,
                bpmTextStyle = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth()
            )

        Card(modifier = Modifier.fillMaxWidth()) {
            CurrentSetHrChart(
                samples = currentIntervalHr,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "Интервал $index",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (type == WalkSpeedType.SLOW) "МЕДЛЕННО" else "БЫСТРО",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (type == WalkSpeedType.SLOW) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                )
                Text(
                    "Цель: ${speed} км/ч  (нажмите, чтобы изменить)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.clickable { editingCurrentSpeed = true }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    formatTimer(elapsed),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 220.sp,
                        lineHeight = 220.sp
                    ),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (overTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ориентир: ${formatTimer(interval.toLong())}" +
                        if (overTarget) " · превышено на ${formatTimer(elapsed - interval)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Общее время: ${formatTimer(total)}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (autoSwitch) "Авто по времени" else "Вручную",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = autoSwitch, onCheckedChange = vm::setAutoSwitch)
                }
                Text(
                    "Интервалов: ${intervals.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = { vm.switchInterval() },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Сменить интервал", style = MaterialTheme.typography.titleMedium)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { vm.togglePause() },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Icon(
                    if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(if (paused) "Продолжить" else "Пауза")
            }
            OutlinedButton(
                onClick = { vm.finishWorkout() },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Text("Завершить")
            }
        }

        if (intervals.isNotEmpty()) {
            Text(
                "Завершённые этапы",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Темп", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
                Text("Время", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text("Скорость", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text("мин", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text("ср", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text("макс", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                intervals.forEach { iv ->
                    IntervalRow(
                        interval = iv,
                        onClick = { if (vm.heartRateSamplesForInterval(iv).isNotEmpty()) selectedInterval = iv },
                        onSpeedClick = { speedInterval = iv }
                    )
                }
            }
        }
    }

    selectedInterval?.let { iv ->
        IntervalHrDialog(
            interval = iv,
            samples = vm.heartRateSamplesForInterval(iv),
            onDismiss = { selectedInterval = null }
        )
    }

    if (editingCurrentSpeed) {
        SpeedEditDialog(
            initial = (if (type == WalkSpeedType.SLOW) slow else fast).toString(),
            title = "Скорость текущего интервала",
            onConfirm = { value ->
                vm.updateCurrentSpeed(value)
                editingCurrentSpeed = false
            },
            onDismiss = { editingCurrentSpeed = false }
        )
    }

    speedInterval?.let { iv ->
        SpeedEditDialog(
            initial = iv.speedKmh.toString(),
            title = "Скорость интервала",
            onConfirm = { value ->
                vm.updateIntervalSpeed(iv.startTime, value)
                speedInterval = null
            },
            onDismiss = { speedInterval = null }
        )
    }
}

@Composable
private fun SpeedEditDialog(
    initial: String,
    title: String,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val value = text.replace(',', '.').toDoubleOrNull()
    val valid = value != null && value > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                label = { Text("Скорость, км/ч") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { value?.let { onConfirm(it) } }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun IntervalRow(
    interval: ru.besuglovs.fitness.ui.viewmodel.WalkInterval,
    onClick: () -> Unit,
    onSpeedClick: () -> Unit
) {
    val hasHr = interval.minHeartRate != null || interval.avgHeartRate != null || interval.maxHeartRate != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(
                if (hasHr) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (interval.type == WalkSpeedType.SLOW) "Медл." else "Быстр.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (interval.type == WalkSpeedType.SLOW) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.width(64.dp)
        )
        Text(
            formatTimer(interval.durationSeconds.toLong()),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            "${interval.speedKmh} км/ч",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).clickable { onSpeedClick() }
        )
        Text(
            interval.minHeartRate?.toString() ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End
        )
        Text(
            interval.avgHeartRate?.toString() ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End
        )
        Text(
            interval.maxHeartRate?.toString() ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun IntervalHrDialog(
    interval: ru.besuglovs.fitness.ui.viewmodel.WalkInterval,
    samples: List<HeartRateSample>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
        title = {
            Text(
                if (interval.type == WalkSpeedType.SLOW) "Медленный интервал" else "Быстрый интервал" +
                    " · ${formatTimer(interval.durationSeconds.toLong())}"
            )
        },
        text = {
            if (samples.isEmpty()) {
                Text("Нет данных о пульсе для этого интервала.")
            } else {
                val first = samples.first().timestamp
                val values = samples.map { it.bpm.toFloat() }
                val labels = samples.map {
                    val sec = (it.timestamp - first) / 1000
                    val m = sec / 60
                    val s = sec % 60
                    if (m > 0) "${m}м${s.toString().padStart(2, '0')}" else "${s}с"
                }
                LineChart(values = values, xLabels = labels)
            }
        }
    )
}
