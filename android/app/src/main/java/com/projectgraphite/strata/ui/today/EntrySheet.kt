package com.projectgraphite.strata.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.EntryKind
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.core.readQuickEntry
import com.projectgraphite.strata.model.Event
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Tag
import com.projectgraphite.strata.ui.CaptureDraft
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.categoryIcon
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.DateSheet
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Pill
import com.projectgraphite.strata.ui.design.Pills
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.TimeSheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.plan.LabelSheet
import com.projectgraphite.strata.ui.plan.PlaceSheet
import com.projectgraphite.strata.ui.plan.PrioritySheet
import com.projectgraphite.strata.ui.plan.TaskPlace
import com.projectgraphite.strata.ui.plan.label
import com.projectgraphite.strata.ui.priorities
import com.projectgraphite.strata.ui.priorityColor
import com.projectgraphite.strata.ui.homeCurrency
import com.projectgraphite.strata.ui.sentence
import java.time.LocalDate
import java.time.LocalTime

private const val LAST_ACCOUNT = "last_account"

@Composable
fun CaptureSheet(draft: CaptureDraft, onClose: () -> Unit) = Sheet(onClose) {
    val haptics = LocalHapticFeedback.current
    val focus = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf(draft.text) }
    var kindPicked by rememberSaveable { mutableStateOf(draft.kind) }
    var day by remember { mutableStateOf(draft.day?.let(LocalDate::parse)) }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var end by remember { mutableStateOf<LocalTime?>(null) }
    var priority by remember { mutableStateOf<Int?>(null) }
    var place by remember { mutableStateOf(TaskPlace(draft.spaceId)) }
    var labels by remember { mutableStateOf<List<Tag>?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var toAccount by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf("") }

    val accounts = data(Resources.accounts).orEmpty().filter { it.archivedAt == null }
    val categories = data(Resources.categories).orEmpty()
    val recent = data(Resources.transactions)?.expenses.orEmpty()
    val tags = data(Resources.tags).orEmpty()
    val home = homeCurrency()
    val entry = remember(text, tags, home, accounts) { readQuickEntry(text, Days.now().toLocalDateTime(), home, setOf(home, "USD", "EUR", "GBP", "EGP", "SAR", "AED") + accounts.map { it.currency }, tags.map(Tag::name)) }
    val kind = kindPicked?.let(EntryKind::valueOf) ?: entry.kind
    val shownDay = day ?: entry.day
    val shownTime = time ?: entry.time
    val shownPriority = priority ?: entry.priority
    val shownLabels = labels ?: tags.filter { tag -> entry.tags.any { it.equals(tag.name, true) } }
    val known = remember(entry.title, recent) { recent.firstOrNull { it.title.equals(entry.title, true) } }
    val flow = direction ?: if (entry.received) "received" else known?.direction?.takeIf { it != "transfer" } ?: "spent"
    val chosenAccount = account ?: known?.accountId ?: core.settings.text(LAST_ACCOUNT)?.takeIf { id -> accounts.any { it.id == id } }
    val currency = entry.currency ?: accounts.find { it.id == chosenAccount }?.currency ?: home
    val minor = Money.typed(amount, currency) ?: entry.amountMinor
    val chosenCategory = category ?: known?.takeIf { it.direction == flow }?.category
    val ready = when (kind) {
        EntryKind.Expense -> minor != null && minor > 0 && (entry.title.isNotBlank() || flow == "transfer") && (flow != "transfer" || chosenAccount != null && toAccount != null && toAccount != chosenAccount)
        EntryKind.Bookmark -> entry.url != null
        else -> text.isNotBlank()
    }

    fun save(another: Boolean) {
        val title = entry.title.ifBlank { if (kind == EntryKind.Expense) "Transfer" else text.trim() }
        when (kind) {
            EntryKind.Task -> core.act.createTask(title, shownDay, shownTime, shownPriority, place.spaceId, place.listId, tagIds = shownLabels.map(Tag::id))
            EntryKind.Expense -> {
                core.act.createExpense(title, minor!!, currency, shownDay ?: Days.today(), flow, chosenCategory.takeIf { flow != "transfer" }, chosenAccount, toAccount.takeIf { flow == "transfer" })
                core.settings.keep(LAST_ACCOUNT, chosenAccount)
            }
            EntryKind.Event -> {
                val from = shownTime
                val until = end ?: entry.endTime ?: from?.plusHours(1)
                val on = shownDay ?: Days.today()
                core.act.saveEvent(Event(localId(), title = title, startsOn = on.toString(), startTime = from?.toString()?.take(5), endsOn = (if (from != null && until != null && until <= from) on.plusDays(1) else on).toString(), endTime = until?.toString()?.take(5), reminderMinutes = 15.takeIf { from != null }), existing = false)
            }
            EntryKind.Note -> core.act.quickNote(text.trim())
            EntryKind.Bookmark -> core.act.saveBookmark(entry.url!!, entry.title)
        }
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        text = ""
        amount = ""
        category = null
        if (another) focus.requestFocus() else {
            core.store.say("Added ${title.take(60)}")
            onClose()
        }
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    BareField(
        text,
        { text = it },
        "What to add",
        Modifier.focusRequester(focus).padding(horizontal = 20.dp, vertical = 10.dp),
        style = Type.heading,
        placeholder = when (kindPicked) {
            "Expense" -> "Lunch 120"
            "Event" -> "Dinner with Sara Friday 8pm-10pm"
            "Note" -> "Write anything"
            "Bookmark" -> "Paste a link"
            else -> "Call the bank tomorrow 5pm"
        },
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    Pills(Modifier.padding(top = 6.dp)) { EntryKind.entries.forEach { option -> Pill(option.label, option == kind) { kindPicked = option.name } } }
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (kind) {
            EntryKind.Task -> Pills {
                Pill(shownDay?.let(Days::label) ?: "Date", shownDay != null, Icons.calendar, onClear = shownDay?.let { { day = null } }.takeIf { entry.day == null }) { picking = "day" }
                Pill(shownTime?.let(Days::clock) ?: "Time", shownTime != null, Icons.clock) { picking = "time" }
                Pill(if (shownPriority == 0) "Priority" else priorities[shownPriority], shownPriority > 0, Icons.flag, dot = priorityColor(shownPriority).takeIf { shownPriority > 0 }) { picking = "priority" }
                Pill(place.label() ?: "Your tasks", place != TaskPlace(), Icons.list) { picking = "place" }
                Pill(if (shownLabels.isEmpty()) "Labels" else shownLabels.joinToString { it.name }, shownLabels.isNotEmpty()) { picking = "labels" }
            }
            EntryKind.Event -> Pills {
                Pill(Days.label(shownDay ?: Days.today()), true, Icons.calendar) { picking = "day" }
                Pill(shownTime?.let(Days::clock) ?: "All day", shownTime != null, Icons.clock) { picking = "time" }
                if (shownTime != null) Pill("until ${Days.clock(end ?: entry.endTime ?: shownTime.plusHours(1))}", end != null || entry.endTime != null) { picking = "end" }
            }
            EntryKind.Expense -> {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (entry.amountMinor != null && amount.isEmpty()) MoneyText(entry.amountMinor, currency, Type.display, color = if (flow == "received" || flow == "refund") Tone.live else Tone.ink)
                    else Field(amount, { amount = it }, "Amount in $currency", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), style = Type.heading)
                }
                Pills {
                    listOf("spent" to "Spent", "received" to "Received", "refund" to "Refund", "transfer" to "Transfer").forEach { (value, label) -> Pill(label, flow == value) { direction = value } }
                    Pill(Days.label(shownDay ?: Days.today()), shownDay != null, Icons.calendar) { picking = "day" }
                }
                if (flow != "transfer") Pills {
                    categories.filter { (it.kind == "income") == (flow == "received") }.sortedByDescending { if (it.name == chosenCategory) Int.MAX_VALUE else it.uses }.forEach { option ->
                        Pill(option.name.sentence(), option.name == chosenCategory, categoryIcon(option)) { category = option.name }
                    }
                }
                if (accounts.isNotEmpty()) Pills { accounts.forEach { option -> Pill(if (flow == "transfer") "From ${option.name}" else option.name, option.id == chosenAccount, dot = Tone.of(option.colour)) { account = option.id } } }
                if (flow == "transfer") Pills { accounts.filter { it.id != chosenAccount }.forEach { option -> Pill("To ${option.name}", option.id == toAccount, dot = Tone.of(option.colour)) { toAccount = option.id } } }
            }
            EntryKind.Bookmark -> Words(entry.url ?: "Paste or type a web address.", Type.small, Modifier.padding(horizontal = 20.dp), lines = 2)
            EntryKind.Note -> Unit
        }
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Add another", { save(another = true) }, Modifier.weight(1f), enabled = ready)
            PrimaryButton("Add", { save(another = false) }, Modifier.weight(1f), enabled = ready)
        }
    }

    when (picking) {
        "day" -> DateSheet("Date", shownDay, { picking = "" }) { day = it }
        "time" -> TimeSheet("Time", shownTime, { picking = "" }) {
            time = it
            if (shownDay == null) day = if (it > Days.now().toLocalTime()) Days.today() else Days.today().plusDays(1)
        }
        "end" -> TimeSheet("Ends", end ?: entry.endTime ?: shownTime?.plusHours(1), { picking = "" }) { end = it }
        "priority" -> PrioritySheet(shownPriority, { picking = "" }) { priority = it }
        "place" -> PlaceSheet(place, { picking = "" }) { place = it }
        "labels" -> LabelSheet(place.spaceId, shownLabels, { picking = "" }) { labels = it }
    }
}
