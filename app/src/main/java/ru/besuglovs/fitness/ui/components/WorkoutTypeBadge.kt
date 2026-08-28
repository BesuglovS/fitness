package ru.besuglovs.fitness.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

enum class WorkoutKind { NORMAL, CIRCUIT, WALK }

fun workoutKind(isCircuit: Boolean, isWalk: Boolean): WorkoutKind =
    when {
        isWalk -> WorkoutKind.WALK
        isCircuit -> WorkoutKind.CIRCUIT
        else -> WorkoutKind.NORMAL
    }

@Composable
fun WorkoutTypeBadge(isCircuit: Boolean, isWalk: Boolean, modifier: Modifier = Modifier) {
    val kind = workoutKind(isCircuit, isWalk)
    val (icon, label) = when (kind) {
        WorkoutKind.NORMAL -> Icons.Filled.FitnessCenter to "Обычная"
        WorkoutKind.CIRCUIT -> Icons.Filled.Repeat to "Круговая"
        WorkoutKind.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk to "Японская"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}
