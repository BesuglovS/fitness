package ru.besuglovs.fitness.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.besuglovs.fitness.data.PlanWithExercises
import ru.besuglovs.fitness.ui.AppViewModelProvider
import ru.besuglovs.fitness.ui.viewmodel.PlanListViewModel
import ru.besuglovs.fitness.util.formatTimer
import ru.besuglovs.fitness.util.pluralRu
import ru.besuglovs.fitness.util.weightLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanListScreen(
    onBack: () -> Unit,
    onStartGuided: (Long) -> Unit,
    onEditPlan: (Long) -> Unit
) {
    val vm: PlanListViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val plans by vm.plans.collectAsStateWithLifecycle()
    val unfinished by vm.unfinished.collectAsStateWithLifecycle()
    val startedId by vm.startedWorkoutId.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var planToStart by remember { mutableStateOf<PlanWithExercises?>(null) }

    LaunchedEffect(startedId) {
        startedId?.let { id ->
            vm.onStartedHandled()
            onStartGuided(id)
        }
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Тренировка по плану") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEditPlan(0L) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Новый план") }
            )
        }
    ) { padding ->
        if (plans.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Планов пока нет",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Создай план один раз — упражнения, подходы, повторы и вес. " +
                        "Потом останется только выбирать план и отмечать работу и отдых.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (unfinished != null) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "Сначала заверши текущую тренировку",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "На главном экране есть незавершённая тренировка — продолжи или удали её.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Выбери план и нажми ▶. Карточка открывает редактирование.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                items(plans, key = { it.plan.id }) { plan ->
                    PlanCard(
                        plan = plan,
                        canStart = unfinished == null,
                        onEdit = { onEditPlan(plan.plan.id) },
                        onStart = { planToStart = plan }
                    )
                }
            }
        }
    }

    planToStart?.let { plan ->
        AlertDialog(
            onDismissRequest = { planToStart = null },
            title = { Text("Начать тренировку?") },
            text = {
                Text(
                    "«${plan.plan.name}»: ${plan.exercises.size} " +
                        "${pluralRu(plan.exercises.size, "упражнение", "упражнения", "упражнений")}, " +
                        "${plan.totalSets} ${pluralRu(plan.totalSets, "подход", "подхода", "подходов")}, " +
                        "отдых ${formatTimer(plan.plan.restSeconds.toLong())}. " +
                        "Во время тренировки останется только отмечать работу и отдых."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    planToStart = null
                    vm.startPlan(plan)
                }) {
                    Text("Начать")
                }
            },
            dismissButton = {
                TextButton(onClick = { planToStart = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun PlanCard(
    plan: PlanWithExercises,
    canStart: Boolean,
    onEdit: () -> Unit,
    onStart: () -> Unit
) {
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    plan.plan.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append("${plan.exercises.size} ")
                        append(pluralRu(plan.exercises.size, "упражнение", "упражнения", "упражнений"))
                        append(" · ${plan.totalSets} ")
                        append(pluralRu(plan.totalSets, "подход", "подхода", "подходов"))
                        append(" · отдых ${formatTimer(plan.plan.restSeconds.toLong())}")
                        val supersets = plan.orderedExercises
                            .groupBy { it.planExercise.groupIndex }
                            .count { (group, items) -> group > 0 && items.size > 1 }
                        if (supersets > 0) {
                            append(" · $supersets ")
                            append(pluralRu(supersets, "суперсет", "суперсета", "суперсетов"))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    plan.orderedExercises.joinToString(" · ") { item ->
                        val sets = item.plannedSets
                        val reps = sets.map { it.reps }
                        val repsLabel = if (reps.distinct().size == 1) {
                            reps.first().toString()
                        } else {
                            "${reps.min()}–${reps.max()}"
                        }
                        val weights = sets.map { it.weightKg }.filter { it > 0 }
                        val weightPart = when {
                            weights.isEmpty() -> ""
                            weights.distinct().size == 1 -> " / ${weightLabel(weights.first())} кг"
                            else -> " / ${weightLabel(weights.min())}–${weightLabel(weights.max())} кг"
                        }
                        "${item.exerciseName} ${sets.size}×$repsLabel$weightPart"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Изменить план",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onStart, enabled = canStart) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Начать по плану",
                    modifier = Modifier.size(28.dp),
                    tint = if (canStart) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}
