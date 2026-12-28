package com.projectgraphite.strata.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core.Days
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape = Corner.sheet,
    containerColor = Tone.surface,
    contentColor = Tone.ink,
    scrimColor = Color.Black.copy(alpha = .6f),
    dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(Tone.line)) },
) {
    Column(Modifier.fillMaxWidth().imePadding().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).navigationBarsPadding().padding(bottom = 16.dp)) {
        if (title != null) Words(title, Type.heading, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        content()
    }
}

private const val SEARCHABLE = 40

class Choice<T>(val value: T, val label: String, val hint: String? = null, val icon: ImageVector? = null, val dot: Color? = null)

@Composable
fun <T> ChoiceSheet(title: String, choices: List<Choice<T>>, selected: T?, onClose: () -> Unit, onPick: (T) -> Unit) = Sheet(onClose, title) {
    var typed by remember { mutableStateOf("") }
    if (choices.size > SEARCHABLE) SearchBox(typed, { typed = it }, "Find", Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    choices.filter { typed.isBlank() || it.label.contains(typed.trim(), true) || it.hint?.contains(typed.trim(), true) == true }.take(SEARCHABLE).forEach { choice ->
        Line(
            choice.label,
            subtitle = choice.hint,
            leading = choice.icon?.let { { Glyph(it, tint = Tone.soft) } } ?: choice.dot?.let { { Dot(it, 10.dp) } },
            trailing = { if (choice.value == selected) Glyph(Icons.check, "Chosen", tint = Tone.ink) },
        ) {
            onPick(choice.value)
            onClose()
        }
    }
}

class MenuItem(val label: String, val icon: ImageVector, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
fun MenuSheet(items: List<MenuItem>, onClose: () -> Unit, title: String? = null) = Sheet(onClose, title) {
    items.forEach { item ->
        Line(item.label, titleColor = if (item.danger) Tone.danger else Tone.ink, leading = { Glyph(item.icon, tint = if (item.danger) Tone.danger else Tone.soft) }) {
            onClose()
            item.onClick()
        }
    }
}

@Composable
fun ConfirmSheet(title: String, text: String, action: String, onClose: () -> Unit, danger: Boolean = true, onConfirm: () -> Unit) = Sheet(onClose, title) {
    Words(text, Type.body, Modifier.padding(horizontal = 20.dp), color = Tone.soft)
    Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        QuietButton("Cancel", onClose, Modifier.weight(1f))
        QuietButton(action, { onConfirm(); onClose() }, Modifier.weight(1f), color = if (danger) Tone.danger else Tone.ink)
    }
}

@Composable
fun DateSheet(title: String, selected: LocalDate?, onClose: () -> Unit, quick: Boolean = true, onPick: (LocalDate) -> Unit) = Sheet(onClose, title) {
    val today = Days.today()
    var month by remember { mutableStateOf(YearMonth.from(selected ?: today)) }
    fun pick(day: LocalDate) {
        onPick(day)
        onClose()
    }
    if (quick) {
        Pills(Modifier.padding(vertical = 8.dp)) {
            Pill("Today", selected == today) { pick(today) }
            Pill("Tomorrow", selected == today.plusDays(1)) { pick(today.plusDays(1)) }
            today.with(TemporalAdjusters.next(Days.weekStart)).let { Pill("Next week", selected == it) { pick(it) } }
            today.plusMonths(1).let { Pill("In a month", selected == it) { pick(it) } }
        }
    }
    MonthBar(month, { month = it }, Modifier.padding(horizontal = 12.dp))
    MonthGrid(month, selected, Modifier.padding(horizontal = 12.dp)) { pick(it) }
}

@Composable
fun MonthBar(month: YearMonth, onChange: (YearMonth) -> Unit, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Words(Days.month(month), Type.strong, Modifier.weight(1f).padding(start = 10.dp))
    IconAction(Icons.before, "Previous month", { onChange(month.minusMonths(1)) })
    IconAction(Icons.chevron, "Next month", { onChange(month.plusMonths(1)) })
}

@Composable
fun MonthGrid(month: YearMonth, selected: LocalDate?, modifier: Modifier = Modifier, mark: (LocalDate) -> List<Color> = { emptyList() }, onPick: (LocalDate) -> Unit) = Column(modifier) {
    val today = Days.today()
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(Days.weekStart))
    Row { repeat(7) { Words(Days.weekday(first.plusDays(it.toLong())).take(2), Type.tiny, Modifier.weight(1f).padding(vertical = 8.dp), align = TextAlign.Center) } }
    repeat(6) { week ->
        val start = first.plusWeeks(week.toLong())
        if (week == 0 || YearMonth.from(start) == month) {
            Row {
                repeat(7) { index ->
                    val day = start.plusDays(index.toLong())
                    val chosen = day == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(if (chosen) Tone.ink else Color.Transparent)
                            .then(if (day == today && !chosen) Modifier.border(1.dp, Tone.muted, CircleShape) else Modifier)
                            .clickable(role = Role.Button) { onPick(day) }
                            .semantics {
                                contentDescription = Days.full(day)
                                this.selected = chosen
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Words(day.dayOfMonth.toString(), Type.number, color = if (chosen) Tone.paper else if (YearMonth.from(day) == month) Tone.ink else Tone.faint)
                        val marks = mark(day)
                        if (marks.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { marks.take(3).forEach { Dot(it, 4.dp) } }
                    }
                }
            }
        }
    }
}

@Composable
fun TimeSheet(title: String, selected: LocalTime?, onClose: () -> Unit, onPick: (LocalTime) -> Unit) = Sheet(onClose, title, scrolls = false) {
    val start = selected ?: Days.now().toLocalTime().plusHours(1).withMinute(0)
    var hour by remember { mutableStateOf(start.hour) }
    var minute by remember { mutableStateOf(start.minute / 5 * 5) }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Box(Modifier.width(220.dp).height(48.dp).clip(Corner.field).background(Tone.raised))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Wheel(24, hour, { value -> if (Days.twelveHour) "${(value + 11) % 12 + 1} ${if (value < 12) "am" else "pm"}" else "%02d".format(value) }, "Hour") { hour = it }
            Wheel(12, minute / 5, { "%02d".format(it * 5) }, "Minute") { minute = it * 5 }
        }
    }
    PrimaryButton("Set ${Days.clock(LocalTime.of(hour, minute))}", { onPick(LocalTime.of(hour, minute)); onClose() }, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
}

