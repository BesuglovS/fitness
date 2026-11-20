package ru.besuglovs.fitness.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.besuglovs.fitness.ui.AppViewModelProvider
import ru.besuglovs.fitness.ui.components.HeartRateWidget
import ru.besuglovs.fitness.ui.components.KeepScreenOn
import ru.besuglovs.fitness.ui.viewmodel.GuidedPhase
import ru.besuglovs.fitness.ui.viewmodel.GuidedWorkoutViewModel
import ru.besuglovs.fitness.util.formatTimer

private val GuidedWorkBg = Color(0xFFE8F5E9)
private val GuidedRestBg = Color(0xFFFFF9C4)
private val GuidedRestOverdueBg = Color(0xFFFFEBEE)
private val GuidedRestOverdue = Color(0xFFE53935)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidedWorkoutScreen(onFinish: () -> Unit, onExit: () -> Unit) {
    val vm: GuidedWorkoutViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val planName by vm.planName.collectAsStateWithLifecycle()
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    val exerciseIndex by vm.exerciseIndex.collectAsStateWithLifecycle()
    val setIndex by vm.setIndex.collectAsStateWithLifecycle()
    val phase by vm.phase.collectAsStateWithLifecycle()
    val workElapsed by vm.workElapsed.collectAsStateWithLifecycle()
    val restElapsed by vm.restElapsed.collectAsStateWithLifecycle()
    val workPaused by vm.workPaused.collectAsStateWithLifecycle()
    val pauseElapsed by vm.pauseElapsed.collectAsStateWithLifecycle()
    val weightText by vm.weightText.collectAsStateWithLifecycle()
    val repsText by vm.repsText.collectAsStateWithLifecycle()
    val completed by vm.completed.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val exited by vm.exited.collectAsStateWithLifecycle()
    val heartRateBpm by vm.heartRateBpm.collectAsStateWithLifecycle()
    val heartRateStatus by vm.heartRateStatus.collectAsStateWithLifecycle()
    val heartRateDeviceName by vm.heartRateDeviceName.collectAsStateWithLifecycle()
    val heartRateRecorded by vm.heartRateRecorded.collectAsStateWithLifecycle()
    val heartRateDevices by vm.heartRateDevices.collectAsStateWithLifecycle()

    var showFinishConfirm by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }

    KeepScreenOn()

    LaunchedEffect(saved) {
        if (saved) onFinish()
    }
    LaunchedEffect(exited) {
        if (exited) onExit()
    }

    BackHandler { showExitConfirm = true }

    val exercise = exercises.getOrNull(exerciseIndex)
    val totalSets = exercises.sumOf { it.plannedSets.size }
    val isLastSet = vm.isLastSet()
    val overdue = phase == GuidedPhase.REST && restElapsed > vm.restLimitSeconds

    val backgroundColor = when (phase) {
        GuidedPhase.READY -> MaterialTheme.colorScheme.surface
        GuidedPhase.WORK -> GuidedWorkBg
        GuidedPhase.REST -> if (overdue) GuidedRestOverdueBg else GuidedRestBg
    }
    GuidedStatusBarForBackground(backgroundColor)

    Scaffold(
        containerColor = backgroundColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = backgroundColor),
                title = {
                    Text(
                        planName,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { showExitConfirm = true }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Выйти")
                    }
                },
                actions = {
                    if (completed.isNotEmpty()) {
                        TextButton(onClick = { showFinishConfirm = true }) {
                            Text("Завершить")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (error != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error.orEmpty(), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onExit) { Text("Назад") }
                }
            }
            return@Scaffold
        }
        if (!loaded || exercise == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            HeartRateWidget(
                bpm = heartRateBpm,
                status = heartRateStatus,
                deviceName = heartRateDeviceName,
                recordedCount = heartRateRecorded,
                devices = heartRateDevices,
                onConnect = vm::connectHeartRate,
                onDisconnect = vm::disconnectHeartRate,
                onSelectDevice = vm::selectHeartRateDevice,
                onScanAgain = vm::scanHeartRateDevices,
                onForget = vm::forgetHeartRateDevice,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val groupMembers = if (exercise.groupIndex > 0) {
                        exercises.filter { it.groupIndex == exercise.groupIndex }
                    } else {
                        emptyList()
                    }
                    val groupPosition = groupMembers.indexOfFirst {
                        it.exerciseId == exercise.exerciseId
                    } + 1
                    Text(
                        if (groupMembers.size > 1) {
                            "Суперсет ${exercise.groupIndex} · $groupPosition из ${groupMembers.size}"
                        } else {
                            "Упражнение ${exerciseIndex + 1} из ${exercises.size}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Подход ${setIndex + 1} из ${exercise.plannedSets.size}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { if (totalSets == 0) 0f else completed.size.toFloat() / totalSets },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.weight(1f))
                Text(
                    exercise.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
                if (exercise.muscleGroup.isNotBlank()) {
                    Text(
                        exercise.muscleGroup,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))

                TargetCard(
                    phase = phase,
                    weightText = weightText,
                    repsText = repsText,
                    onWeightMinus = { vm.changeWeight(-2.5) },
                    onWeightPlus = { vm.changeWeight(2.5) },
                    onRepsMinus = { vm.changeReps(-1) },
                    onRepsPlus = { vm.changeReps(1) }
                )

                Spacer(Modifier.height(12.dp))

                TimerCard(
                    phase = phase,
                    workElapsed = workElapsed,
                    restElapsed = restElapsed,
                    restLimit = vm.restLimitSeconds,
                    overdue = overdue,
                    paused = workPaused,
                    pauseElapsed = pauseElapsed,
                    onTogglePause = vm::toggleWorkPause
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    vm.nextStepLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
            }

            Button(
                onClick = {
                    when (phase) {
                        GuidedPhase.READY -> vm.startSet()
                        GuidedPhase.WORK -> vm.completeSet()
                        GuidedPhase.REST -> {
                            if (isLastSet) showFinishConfirm = true else vm.nextSet()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(64.dp)
            ) {
                Text(
                    text = when (phase) {
                        GuidedPhase.READY -> "Начать подход"
                        GuidedPhase.WORK -> "Закончить подход"
                        GuidedPhase.REST -> if (isLastSet) "Завершить тренировку" else "Начать следующий подход"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text("Завершить тренировку?") },
            text = {
                Text(
                    if (completed.isEmpty()) "Подходов ещё не записано. Всё равно завершить?"
                    else "Будет сохранено подходов: ${completed.size}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showFinishConfirm = false
                    vm.finishWorkout()
                }) {
                    Text("Завершить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirm = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Выйти из тренировки?") },
            text = { Text("Записанные подходы сохранятся, и ты сможешь продолжить с главного экрана.") },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    vm.saveAndExit()
                }) {
                    Text("Выйти")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Продолжить тренировку")
                }
            }
        )
    }
}

@Composable
private fun TargetCard(
    phase: GuidedPhase,
    weightText: String,
    repsText: String,
    onWeightMinus: () -> Unit,
    onWeightPlus: () -> Unit,
    onRepsMinus: () -> Unit,
    onRepsPlus: () -> Unit
) {
    val editEnabled = phase != GuidedPhase.REST
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepperValue(
                label = "Вес, кг",
                value = if (weightText.isBlank()) "0" else weightText,
                enabled = editEnabled,
                onMinus = onWeightMinus,
                onPlus = onWeightPlus
            )
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
                    .size(width = 1.dp, height = 44.dp)
            )
            StepperValue(
                label = "Повторы",
                value = repsText.ifBlank { "—" },
                enabled = editEnabled,
                onMinus = onRepsMinus,
                onPlus = onRepsPlus
            )
        }
    }
}

@Composable
private fun StepperValue(
    label: String,
    value: String,
    enabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMinus, enabled = enabled) {
                Icon(Icons.Filled.Remove, contentDescription = "Меньше")
            }
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.size(width = 76.dp, height = 34.dp)
            )
            IconButton(onClick = onPlus, enabled = enabled) {
                Icon(Icons.Filled.Add, contentDescription = "Больше")
            }
        }
    }
}

