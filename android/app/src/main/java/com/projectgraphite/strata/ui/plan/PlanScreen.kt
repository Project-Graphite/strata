package com.projectgraphite.strata.ui.plan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.View
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.Page
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.ui.AgendaRow
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.RootHeader
import com.projectgraphite.strata.ui.Scrolling
import com.projectgraphite.strata.ui.TaskRow
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.MonthGrid
import com.projectgraphite.strata.ui.design.Pill
import com.projectgraphite.strata.ui.design.Pills
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Skeleton
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.open
import com.projectgraphite.strata.ui.watch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val WEEKS = 520

@Composable
fun PlanScreen() {
    var agenda by rememberSaveable { mutableStateOf(true) }
    Column {
        RootHeader("Plan")
        Segments(listOf(true to "Agenda", false to "Tasks"), agenda, { agenda = it }, Modifier.padding(bottom = 10.dp))
        if (agenda) Agenda() else Tasks()
    }
}

class PlannedDay(val day: LocalDate, val entries: List<AgendaEntry>)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Agenda() {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val today = Days.today()
    var chosen by rememberSaveable { mutableStateOf(today) }
    var wide by rememberSaveable { mutableStateOf(false) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var anchor by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    val view by watch(core.act.agenda(anchor))
    val days = remember(view.data, chosen, today) { plannedDays(view.data.orEmpty(), setOf(today, chosen)) }
    val marks = remember(view.data) { view.data.orEmpty().groupBy { Days.local(it.start).toLocalDate() }.mapValues { (_, entries) -> entries.map { entry -> Tone.kind(entry.kind) }.distinct() } }
    val list = rememberLazyListState()
    val firstWeek = remember { today.with(TemporalAdjusters.previousOrSame(Days.weekStart)).minusWeeks(WEEKS / 2L) }
    val weeks = rememberPagerState(ChronoUnit.WEEKS.between(firstWeek, chosen).toInt()) { WEEKS }

    fun choose(day: LocalDate) {
        chosen = day
        month = YearMonth.from(day)
        if (month != anchor && month != anchor.plusMonths(1)) anchor = month
    }

    var settled by remember { mutableStateOf(false) }
    var jumped by remember { mutableStateOf<LocalDate?>(chosen) }
    LaunchedEffect(jumped, days) {
        val index = days.indexOfFirst { it.day == jumped }
        if (jumped != null && index >= 0 && view.data != null) {
            if (settled) list.animateScrollToItem(index * 2 + 1) else list.scrollToItem(index * 2 + 1)
            settled = true
            jumped = null
        }
    }
    LaunchedEffect(list, days) {
        snapshotFlow { if (list.isScrollInProgress && jumped == null) list.firstVisibleItemIndex else -1 }.distinctUntilChanged().collect { index -> days.getOrNull((index - 1) / 2)?.takeIf { index >= 0 }?.let { month = YearMonth.from(it.day) } }
    }
    LaunchedEffect(chosen) { weeks.animateScrollToPage(ChronoUnit.WEEKS.between(firstWeek, chosen).toInt()) }

    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = if (wide) "Show the week" else "Show the month") { wide = !wide }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Words(Days.month(month), Type.strong)
            Glyph(Icons.down, tint = Tone.muted, size = 18.dp)
        }
        Box(Modifier.weight(1f))
        if (chosen != today) TextAction("Today", {
            choose(today)
            jumped = today
        })
        IconAction(Icons.plus, "Add an event", { navigator.capture(kind = "Event", day = chosen.toString()) })
    }
    AnimatedVisibility(wide) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                IconAction(Icons.before, "Month before", { month = month.minusMonths(1); anchor = month })
                IconAction(Icons.chevron, "Month after", { month = month.plusMonths(1); anchor = month })
            }
            MonthGrid(month, chosen, mark = { marks[it].orEmpty() }) {
                choose(it)
                jumped = it
            }
        }
    }
    AnimatedVisibility(!wide) {
        HorizontalPager(weeks, Modifier.fillMaxWidth().padding(horizontal = 10.dp)) { week ->
            Row {
                repeat(7) { index ->
                    val day = firstWeek.plusWeeks(week.toLong()).plusDays(index.toLong())
                    WeekDay(day, day == chosen, day == today, marks[day].orEmpty(), Modifier.weight(1f)) {
                        choose(day)
                        scope.launch { jumped = day }
                    }
                }
            }
        }
    }
    Scrolling(state = list, root = true) {
        if (view.data == null) {
            view.error?.let { item { Empty(Icons.offline, "No agenda yet", it) } } ?: item { Skeleton() }
        } else {
            days.forEach { planned ->
                stickyHeader(planned.day.toString()) { DayHeading(planned.day, today) }
                if (planned.entries.isEmpty()) {
                    item("empty:${planned.day}") {
                        Words("Nothing planned", Type.body, Modifier.fillMaxWidth().clickable { navigator.capture(kind = "Event", day = planned.day.toString()) }.padding(horizontal = Gutter + 4.dp, vertical = 12.dp), color = Tone.faint)
                    }
                } else {
                    item("day:${planned.day}") {
                        Column(Modifier.padding(horizontal = Gutter).clip(Corner.card).background(Tone.surface)) { planned.entries.forEach { entry -> AgendaRow(entry) { navigator.open(entry) } } }
                    }
                }
            }
        }
    }
}

