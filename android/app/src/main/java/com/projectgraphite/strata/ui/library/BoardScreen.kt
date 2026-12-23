package com.projectgraphite.strata.ui.library

import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.BoardShape
import com.projectgraphite.strata.core.BoardView
import com.projectgraphite.strata.core.bounds
import com.projectgraphite.strata.core.darkened
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.fitted
import com.projectgraphite.strata.core.readShapes
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.pin
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.model.updateNote
import com.projectgraphite.strata.ui.Bar
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.watch
import java.io.IOException
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun BoardScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val note = data(Resources.note(id))
    val board by watch(Resources.board(id))
    val shapes = remember(board.data) { board.data?.let { readShapes(it.elements).map(::Drawn) } }
    val pictures = remember { mutableStateMapOf<String, ImageBitmap>() }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var moved by remember { mutableStateOf<BoardView?>(null) }
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val fit = remember(shapes, screen) { shapes?.map(Drawn::shape)?.bounds()?.takeIf { screen != IntSize.Zero }?.fitted(screen.toSize(), 48f, 3f) }
    val address = "/boards/${note?.slug?.ifEmpty { null } ?: core.store.resolve(id)}"
    LaunchedEffect(shapes) {
        shapes?.mapNotNull { it.shape.fileId }?.distinct()?.filter { it !in pictures }?.forEach { fileId ->
            try {
                Pictures.load(context, "/notes/$id/files/$fileId")?.let { pictures[fileId] = it }
            } catch (_: IOException) {
                return@LaunchedEffect
            } catch (_: ApiException) {
                return@forEach
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(note?.name ?: "Board") {
            IconAction(Icons.open, "Edit on the web", { context.browse(address) })
            if (note != null) IconAction(Icons.more, "More", { menu = true })
        }
        Box(Modifier.weight(1f).background(boardPaper), contentAlignment = Alignment.Center) {
            when {
                shapes == null && board.error != null -> Empty(Icons.offline, "This board is not on this phone yet", board.error!!)
                shapes != null && shapes.isEmpty() -> Empty(Icons.board, "Nothing drawn yet", "Boards are drawn on the web. They show here as soon as you add something.", action = "Draw on the web") { context.browse(address) }
                shapes != null -> Canvas(
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .onSizeChanged { screen = it }
                        .pointerInput(fit) { detectTransformGestures { at, pan, zoom, _ -> moved = (moved ?: fit)?.zoomed(zoom, at, pan) } }
                        .pointerInput(fit) { detectTapGestures(onDoubleTap = { at -> moved = if (moved == null) fit?.zoomed(2.5f, at, Offset.Zero) else null }) }
                        .semantics { contentDescription = shapes.map { it.shape.text }.filter(String::isNotBlank).joinToString(", ").ifEmpty { "A drawing with ${shapes.size} shapes" } },
                ) {
                    val view = moved ?: fit ?: return@Canvas
                    withTransform({
                        translate(view.offset.x, view.offset.y)
                        scale(view.scale, view.scale, Offset.Zero)
                    }) { shapes.forEach { if (view.shows(it.bounds, size)) draw(it, pictures) } }
                }
            }
            if (moved != null) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) { QuietButton("Show everything", { moved = null }) }
        }
    }
    if (menu && note != null) {
        MenuSheet(
            listOfNotNull(
                MenuItem("Rename", Icons.text) { naming = true }.takeIf { note.editable },
                MenuItem(if (note.pinnedAt == null) "Pin" else "Unpin", Icons.pin) { core.act.pin(note) }.takeIf { note.editable },
                MenuItem("Share the link", Icons.link) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, core.settings.server + address), null)) },
                MenuItem("Move to the trash", Icons.trash, danger = true) {
                    core.act.trash(note, note.name)
                    navigator.back()
                }.takeIf { note.editable },
            ),
            { menu = false },
        )
    }
    if (naming && note != null) NameSheet("Rename the board", "Name", "Save", { naming = false }, start = note.title) { name -> core.act.updateNote(note, fields("title" to name)) { it.copy(title = name) } }
}

private val boardPaper = dark(Color.White)

private fun dark(color: Color): Color = darkened(color.red, color.green, color.blue).let { (red, green, blue) -> Color(red, green, blue, color.alpha) }

private fun ink(value: String?): Color? = value?.let { runCatching { dark(Color(android.graphics.Color.parseColor(if (it.length == 4 && it[0] == '#') "#${it[1]}${it[1]}${it[2]}${it[2]}${it[3]}${it[3]}" else it))) }.getOrNull() }

