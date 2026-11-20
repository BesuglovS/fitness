package ru.besuglovs.fitness.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDateTime(ts: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(ts))

fun formatDate(ts: Long): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(ts))

fun formatTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

fun formatShortDate(ts: Long): String =
    SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(ts))

fun formatDuration(start: Long, end: Long?): String {
    val ms = (end ?: System.currentTimeMillis()) - start
    val totalSec = (ms / 1000).toInt().coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatTimer(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%d:%02d".format(m, s)
}

fun formatGap(seconds: Long): String {
    if (seconds < 60) return "$seconds сек"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "${h} ч ${m} мин" else "${m} мин"
}

fun weightLabel(w: Double?): String =
    if (w == null) "-" else if (w % 1.0 == 0.0) w.toInt().toString() else w.toString()

/** Русская форма множественного числа: 1 подход, 2 подхода, 5 подходов. */
fun pluralRu(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

fun epley1rm(weight: Double, reps: Int): Double =
    if (reps <= 1) weight else weight * (1.0 + reps / 30.0)
