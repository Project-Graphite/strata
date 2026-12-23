package com.projectgraphite.strata.core

import android.text.format.DateFormat
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Days {
    @Volatile
    var zone: ZoneId = ZoneId.systemDefault()

    @Volatile
    var twelveHour = false

    @Volatile
    var weekStart: DayOfWeek = DayOfWeek.MONDAY

    private val weekday = pattern("EEE")
    private val dayMonth = pattern("d MMM")
    private val dayMonthYear = pattern("d MMM yyyy")
    private val full = pattern("EEEE, d MMMM")
    private val short = pattern("EEE d MMM")
    private val monthYear = pattern("MMMM yyyy")
    private val twelve = pattern("h:mm a")
    private val twentyFour = pattern("H:mm")

    fun apply(zoneName: String, format: String, weekStart: Int, context: android.content.Context) {
        zone = runCatching { ZoneId.of(zoneName) }.getOrDefault(ZoneId.systemDefault())
        twelveHour = if (format == "auto") !DateFormat.is24HourFormat(context) else format == "12h"
        this.weekStart = DayOfWeek.of(if (weekStart == 0) 7 else weekStart)
    }

    fun today(): LocalDate = LocalDate.now(zone)

    fun now(): ZonedDateTime = ZonedDateTime.now(zone)

    fun day(text: String): LocalDate = LocalDate.parse(text.take(10))

    fun local(text: String): LocalDateTime = if (text.length <= 10) LocalDate.parse(text).atStartOfDay() else LocalDateTime.ofInstant(Instant.parse(text), zone)

    fun label(day: LocalDate, today: LocalDate = today()): String = when (val away = ChronoUnit.DAYS.between(today, day)) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> if (away in 2..6) weekday.format(day) else (if (day.year == today.year) dayMonth else dayMonthYear).format(day)
    }

    fun label(day: String): String = label(day(day))

    fun due(day: String, time: String?): String = if (time == null) label(day) else "${label(day)} ${clock(LocalTime.parse(time))}"

    fun full(day: LocalDate): String = full.format(day)

    fun short(day: LocalDate): String = short.format(day)

    fun span(first: LocalDate, last: LocalDate): String = "${if (first.month == last.month) first.dayOfMonth else dayMonth.format(first)} to ${dayMonth.format(last)}"

    fun weekday(day: LocalDate): String = weekday.format(day)

    fun month(month: YearMonth): String = monthYear.format(month)

    fun clock(time: LocalTime): String = (if (twelveHour) twelve else twentyFour).format(time)

    fun moment(text: String): String {
        val at = local(text)
        val passed = Duration.between(at, LocalDateTime.now(zone))
        return when {
            passed.isNegative || passed.toDays() > 6 -> label(at.toLocalDate())
            passed.toMinutes() < 1 -> "Just now"
            passed.toMinutes() < 60 -> "${passed.toMinutes()} min ago"
            at.toLocalDate() == today() -> clock(at.toLocalTime())
            else -> "${label(at.toLocalDate())} ${clock(at.toLocalTime())}"
        }
    }

    fun until(at: LocalDateTime, now: LocalDateTime = LocalDateTime.now(zone)): String {
        val left = Duration.between(now, at)
        return when {
            left.isNegative -> "Now"
            left.toMinutes() < 60 -> "in ${left.toMinutes() + 1} min"
            left.toHours() < 12 -> "in ${left.toHours()} h ${(left.toMinutes() % 60).let { if (it == 0L) "" else "$it min" }}".trim()
            else -> label(at.toLocalDate(), now.toLocalDate())
        }
    }

    private fun pattern(text: String) = DateTimeFormatter.ofPattern(text, Locale.ENGLISH)
}
