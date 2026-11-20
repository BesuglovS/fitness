package ru.besuglovs.fitness.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val notes: String = "",
    val isCircuit: Boolean = false,
    val isWalk: Boolean = false,
    val isGuided: Boolean = false,
    val sessionJson: String? = null,
    val pausedAt: Long? = null
)
