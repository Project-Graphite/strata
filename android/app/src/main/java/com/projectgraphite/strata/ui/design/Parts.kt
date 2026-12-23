package com.projectgraphite.strata.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

val Gutter = 16.dp

@Composable
fun Words(text: String, style: TextStyle = Type.body, modifier: Modifier = Modifier, color: Color = Color.Unspecified, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(text, modifier, color = color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .padding(horizontal = Gutter)
        .clip(Corner.card)
        .background(Tone.surface)
        .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
        .padding(padding),
    content = content,
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) = Row(
    modifier.fillMaxWidth().padding(start = Gutter + 4.dp, end = Gutter - 4.dp, top = 22.dp).heightIn(min = 40.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Words(text, Type.label, Modifier.weight(1f).semantics { heading() })
    if (action != null) TextAction(action, onAction)
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Tone.ink, enabled: Boolean = true) =
    Words(
        text,
        Type.label,
        modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }.clip(Corner.small).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 11.dp),
        color = color,
    )

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, icon: ImageVector? = null) =
    Pressable(onClick, modifier, enabled && !busy, Tone.ink) {
        CompositionLocalProvider(LocalContentColor provides Tone.paper) {
            if (icon != null) Glyph(icon, size = 18.dp)
            Words(if (busy) "$text…" else text, Type.strong, color = Tone.paper, lines = 1)
        }
    }

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, color: Color = Tone.ink) =
    Pressable(onClick, modifier, enabled, Tone.raised) {
        if (icon != null) Glyph(icon, size = 18.dp, tint = color)
        Words(text, Type.strong, color = color, lines = 1)
    }

@Composable
private fun Pressable(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, fill: Color, content: @Composable RowScope.() -> Unit) = Row(
    modifier
        .graphicsLayer { alpha = if (enabled) 1f else .45f }
        .heightIn(min = 48.dp)
        .clip(Corner.field)
        .background(fill)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Tone.soft, enabled: Boolean = true) = Box(
    modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Glyph(icon, description, tint = tint) }

@Composable
fun Pill(text: String, selected: Boolean = false, icon: ImageVector? = null, dot: Color? = null, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Tone.ink else Tone.raised, tween(140), label = "pill")
    val ink = if (selected) Tone.paper else Tone.soft
    Row(
        Modifier
            .height(36.dp)
            .clip(Corner.pill)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(start = 13.dp, end = if (onClear == null) 13.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) Dot(dot)
        if (icon != null) Glyph(icon, size = 16.dp, tint = ink)
        Words(text, Type.label, color = ink, lines = 1)
        if (onClear != null) Box(Modifier.size(28.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClear), contentAlignment = Alignment.Center) { Glyph(Icons.close, "Clear $text", size = 14.dp, tint = ink) }
    }
}

@Composable
fun Pills(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(horizontal = Gutter).clip(Corner.field).background(Tone.surface).padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
) {
    options.forEach { (value, label) ->
        val chosen = value == selected
        val fill by animateColorAsState(if (chosen) Tone.line else Color.Transparent, tween(140), label = "segment")
        Box(
            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp)).background(fill).clickable(role = Role.Tab) { onSelect(value) }.semantics { this.selected = chosen },
            contentAlignment = Alignment.Center,
        ) { Words(label, Type.label, color = if (chosen) Tone.ink else Tone.muted, lines = 1) }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Line(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    titleColor: Color = Tone.ink,
    subtitleColor: Color = Tone.muted,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) = Row(
    modifier
        .fillMaxWidth()
        .then(if (onClick == null) Modifier else Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick))
        .heightIn(min = 58.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    leading?.invoke()
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Words(title, Type.body, color = titleColor, lines = 2)
        if (!subtitle.isNullOrEmpty()) Words(subtitle, Type.small, color = subtitleColor, lines = 2)
    }
    trailing?.invoke(this)
}

@Composable
fun Badge(icon: ImageVector, color: Color = Tone.soft) = Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
    Glyph(icon, tint = color, size = 20.dp)
}

@Composable
fun Avatar(name: String, size: Dp = 34.dp, color: Color = Tone.line) = Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
    Words(name.split(' ').filter(String::isNotBlank).take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }, if (size < 30.dp) Type.tiny else Type.label, color = Tone.ink)
}

