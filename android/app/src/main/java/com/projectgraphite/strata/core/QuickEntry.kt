package com.projectgraphite.strata.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class EntryKind(val label: String) { Task("Task"), Expense("Spending"), Event("Event"), Note("Note"), Bookmark("Link") }

data class QuickEntry(
    val kind: EntryKind,
    val title: String,
    val day: LocalDate? = null,
    val time: LocalTime? = null,
    val endTime: LocalTime? = null,
    val priority: Int = 0,
    val tags: List<String> = emptyList(),
    val amountMinor: Long? = null,
    val currency: String? = null,
    val received: Boolean = false,
    val url: String? = null,
)

private val months = java.time.Month.entries.map { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() }
private val weekdays = DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() }
private val ordinaryWords = setOf("sat", "sun")
private val link = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val twelveHour = Regex("""(\d{1,2})(?::(\d{2}))?(am|pm)""")
private val twentyFourHour = Regex("""(\d{1,2}):(\d{2})""")
private val range = Regex("""(\d{1,2}(?::\d{2})?(?:am|pm)?)[-–](\d{1,2}(?::\d{2})?(?:am|pm)?)""")
private val amount = Regex("""([+-])?([a-z]{3}|[$€£])?(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)([a-z]{3}|[$€£])?""")
private val symbols = mapOf("$" to "USD", "€" to "EUR", "£" to "GBP", "le" to "EGP", "l.e" to "EGP")
private val income = setOf("received", "got", "salary", "refund", "refunded", "earned")

fun readQuickEntry(text: String, now: LocalDateTime, homeCurrency: String, currencies: Set<String>, knownTags: List<String> = emptyList()): QuickEntry {
    link.find(text)?.let { found ->
        val url = found.value.trimEnd('.', ',', ')').let { if (it.startsWith("www.", true)) "https://$it" else it }
        return QuickEntry(EntryKind.Bookmark, text.replace(found.value, "").trim(), url = url)
    }
    if ('\n' in text.trim() || text.length > 140) return QuickEntry(EntryKind.Note, text.trim())

    val words = text.trim().split(Regex("""\s+""")).filter(String::isNotEmpty)
    val money = findAmount(words, homeCurrency, currencies)
    val today = now.toLocalDate()
    val kept = mutableListOf<String>()
    val tags = mutableListOf<String>()
    var day: LocalDate? = null
    var time: LocalTime? = null
    var end: LocalTime? = null
    var priority = 0
    var index = 0
    while (index < words.size) {
        if (money != null && index in money.words) {
            index++
            continue
        }
        val lower = words[index].lowercase()
        val connector = if (lower in setOf("at", "on", "by")) 1 else 0
        val rest = words.drop(index + connector).map(String::lowercase)
        val tag = knownTags.find { "#${it.lowercase()}" == lower }
        val span = range.matchEntire(rest.firstOrNull().orEmpty())?.takeIf { time == null }?.let { readRange(it.groupValues[1], it.groupValues[2]) }
        val clock = if (time == null) readTime(rest.firstOrNull().orEmpty()) else null
        val date = if (day == null) readDate(rest, today, past = money != null) else null
        when {
            tag != null && tag !in tags -> {
                tags += tag
                index++
            }
            priority == 0 && lower in setOf("!1", "!2", "!3") -> {
                priority = lower[1].digitToInt()
                index++
            }
            span != null -> {
                time = span.first
                end = span.second
                index += connector + 1
            }
            clock != null -> {
                time = clock
                index += connector + 1
            }
            date != null -> {
                day = date.first
                if (rest.first() == "tonight" && time == null) time = LocalTime.of(20, 0)
                index += connector + date.second
            }
            else -> {
                kept += words[index]
                index++
            }
        }
    }
    val title = kept.joinToString(" ")
    if (money != null && title.isNotEmpty() && end == null && time == null) {
        return QuickEntry(EntryKind.Expense, title, day = day, tags = tags, amountMinor = money.minor, currency = money.currency, received = money.plus || words.any { it.lowercase() in income })
    }
    if (time != null && day == null) day = if (time > now.toLocalTime()) today else today.plusDays(1)
    return QuickEntry(if (end != null) EntryKind.Event else EntryKind.Task, title, day, time, end, priority, tags)
}

private class FoundAmount(val minor: Long, val currency: String, val words: IntRange, val plus: Boolean)