@Composable
private fun TimerCard(
    phase: GuidedPhase,
    workElapsed: Long,
    restElapsed: Long,
    restLimit: Int,
    overdue: Boolean,
    paused: Boolean,
    pauseElapsed: Long,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                when (phase) {
                    GuidedPhase.READY -> "Готов к подходу"
                    GuidedPhase.WORK -> if (paused) "Пауза" else "Работа"
                    GuidedPhase.REST -> "Отдых"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = when (phase) {
                    GuidedPhase.READY -> "—"
                    GuidedPhase.WORK -> formatTimer(workElapsed)
                    GuidedPhase.REST -> formatTimer(restElapsed)
                },
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = if (overdue) GuidedRestOverdue else MaterialTheme.colorScheme.onSurface
            )
            if (phase == GuidedPhase.REST) {
                Text(
                    if (overdue) "Отдых затянулся — можно начинать"
                    else "Цель ${formatTimer(restLimit.toLong())} · нажми, когда будешь готов",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdue) GuidedRestOverdue else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (phase == GuidedPhase.WORK && paused) {
                Text(
                    "Пауза ${formatTimer(pauseElapsed)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (phase == GuidedPhase.READY) {
                Text(
                    "Нажми «Начать подход», когда будешь готов",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Время подхода идёт",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (phase == GuidedPhase.WORK) {
                TextButton(onClick = onTogglePause) {
                    Icon(
                        if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (paused) "Продолжить" else "Пауза")
                }
            }
        }
    }
}

@Composable
private fun GuidedStatusBarForBackground(backgroundColor: Color) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = (view.context as Activity).window
    val controller = WindowCompat.getInsetsController(window, view)
    val lightStatusBars = backgroundColor.luminance() > 0.5f

    DisposableEffect(backgroundColor) {
        val previousLight = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = lightStatusBars
        onDispose {
            controller.isAppearanceLightStatusBars = previousLight
        }
    }
}