fun <T> LazyListScope.panelItems(items: List<T>, key: (T) -> Any, content: @Composable LazyItemScope.(T) -> Unit) = itemsIndexed(items, key = { _, item -> key(item) }, contentType = { _, _ -> "row" }) { index, item ->
    Box(
        Modifier
            .animateItem(fadeInSpec = tween(160), fadeOutSpec = tween(120), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .clip(edgeShape(index == 0, index == items.lastIndex))
            .background(Tone.surface)
            .drawBehind { if (index > 0) drawLine(Tone.lineSoft, Offset(16.dp.toPx(), 0f), Offset(size.width - 16.dp.toPx(), 0f), 1.dp.toPx()) },
    ) { content(item) }
}

private fun edgeShape(first: Boolean, last: Boolean) = RoundedCornerShape(topStart = if (first) 18.dp else 0.dp, topEnd = if (first) 18.dp else 0.dp, bottomStart = if (last) 18.dp else 0.dp, bottomEnd = if (last) 18.dp else 0.dp)

@Composable
fun Divided(content: List<@Composable () -> Unit>) = content.forEachIndexed { index, part ->
    if (index > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Tone.lineSoft))
    part()
}

@Composable
fun CheckCircle(checked: Boolean, label: String, onToggle: () -> Unit, color: Color = Tone.muted) {
    val haptics = LocalHapticFeedback.current
    val fill by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMedium), label = "check")
    Box(
        Modifier
            .size(44.dp)
            .offset(x = (-9).dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox) {
                haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onToggle()
            }
            .semantics {
                contentDescription = label
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            drawCircle(color, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.75.dp.toPx()), alpha = 1f - fill.coerceIn(0f, 1f))
            drawCircle(Tone.live, size.minDimension / 2 * fill.coerceIn(0f, 1.15f), alpha = fill.coerceIn(0f, 1f))
            if (fill > .3f) {
                val stroke = 2.dp.toPx()
                drawLine(Tone.paper, Offset(size.width * .29f, size.height * .52f), Offset(size.width * .44f, size.height * .67f), stroke, StrokeCap.Round)
                drawLine(Tone.paper, Offset(size.width * .44f, size.height * .67f), Offset(size.width * .72f, size.height * .36f), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, enabled: Boolean = true) {
    val at by animateFloatAsState(if (checked) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "switch")
    Box(
        Modifier
            .size(width = 48.dp, height = 44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else .4f }
            .clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Switch) { onChange(!checked) }
            .semantics {
                contentDescription = label
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 46.dp, height = 28.dp)) {
            drawRoundRect(if (checked) Tone.live else Tone.line, cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Tone.ink, size.height / 2 - 4.dp.toPx(), Offset(size.height / 2 + (size.width - size.height) * at, size.height / 2))
        }
    }
}

@Composable
fun Meter(progress: Float, color: Color = Tone.ink, modifier: Modifier = Modifier, height: Dp = 6.dp, mark: Float? = null) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(420, easing = Settle), label = "meter")
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Tone.line, cornerRadius = round)
        if (shown > 0f) drawRoundRect(color, size = Size((size.width * shown).coerceAtLeast(size.height), size.height), cornerRadius = round)
        if (mark != null) drawLine(Tone.paper, Offset(size.width * mark, 0f), Offset(size.width * mark, size.height), 2.dp.toPx())
    }
}

