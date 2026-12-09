package com.dayvoice.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
private val longDateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())
private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

fun LocalDate.formatShortDate(): String = format(shortDateFormatter)
fun LocalDate.formatLongDate(): String = format(longDateFormatter)
fun LocalDate.formatMonthYear(): String = format(monthFormatter)
fun LocalDate.formatIso(): String = toString()

fun Long.formatClock(): String =
    LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(this), java.time.ZoneId.systemDefault())
        .format(timeFormatter)

fun String.preview(max: Int = 160): String {
    val clean = replace("\n", " ").trim()
    return if (clean.length <= max) clean else clean.take(max).trimEnd() + "…"
}

fun Int.formatDuration(): String {
    val minutes = this / 60
    val seconds = this % 60
    return "%02d:%02d".format(minutes, seconds)
}

fun greetingForHour(hour: Int): String = when {
    hour < 5 -> "Still awake"
    hour < 12 -> "Good morning"
    hour < 17 -> "Good afternoon"
    hour < 22 -> "Good evening"
    else -> "Winding down"
}