private class Drawn(val shape: BoardShape) {
    val bounds = shape.bounds
    val stroke = ink(shape.stroke)?.copy(alpha = shape.opacity)
    val fill = ink(shape.fill)?.let { it.copy(alpha = shape.opacity * if (shape.solid) 1f else .4f) }
    val path: Path? = if (shape.points.isEmpty() && shape.type != "diamond") null else Path().apply {
        val points = shape.points.ifEmpty { shape.frame.run { listOf(topCenter, centerRight, bottomCenter, centerLeft) } }
        moveTo(points[0].x, points[0].y)
        when {
            shape.type == "freedraw" && points.size > 2 -> points.zipWithNext().drop(1).forEach { (from, to) -> quadraticTo(from.x, from.y, (from.x + to.x) / 2, (from.y + to.y) / 2) }
            shape.rounded && points.size > 2 && shape.type != "diamond" -> points.indices.drop(1).forEach { index ->
                val from = points[index - 1]
                val to = points[index]
                val lead = from + (to - points.getOrElse(index - 2) { from }) / 6f
                val trail = to - (points.getOrElse(index + 1) { to } - from) / 6f
                cubicTo(lead.x, lead.y, trail.x, trail.y, to.x, to.y)
            }
            else -> points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        if (shape.type == "diamond") close()
    }
    val outline = Stroke(
        if (shape.type == "freedraw") shape.strokeWidth * 1.8f else shape.strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
        pathEffect = when (shape.strokeStyle) {
            "dashed" -> PathEffect.dashPathEffect(floatArrayOf(8f, 8f + shape.strokeWidth))
            "dotted" -> PathEffect.dashPathEffect(floatArrayOf(1.5f, 6f + shape.strokeWidth))
            else -> null
        },
    )
    val closed = shape.points.size > 2 && (shape.points.first() - shape.points.last()).getDistance() < 8f
}

private fun DrawScope.draw(drawn: Drawn, pictures: Map<String, ImageBitmap>) {
    val shape = drawn.shape
    val frame = shape.frame
    rotate(shape.angle * 180f / PI.toFloat(), frame.center) {
        when (shape.type) {
            "rectangle", "embeddable", "iframe" -> {
                val corner = CornerRadius(if (shape.rounded) min(32f, min(frame.width, frame.height) / 4) else 0f)
                drawn.fill?.let { drawRoundRect(it, frame.topLeft, frame.size, corner) }
                drawn.stroke?.let { drawRoundRect(it, frame.topLeft, frame.size, corner, drawn.outline) }
            }
            "ellipse" -> {
                drawn.fill?.let { drawOval(it, frame.topLeft, frame.size) }
                drawn.stroke?.let { drawOval(it, frame.topLeft, frame.size, style = drawn.outline) }
            }
            "diamond", "line", "arrow", "freedraw" -> drawn.path?.let { path ->
                drawn.fill?.takeIf { shape.type == "diamond" || drawn.closed }?.let { drawPath(path, it, style = Fill) }
                drawn.stroke?.let { color ->
                    drawPath(path, color, style = drawn.outline)
                    if (shape.type == "arrow" && shape.points.size > 1) {
                        head(shape.endHead, shape.points.last(), shape.points[shape.points.lastIndex - 1], color, drawn.outline.width)
                        head(shape.startHead, shape.points[0], shape.points[1], color, drawn.outline.width)
                    }
                }
            }
            "text" -> drawn.stroke?.let { words(shape, it) }
            "image" -> pictures[shape.fileId].let { picture ->
                if (picture == null) drawRoundRect(Tone.line, frame.topLeft, frame.size, CornerRadius(8f))
                else drawImage(picture, dstOffset = IntOffset(frame.left.toInt(), frame.top.toInt()), dstSize = IntSize(frame.width.toInt(), frame.height.toInt()), alpha = shape.opacity)
            }
            "frame", "magicframe" -> {
                drawRoundRect(Tone.faint, frame.topLeft, frame.size, CornerRadius(8f), Stroke(2f))
                drawIntoCanvas { it.nativeCanvas.drawText(shape.text.ifEmpty { "Frame" }, frame.left, frame.top - 8f, paint(Tone.muted, 14f)) }
            }
        }
    }
}

private fun DrawScope.head(kind: String?, tip: Offset, from: Offset, color: Color, width: Float) {
    if (kind == null) return
    val away = tip - from
    val length = min(26f, away.getDistance() / 2)
    val angle = atan2(away.y, away.x)
    fun wing(turn: Double, reach: Float = length) = tip - Offset(cos(angle + turn).toFloat(), sin(angle + turn).toFloat()) * reach
    when (kind) {
        "bar" -> drawLine(color, wing(PI / 2, length / 2), wing(-PI / 2, length / 2), width, StrokeCap.Round)
        "dot", "circle", "circle_outline" -> drawCircle(color, length / 3, tip, style = if (kind == "circle_outline") Stroke(width) else Fill)
        "triangle", "triangle_outline", "diamond", "diamond_outline" -> drawPath(
            Path().apply {
                moveTo(tip.x, tip.y)
                wing(.42).let { lineTo(it.x, it.y) }
                if (kind.startsWith("diamond")) wing(0.0, length * 1.8f).let { lineTo(it.x, it.y) }
                wing(-.42).let { lineTo(it.x, it.y) }
                close()
            },
            color,
            style = if (kind.endsWith("outline")) Stroke(width, join = StrokeJoin.Round) else Fill,
        )
        else -> listOf(.35, -.35).forEach { drawLine(color, tip, wing(it), width, StrokeCap.Round) }
    }
}

private fun paint(color: Color, size: Float, face: Typeface = Typeface.DEFAULT) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    this.color = color.toArgb()
    textSize = size
    typeface = face
}

private fun DrawScope.words(shape: BoardShape, color: Color) = drawIntoCanvas { canvas ->
    val paint = paint(color, shape.fontSize, if (shape.monospace) Typeface.MONOSPACE else Typeface.DEFAULT)
    val x = when (shape.align) {
        "center" -> shape.frame.center.x.also { paint.textAlign = Paint.Align.CENTER }
        "right" -> shape.frame.right.also { paint.textAlign = Paint.Align.RIGHT }
        else -> shape.frame.left
    }
    val step = shape.fontSize * shape.lineHeight
    shape.text.split('\n').forEachIndexed { index, line ->
        val room = paint.measureText(line)
        paint.textScaleX = if (room > shape.frame.width && shape.frame.width > 0) shape.frame.width / room else 1f
        canvas.nativeCanvas.drawText(line, x, shape.frame.top + step * index + (step - paint.descent() - paint.ascent()) / 2, paint)
        paint.textScaleX = 1f
    }
}