private fun findAmount(words: List<String>, homeCurrency: String, currencies: Set<String>): FoundAmount? {
    fun currencyOf(text: String?): String? = text?.takeIf(String::isNotEmpty)?.let { symbols[it.lowercase()] ?: it.uppercase().takeIf { code -> code in currencies } }
    for (index in words.indices) {
        val match = amount.matchEntire(words[index].lowercase()) ?: continue
        val (sign, before, number, after) = match.destructured
        if ((before.isNotEmpty() && currencyOf(before) == null) || (after.isNotEmpty() && currencyOf(after) == null)) continue
        val previous = currencyOf(words.getOrNull(index - 1))
        val next = currencyOf(words.getOrNull(index + 1))
        val named = currencyOf(before) ?: currencyOf(after) ?: next ?: previous
        val atEdge = index == 0 || index == words.lastIndex || (index == words.lastIndex - 1 && words.last().lowercase() in setOf("yesterday", "today"))
        if (named == null && sign.isEmpty() && !atEdge) continue
        val currency = named ?: homeCurrency
        val used = when {
            before.isNotEmpty() || after.isNotEmpty() -> index..index
            next != null -> index..index + 1
            previous != null -> index - 1..index
            else -> index..index
        }
        return FoundAmount(Money.typed(number, currency) ?: continue, currency, used, sign == "+").takeIf { it.minor > 0 }
    }
    return null
}

private fun readTime(word: String): LocalTime? {
    if (word == "noon") return LocalTime.NOON
    twelveHour.matchEntire(word)?.let { match ->
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
        return if (hour in 1..12 && minute < 60) LocalTime.of(hour % 12 + if (match.groupValues[3] == "pm") 12 else 0, minute) else null
    }
    return twentyFourHour.matchEntire(word)?.let { match -> runCatching { LocalTime.of(match.groupValues[1].toInt(), match.groupValues[2].toInt()) }.getOrNull() }
}

private fun readRange(from: String, until: String): Pair<LocalTime, LocalTime>? {
    val half = Regex("(am|pm)$").find(until)?.value
    val end = readTime(until) ?: return null
    val start = readTime(from) ?: half?.let { readTime(from + it) } ?: return null
    val earlier = if (start >= end && half == "pm" && !from.endsWith("m")) start.minusHours(12) else start
    return if (earlier < end) earlier to end else null
}

private fun readDate(words: List<String>, today: LocalDate, past: Boolean): Pair<LocalDate, Int>? {
    val first = words.getOrElse(0) { "" }
    val second = words.getOrElse(1) { "" }
    val third = words.getOrElse(2) { "" }
    when (first) {
        "today", "tonight" -> return today to 1
        "tomorrow" -> return today.plusDays(1) to 1
        "yesterday" -> return if (past) today.minusDays(1) to 1 else null
    }
    if (first.length == 10) runCatching { LocalDate.parse(first) }.getOrNull()?.let { return it to 1 }
    if (first == "in" && second.toLongOrNull() in 1L..999L && Regex("(day|week)s?").matches(third)) {
        return today.plusDays(second.toLong() * if (third.startsWith("week")) 7 else 1) to 3
    }
    val skip = if (first == "next") 1 else 0
    val name = if (skip == 1) second else first
    val weekday = if (name.length >= 3 && name !in ordinaryWords) weekdays.indexOfFirst { it.startsWith(name) } else -1
    if (weekday >= 0) {
        val target = DayOfWeek.of(weekday + 1)
        return today.with(if (past) TemporalAdjusters.previousOrSame(target) else if (skip == 1) TemporalAdjusters.next(target) else TemporalAdjusters.nextOrSame(target)) to 1 + skip
    }
    return (dayAndMonth(first, second, today, past) ?: dayAndMonth(second, first, today, past))?.let { it to 2 }
}

private fun dayAndMonth(day: String, month: String, today: LocalDate, past: Boolean): LocalDate? {
    val number = months.indexOfFirst { month.length >= 3 && it.startsWith(month) } + 1
    if (number == 0 || day.toIntOrNull() == null) return null
    val date = runCatching { LocalDate.of(today.year, number, day.toInt()) }.getOrNull() ?: return null
    return when {
        past && date > today -> date.minusYears(1)
        !past && date < today -> date.plusYears(1)
        else -> date
    }
}
