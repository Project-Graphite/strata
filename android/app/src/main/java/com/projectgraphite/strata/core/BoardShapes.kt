package com.projectgraphite.strata.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull

data class BoardShape(
    val id: String,
    val type: String,
    val frame: Rect,
    val angle: Float,
    val stroke: String?,
    val fill: String?,
    val solid: Boolean,
    val strokeWidth: Float,
    val strokeStyle: String,
    val opacity: Float,
    val rounded: Boolean,
    val points: List<Offset>,
    val text: String,
    val fontSize: Float,
    val lineHeight: Float,
    val monospace: Boolean,
    val align: String,
    val fileId: String?,
    val startHead: String?,
    val endHead: String?,
) {
    val bounds: Rect
        get() {
            val center = frame.center
            return around(points.ifEmpty { listOf(frame.topLeft, frame.topRight, frame.bottomRight, frame.bottomLeft) }.map { it.turned(center, angle) })
        }
}

data class BoardView(val scale: Float, val offset: Offset) {
    fun zoomed(by: Float, at: Offset, pan: Offset): BoardView {
        val next = (scale * by).coerceIn(LEAST_ZOOM, MOST_ZOOM)
        return BoardView(next, at + pan - (at - offset) * (next / scale))
    }

    fun shows(bounds: Rect, screen: Size) = Rect((Offset.Zero - offset) / scale, screen / scale).overlaps(bounds.inflate(MARGIN))
}

private const val LEAST_ZOOM = .04f
private const val MOST_ZOOM = 12f
private const val MARGIN = 24f

private val lined = setOf("line", "arrow", "freedraw")

private fun Offset.turned(around: Offset, angle: Float): Offset {
    if (angle == 0f) return this
    val away = this - around
    return around + Offset(away.x * cos(angle) - away.y * sin(angle), away.x * sin(angle) + away.y * cos(angle))
}

private fun around(points: List<Offset>) = Rect(points.minOf(Offset::x), points.minOf(Offset::y), points.maxOf(Offset::x), points.maxOf(Offset::y))

private fun JsonObject.number(name: String): Float? = (this[name] as? JsonPrimitive)?.floatOrNull

fun readShapes(elements: List<JsonObject>): List<BoardShape> = elements
    .filter { (it["isDeleted"] as? JsonPrimitive)?.booleanOrNull != true && it.number("x") != null && it.number("y") != null }
    .sortedBy { it.text("index").orEmpty() }
    .map { element ->
        val corner = Offset(element.number("x")!!, element.number("y")!!)
        val points = if (element.text("type") in lined) (element["points"] as? JsonArray).orEmpty().mapNotNull { point -> (point as? JsonArray)?.map { (it as? JsonPrimitive)?.floatOrNull ?: 0f }?.takeIf { it.size >= 2 }?.let { corner + Offset(it[0], it[1]) } } else emptyList()
        BoardShape(
            id = element.text("id").orEmpty(),
            type = element.text("type").orEmpty(),
            frame = if (points.isEmpty()) Rect(corner, Size(abs(element.number("width") ?: 0f), abs(element.number("height") ?: 0f))) else around(points),
            angle = element.number("angle") ?: 0f,
            stroke = element.text("strokeColor").takeIf { it != "transparent" },
            fill = element.text("backgroundColor").takeIf { it != "transparent" },
            solid = element.text("fillStyle") == "solid",
            strokeWidth = element.number("strokeWidth") ?: 1f,
            strokeStyle = element.text("strokeStyle") ?: "solid",
            opacity = (element.number("opacity") ?: 100f) / 100f,
            rounded = element["roundness"] is JsonObject,
            points = points,
            text = element.text("text") ?: element.text("name").orEmpty(),
            fontSize = element.number("fontSize") ?: 20f,
            lineHeight = element.number("lineHeight") ?: 1.25f,
            monospace = element.number("fontFamily") == 3f || element.number("fontFamily") == 8f,
            align = element.text("textAlign") ?: "left",
            fileId = element.text("fileId"),
            startHead = element.text("startArrowhead"),
            endHead = element.text("endArrowhead"),
        )
    }

fun List<BoardShape>.bounds(): Rect? = map(BoardShape::bounds).reduceOrNull { all, next -> Rect(min(all.left, next.left), min(all.top, next.top), maxOf(all.right, next.right), maxOf(all.bottom, next.bottom)) }

fun Rect.fitted(screen: Size, margin: Float, most: Float): BoardView {
    val scale = min((screen.width - margin * 2) / width.coerceAtLeast(1f), (screen.height - margin * 2) / height.coerceAtLeast(1f)).coerceIn(LEAST_ZOOM, most)
    return BoardView(scale, screen.center - center * scale)
}

fun darkened(red: Float, green: Float, blue: Float): Triple<Float, Float, Float> {
    val (r, g, b) = listOf(red, green, blue).map { .93f - .86f * it }
    return Triple((-.574f * r + 1.43f * g + .144f * b).coerceIn(0f, 1f), (.426f * r + .43f * g + .144f * b).coerceIn(0f, 1f), (.426f * r + 1.43f * g - .856f * b).coerceIn(0f, 1f))
}
