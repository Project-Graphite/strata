package com.projectgraphite.strata.core

import kotlin.math.abs
import kotlin.math.roundToLong

private val glyphs = mapOf('½' to .5, '⅓' to 1 / 3.0, '⅔' to 2 / 3.0, '¼' to .25, '¾' to .75, '⅛' to .125, '⅜' to .375, '⅝' to .625, '⅞' to .875)
private const val AMOUNT = """(?:\d+\s+\d+/\d+|\d+/\d+|\d+(?:[.,]\d+)?\s?[½⅓⅔¼¾⅛⅜⅝⅞]|\d+(?:[.,]\d+)?|[½⅓⅔¼¾⅛⅜⅝⅞])"""
private val leading = Regex("""^(\s*)($AMOUNT)(?:(\s*[-–]\s*)($AMOUNT))?(?!\d|[.,/]\d|%)""")
private const val CLOSE = .02

private fun amount(text: String): Double {
    val glyph = glyphs[text.last()]
    if (glyph != null) return glyph + (text.dropLast(1).trim().replace(',', '.').toDoubleOrNull() ?: 0.0)
    val parts = text.trim().split(Regex("""\s+"""))
    return parts.sumOf { part -> if ('/' in part) part.split('/').let { (top, bottom) -> top.toDouble() / bottom.toDouble().coerceAtLeast(1.0) } else part.replace(',', '.').toDouble() }
}

private fun written(value: Double): String {
    val whole = value.toLong()
    val rest = value - whole
    if (rest < CLOSE) return whole.toString()
    if (rest > 1 - CLOSE) return (whole + 1).toString()
    if (value < 10) glyphs.entries.firstOrNull { abs(it.value - rest) < CLOSE }?.let { return "${if (whole == 0L) "" else whole.toString()}${it.key}" }
    val places = if (value < 10) 100.0 else 10.0
    return ((value * places).roundToLong() / places).toString().removeSuffix(".0")
}

fun scaled(line: String, by: Double): String {
    if (by == 1.0) return line
    return leading.replace(line) { match ->
        val (space, first, dash, last) = match.destructured
        space + written(amount(first) * by) + if (last.isEmpty()) "" else dash + written(amount(last) * by)
    }
}
