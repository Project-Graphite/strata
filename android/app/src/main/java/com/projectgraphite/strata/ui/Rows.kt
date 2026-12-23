package com.projectgraphite.strata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.Category
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.CheckCircle
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.SwipeRow
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import java.time.LocalTime

val priorities = listOf("No priority", "Low", "Medium", "High")

fun priorityColor(priority: Int): Color = when (priority) {
    3 -> Tone.of("red")
    2 -> Tone.of("orange")
    1 -> Tone.of("blue")
    else -> Tone.muted
}

@Composable
fun TaskRow(task: Task, place: String? = null, showDate: Boolean = true) {
    val navigator = LocalNavigator.current
    val today = Days.today()
    val overdue = !task.done && task.dueDate != null && Days.day(task.dueDate) < today
    val content = @Composable {
        Row(
            Modifier.fillMaxWidth().clickable { navigator.open(Route.Task(task.id)) }.heightIn(min = 56.dp).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckCircle(task.done, "${if (task.done) "Reopen" else "Complete"} ${task.title}", { core.act.toggle(task) }, priorityColor(task.priority))
            Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Words(task.title, if (task.done) Type.body.copy(textDecoration = TextDecoration.LineThrough) else Type.body, color = if (task.done) Tone.muted else Tone.ink, lines = 2)
                val due = if (task.dueDate == null) null else if (showDate || overdue) Days.due(task.dueDate, task.dueTime) else task.dueTime?.let { Days.clock(LocalTime.parse(it)) }
                val facts = listOfNotNull(task.subtaskCounts.takeIf { it.total > 0 }?.let { "${it.done}/${it.total}" }, place)
                if (due != null || facts.isNotEmpty() || task.labels.isNotEmpty() || task.repeatRule != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (due != null) Words(due, Type.small, color = if (overdue) Tone.danger else Tone.muted, lines = 1)
                        if (task.repeatRule != null) Glyph(Icons.repeat, "Repeats", size = 13.dp, tint = Tone.muted)
                        facts.forEach { Words(it, Type.small, lines = 1) }
                        task.labels.take(3).forEach { label ->
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Dot(Tone.of(label.color), 7.dp)
                                Words(label.name, Type.small, lines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
    if (task.done) content() else SwipeRow("Complete", { core.act.toggle(task) }, if (task.dueDate == today.plusDays(1).toString()) "Today" else "Tomorrow", { core.act.reschedule(task, if (task.dueDate == today.plusDays(1).toString()) today else today.plusDays(1)) }, content)
}

@Composable
fun AgendaRow(entry: AgendaEntry, onClick: () -> Unit) {
    val start = Days.local(entry.start)
    val end = entry.end?.let(Days::local)
    val past = !entry.allDay && (end ?: start) < Days.now().toLocalDateTime()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words(if (entry.allDay || entry.start.length <= 10) "All day" else Days.clock(start.toLocalTime()), Type.number.merge(Type.label), Modifier.width(if (Days.twelveHour) 62.dp else 46.dp), color = if (past) Tone.faint else Tone.soft, lines = 1)
        Box(Modifier.width(3.dp).height(32.dp).clip(CircleShape).background(entry.calendar?.color?.let(Tone::of) ?: Tone.kind(entry.kind)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Words(entry.title, Type.body, color = if (past) Tone.muted else Tone.ink, lines = 2)
            listOfNotNull(
                end?.takeIf { !entry.allDay && it != start }?.let { "until ${if (it.toLocalDate() == start.toLocalDate()) Days.clock(it.toLocalTime()) else "${Days.label(it.toLocalDate())} ${Days.clock(it.toLocalTime())}"}" },
                entry.location?.takeIf(String::isNotBlank),
                entry.calendar?.name?.takeIf(String::isNotBlank),
                when (entry.kind) {
                    "renewal" -> "Renews"
                    "birthday" -> "Birthday"
                    "payment" -> "Payment due"
                    else -> null
                },
            ).joinToString(" · ").takeIf(String::isNotEmpty)?.let { Words(it, Type.small, lines = 1) }
        }
    }
}

fun Navigator.open(entry: AgendaEntry) {
    when (entry.kind) {
        "event" -> if (entry.calendar == null) open(Route.Event(entry.itemId)) else core.store.say("${entry.title} comes from ${entry.calendar.name.ifEmpty { "another calendar" }}")
        "task" -> open(Route.Task(entry.itemId))
        "birthday" -> open(Route.Person(entry.itemId))
        else -> open(Route.Recurring)
    }
}

fun categoryIcon(category: Category?): ImageVector = when (category?.name?.lowercase() ?: "") {
    "groceries", "supermarket" -> Icons.cart
    "food", "eating out", "restaurants", "coffee", "dining" -> Icons.recipe
    "transport", "fuel", "car" -> Icons.location
    "travel", "holidays" -> Icons.luggage
    "home", "rent", "housing" -> Icons.home
    "bills", "utilities" -> Icons.power
    "health", "fitness", "personal care" -> Icons.heart
    "gifts", "family", "charity" -> Icons.gift
    "entertainment", "fun" -> Icons.ticket
    "subscriptions" -> Icons.repeat
    "salary", "income", "savings" -> Icons.downward
    "shopping", "clothes" -> Icons.card
    "education", "books" -> Icons.library
    "phone and internet", "phone", "internet" -> Icons.phone
    else -> Icons.wallet
}

fun String.sentence(): String = replaceFirstChar(Char::uppercase)

@Composable
fun categoryNamed(name: String): Category? = data(Resources.categories)?.find { it.name == name }

@Composable
fun MoneyText(minor: Long, currency: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Tone.ink, sign: String = "") {
    val text = Money.plain(minor, currency)
    Text(
        buildAnnotatedString {
            pushStyle(SpanStyle(fontSize = style.fontSize * .62f, color = Tone.muted))
            append("$currency ")
            pop()
            append(if (minor < 0) "−" else sign)
            append(text.substringBefore('.'))
            if ('.' in text) {
                pushStyle(SpanStyle(color = Tone.muted, fontSize = style.fontSize * .8f))
                append(".${text.substringAfter('.')}")
                pop()
            }
        },
        modifier,
        color = color,
        style = style.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
    )
}

@Composable
fun ExpenseRow(expense: Expense, category: Category?, account: String? = null, onClick: () -> Unit) {
    val income = expense.direction == "received" || expense.direction == "refund"
    Line(
        expense.title,
        subtitle = listOfNotNull(if (expense.direction == "transfer") "Transfer" else expense.category.sentence(), account ?: expense.paymentLabel, "Pending".takeIf { expense.status == "pending" }).joinToString(" · "),
        leading = { if (expense.direction == "transfer") Badge(Icons.swap) else Badge(categoryIcon(category), Tone.of(category?.colour)) },
        trailing = {
            Words("${if (income) "+" else ""}${Money.plain(expense.amountMinor, expense.currency)}", Type.number, color = if (income) Tone.live else Tone.ink, align = TextAlign.End, lines = 1)
        },
        onClick = onClick,
    )
}
