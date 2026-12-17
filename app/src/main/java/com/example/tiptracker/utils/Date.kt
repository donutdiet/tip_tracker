package com.example.tiptracker.utils

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

// Force UTC to match how DatePicker handles time
fun convertMillisToDate(millis: Long): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    return formatter.format(Date(millis))
}

fun convertDateToMillis(date: String): Long {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    return try {
        parser.parse(date)?.time
    } catch (_: Exception) {
        null
    } ?: System.currentTimeMillis()
}

// yyyy-MM-dd to MMMM dd, yyyy
fun formatDateForDisplay(dateString: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
            isLenient = false
        }
        val formatter = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault())
        val parsedDate = parser.parse(dateString) ?: return dateString
        formatter.format(parsedDate)
    } catch (_: Exception) {
        dateString
    }
}
// yyyy-MM-dd to MM/dd/yy: always 8 characters, so dates line up in a list
fun formatDateNumeric(dateString: String): String = try {
    LocalDate.parse(dateString).format(DateTimeFormatter.ofPattern("MM/dd/yy"))
} catch (_: Exception) {
    dateString
}

// How long ago [millis] was, briefly: "today", "5d", "2w", "3mo", "2yr"
fun formatAgeShort(millis: Long, now: Long = System.currentTimeMillis()): String = ageShort(
    ChronoUnit.DAYS.between(
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
        java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    )
)

// How long ago the yyyy-MM-dd [dateString] was, the same way: "today", "5d", "2w", "3mo", "2yr"
fun formatDateAgeShort(dateString: String, today: LocalDate = LocalDate.now()): String = try {
    ageShort(ChronoUnit.DAYS.between(LocalDate.parse(dateString), today))
} catch (_: Exception) {
    dateString
}

private fun ageShort(days: Long): String {
    val d = days.coerceAtLeast(0)
    return when {
        d == 0L -> "today"
        d < 14 -> "${d}d"
        d < 60 -> "${d / 7}w"
        d < 365 -> "${d / 30}mo"
        else -> "${d / 365}yr"
    }
}

// When [millis] was, as a short date: "Nov 28", with the year if it isn't this year
fun formatShortDate(millis: Long, locale: Locale = Locale.getDefault(), now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    val date = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val thisYear = java.time.Instant.ofEpochMilli(now).atZone(zone).year
    val pattern = if (date.year == thisYear) "MMM d" else "MMM d, yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

// The day [millis] was on: "Today", "Yesterday", or a short date like "Nov 28"
fun formatDayLabel(millis: Long, locale: Locale = Locale.getDefault(), now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (ChronoUnit.DAYS.between(day, today)) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> formatShortDate(millis, locale, now)
    }
}

// How many days ago a moment was: "today", "yesterday", "12 days ago"
fun formatDaysAgo(millis: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    fun day(at: Long) = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return when (val days = ChronoUnit.DAYS.between(day(millis), day(now))) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$days days ago"
    }
}

// yyyy-MM-dd to how long ago it was: "Today", "Yesterday", "3 days ago", "2 weeks ago", ...
fun formatDateRelative(dateString: String, today: LocalDate = LocalDate.now()): String {
    val date = try {
        LocalDate.parse(dateString)
    } catch (_: Exception) {
        return dateString
    }
    val days = ChronoUnit.DAYS.between(date, today)
    fun ago(count: Long, unit: String) = if (count == 1L) "1 $unit ago" else "$count ${unit}s ago"
    return when {
        days < 0 -> formatDateForDisplay(dateString)
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7 -> ago(days, "day")
        days < 30 -> ago(days / 7, "week")
        days < 365 -> ago(ChronoUnit.MONTHS.between(date, today).coerceAtLeast(1), "month")
        else -> ago(ChronoUnit.YEARS.between(date, today), "year")
    }
}