@Composable
private fun Wheel(count: Int, selected: Int, label: (Int) -> String, name: String, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected)
    val haptics = LocalHapticFeedback.current
    val centre by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > (state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0) / 2) 1 else 0 } }
    LaunchedEffect(centre) {
        if (centre != selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        onSelect(centre.coerceIn(0, count - 1))
    }
    LazyColumn(
        Modifier.width(96.dp).height(240.dp).semantics { contentDescription = "$name ${label(centre.coerceIn(0, count - 1))}" },
        state,
        contentPadding = PaddingValues(vertical = 96.dp),
        flingBehavior = rememberSnapFlingBehavior(state),
    ) {
        items(count) { value ->
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                Words(label(value), if (value == centre) Type.heading else Type.body, color = if (value == centre) Tone.ink else Tone.faint)
            }
        }
    }
}

@Composable
fun FormSheet(title: String, action: String, onClose: () -> Unit, enabled: Boolean, busy: Boolean = false, onSubmit: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Sheet(onClose, title) {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        content()
        PrimaryButton(action, onSubmit, Modifier.fillMaxWidth().padding(top = 4.dp), enabled = enabled, busy = busy)
    }
}

@Composable
fun Choosable(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, dot: Color? = null) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Words(label, Type.label, Modifier.padding(start = 2.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tone.raised).clickable(role = Role.DropdownList, onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) Dot(dot)
        Words(value, Type.body, Modifier.weight(1f), lines = 1)
        Glyph(Icons.down, tint = Tone.muted, size = 18.dp)
    }
}