@Composable
fun Ring(progress: Float, color: Color, size: Dp = 40.dp, stroke: Dp = 3.5.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(420, easing = Settle), label = "ring")
    Box(
        Modifier.size(size).drawBehind {
            val inset = stroke.toPx() / 2
            val area = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(Tone.line, 0f, 360f, false, Offset(inset, inset), area, style = Stroke(stroke.toPx()))
            drawArc(color, -90f, 360f * shown, false, Offset(inset, inset), area, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun Bars(values: List<Pair<String, Float>>, color: Color, modifier: Modifier = Modifier, selected: Int = values.lastIndex, onSelect: ((Int) -> Unit)? = null) {
    val top = values.maxOfOrNull { it.second }?.takeIf { it > 0f } ?: 1f
    Row(modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { index, (label, value) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(Corner.small).then(if (onSelect == null) Modifier else Modifier.clickable { onSelect(index) }),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val grown by animateFloatAsState(value / top, tween(420, easing = Settle), label = "bar")
                Spacer(Modifier.weight((1f - grown).coerceAtLeast(.001f)))
                Box(Modifier.weight(grown.coerceAtLeast(.02f)).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (index == selected) color else color.copy(alpha = .28f)))
                Words(label, Type.tiny, Modifier.padding(top = 6.dp), color = if (index == selected) Tone.ink else Tone.muted, lines = 1)
            }
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    single: Boolean = true,
    minLines: Int = 1,
    style: TextStyle = Type.body,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    error: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Words(label, Type.label, Modifier.padding(start = 2.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(Corner.field)
                .background(Tone.raised)
                .border(1.dp, if (error != null) Tone.danger else if (focused) Tone.muted else Color.Transparent, Corner.field)
                .heightIn(min = 50.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value,
                onChange,
                Modifier.weight(1f).padding(vertical = 13.dp).semantics { contentDescription = label },
                textStyle = style,
                singleLine = single,
                minLines = minLines,
                keyboardOptions = keyboard,
                keyboardActions = actions,
                visualTransformation = transformation,
                interactionSource = source,
                cursorBrush = SolidColor(Tone.ink),
            ) { field ->
                if (value.isEmpty() && placeholder.isNotEmpty()) Words(placeholder, style, color = Tone.faint, lines = if (single) 1 else 3)
                field()
            }
            trailing?.invoke()
        }
        if (error != null) Words(error, Type.small, Modifier.padding(start = 2.dp), color = Tone.danger)
    }
}

@Composable
fun BareField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, style: TextStyle = Type.body, placeholder: String = label, single: Boolean = false, keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default) =
    BasicTextField(value, onChange, modifier.fillMaxWidth().semantics { contentDescription = label }, textStyle = style, singleLine = single, keyboardOptions = keyboard, keyboardActions = actions, cursorBrush = SolidColor(Tone.ink)) { field ->
        Box {
            if (value.isEmpty()) Words(placeholder, style, color = Tone.faint)
            field()
        }
    }

@Composable
fun Setting(label: String, value: String?, icon: ImageVector, onClear: (() -> Unit)? = null, valueColor: Color = Tone.ink, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(start = 16.dp, end = if (onClear == null) 16.dp else 4.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Glyph(icon, tint = Tone.muted, size = 20.dp)
    Words(label, Type.body, if (value == null) Modifier.weight(1f) else Modifier, color = if (value == null) Tone.muted else Tone.soft, lines = 1)
    if (value != null) Words(value, Type.body, Modifier.weight(1f), color = valueColor, lines = 1, align = TextAlign.End)
    if (onClear != null) IconAction(Icons.close, "Clear $label", onClear, tint = Tone.muted)
}

@Composable
fun SearchBox(text: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) = Row(modifier.background(Tone.raised, Corner.field).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Glyph(Icons.search, tint = Tone.muted, size = 20.dp)
    BareField(text, onChange, label, Modifier.weight(1f).padding(vertical = 13.dp), single = true)
    if (text.isNotEmpty()) IconAction(Icons.close, "Clear the search", { onChange("") })
}

@Composable
fun SwipeRow(rightLabel: String, onRight: () -> Unit, leftLabel: String? = null, onLeft: () -> Unit = {}, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableFloatStateOf(1f) }
    var drag by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val side by remember { derivedStateOf { drag.sign } }
    val armed by remember { derivedStateOf { abs(drag) > width * .28f } }
    Box(Modifier.onSizeChanged { width = it.width.toFloat() }) {
        if (side != 0f) {
            Row(
                Modifier.matchParentSize().background(if (armed) (if (side > 0) Tone.live else Tone.warn) else Tone.raised).padding(horizontal = 20.dp),
                horizontalArrangement = if (side > 0) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) { Words(if (side > 0) rightLabel else leftLabel.orEmpty(), Type.label, color = if (armed) Tone.paper else Tone.soft) }
        }
        Box(
            Modifier
                .offset { IntOffset(drag.roundToInt(), 0) }
                .background(Tone.surface)
                .draggable(
                    rememberDraggableState { delta ->
                        val before = armed
                        drag = (drag + delta).coerceIn(if (leftLabel == null) 0f else -width * .7f, width * .7f)
                        if (before != armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    },
                    Orientation.Horizontal,
                    onDragStarted = { settling?.cancel() },
                    onDragStopped = { velocity ->
                        val reach = drag + velocity * .1f
                        when {
                            drag > 0 && reach > width * .28f -> onRight()
                            drag < 0 && reach < -width * .28f -> onLeft()
                        }
                        settling = scope.launch { animate(drag, 0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ -> drag = value } }
                    },
                ),
        ) { content() }
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) = Column(
    modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Glyph(icon, tint = Tone.faint, size = 34.dp)
    Words(title, Type.heading, Modifier.padding(top = 8.dp), align = TextAlign.Center)
    Words(text, Type.small, align = TextAlign.Center)
    if (action != null) QuietButton(action, onAction, Modifier.padding(top = 12.dp))
}

@Composable
fun Skeleton(rows: Int = 6) = Column(Modifier.padding(horizontal = Gutter).clip(Corner.card).background(Tone.surface)) {
    val glow = Brush.horizontalGradient(listOf(Tone.lineSoft, Tone.line, Tone.lineSoft))
    repeat(rows) { index ->
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Tone.lineSoft))
            Box(Modifier.fillMaxWidth(if (index % 3 == 0) .7f else .5f).height(12.dp).clip(CircleShape).background(glow))
        }
    }
}

@Composable
fun Modifier.appear(): Modifier {
    if (LocalReducedMotion.current) return this
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(220, easing = Settle)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 10.dp.toPx()
    }
}

@Composable
fun Gap(height: Dp) = Spacer(Modifier.height(height))

@Composable
fun Space(width: Dp) = Spacer(Modifier.width(width))