fun plannedDays(entries: List<AgendaEntry>, always: Set<LocalDate>): List<PlannedDay> {
    val byDay = sortedMapOf<LocalDate, MutableList<AgendaEntry>>()
    always.forEach { byDay[it] = mutableListOf() }
    entries.forEach { entry ->
        val first = Days.local(entry.start).toLocalDate()
        val last = entry.end?.let { Days.local(it).run { if (toLocalTime() == LocalTime.MIDNIGHT && it.length > 10 && toLocalDate() > first) minusDays(1) else this }.toLocalDate() } ?: first
        generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.take(31).forEach { byDay.getOrPut(it) { mutableListOf() }.add(entry) }
    }
    return byDay.map { (day, planned) -> PlannedDay(day, planned.sortedWith(compareBy({ !it.allDay && it.start.length > 10 }, { it.start }))) }
}

@Composable
private fun WeekDay(day: LocalDate, chosen: Boolean, today: Boolean, marks: List<Color>, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier
        .padding(horizontal = 3.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(if (chosen) Tone.ink else Color.Transparent)
        .clickable(role = Role.Tab, onClick = onClick)
        .semantics {
            contentDescription = Days.full(day)
            selected = chosen
        }
        .padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Words(Days.weekday(day).take(2), Type.tiny, color = if (chosen) Tone.paper.copy(alpha = .7f) else Tone.muted)
    Words(day.dayOfMonth.toString(), Type.number.merge(Type.strong), Modifier.padding(top = 3.dp), color = if (chosen) Tone.paper else if (today) Tone.live else Tone.ink, align = TextAlign.Center)
    Row(Modifier.height(8.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) { marks.take(3).forEach { Dot(if (chosen) Tone.paper else it, 4.dp) } }
}

@Composable
private fun DayHeading(day: LocalDate, today: LocalDate) = Row(Modifier.fillMaxWidth().background(Tone.paper).padding(start = Gutter + 4.dp, end = Gutter, top = 16.dp, bottom = 8.dp).semantics { heading() }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val near = ChronoUnit.DAYS.between(today, day) in -1..1
    if (near) Words(Days.label(day, today), Type.label, color = Tone.ink)
    Words(if (day.year == today.year) Days.full(day) else "${Days.full(day)} ${day.year}", Type.label, color = if (near) Tone.muted else Tone.ink)
}

@Composable
private fun Tasks() {
    val navigator = LocalNavigator.current
    val first by watch(Resources.tasks())
    val more = (2..minOf(first.data?.totalPages ?: 1, 5)).map { data(Resources.tasks(it))?.results.orEmpty() }
    val lists = data(Resources.lists).orEmpty()
    val spaces = data(Resources.spaces).orEmpty()
    var place by rememberSaveable { mutableStateOf("") }
    var completed by rememberSaveable { mutableStateOf(false) }
    val today = Days.today()
    val all = remember(first.data, more) { (first.data?.results.orEmpty() + more.flatten()).distinctBy(Task::id) }
    val shown = all.filter { task ->
        when {
            place.isEmpty() -> true
            place == "mine" -> task.spaceId == null
            else -> task.listId == place || task.spaceId == place
        }
    }
    val groups = remember(shown, today) { taskGroups(shown, today) }
    val places = lists.associate { it.id to it.title } + spaces.associate { it.id to it.name }

    Pills(Modifier.padding(bottom = 6.dp)) {
        Pill("All", place.isEmpty()) { place = "" }
        if (spaces.isNotEmpty()) Pill("Yours", place == "mine") { place = "mine" }
        lists.filter { it.spaceId == null }.forEach { list -> Pill(list.title, place == list.id, Icons.list) { place = list.id } }
        spaces.forEach { space -> Pill(space.name, place == space.id, dot = Tone.of(space.color)) { place = space.id } }
    }
    Scrolling(root = true) {
        if (first.data == null) {
            first.error?.let { item { Empty(Icons.offline, "No tasks yet", it) } } ?: item { Skeleton() }
            return@Scrolling
        }
        if (shown.isEmpty()) item { Empty(Icons.check, "Nothing to do here", "Tasks you add show up in the order they are due.", action = "Add a task") { navigator.capture(kind = "Task", spaceId = spaces.find { it.id == place }?.id) } }
        groups.forEach { (name, tasks) ->
            item("group:$name") { Heading(name, action = "Move to today".takeIf { name == "Overdue" }) { tasks.forEach { core.act.updateTask(it, fields("dueDate" to today.toString())) { task -> task.copy(dueDate = today.toString()) } } } }
            panelItems(tasks, Task::id) { task -> TaskRow(task, places[task.listId ?: task.spaceId].takeIf { place != task.listId && place != task.spaceId }, showDate = name != "Today" && name != "Tomorrow") }
        }
        item("completed") { TextAction(if (completed) "Hide completed" else "Show completed", { completed = !completed }, Modifier.padding(start = Gutter - 4.dp, top = 16.dp), color = Tone.muted) }
        if (completed) completedTasks(place, places)
    }
}

private fun LazyListScope.completedTasks(place: String, places: Map<String, String>) = item("done") {
    val view: View<Page<Task>> by watch(Resources.tasks(completed = true))
    val tasks = view.data?.results?.filter { place.isEmpty() || it.listId == place || it.spaceId == place || place == "mine" && it.spaceId == null }
    Column(Modifier.padding(horizontal = Gutter).clip(Corner.card).background(Tone.surface)) {
        tasks?.take(50)?.forEach { TaskRow(it, places[it.listId ?: it.spaceId]) }
        if (tasks != null && tasks.isEmpty()) Words("Nothing completed yet", Type.body, Modifier.padding(16.dp), color = Tone.muted)
    }
}

fun taskGroups(tasks: List<Task>, today: LocalDate): List<Pair<String, List<Task>>> {
    val names = listOf("Overdue", "Today", "Tomorrow", "Next seven days", "Later", "No date")
    return tasks.filter { it.parentId == null || it.dueDate != null }.groupBy { task ->
        when (val away = task.dueDate?.let { ChronoUnit.DAYS.between(today, Days.day(it)) }) {
            null -> 5
            0L -> 1
            1L -> 2
            else -> if (away < 0) 0 else if (away <= 7) 3 else 4
        }
    }.toSortedMap().map { (group, members) -> names[group] to members.sortedWith(compareBy({ it.dueDate }, { it.dueTime ?: "" }, { -it.priority }, { it.position })) }
}
