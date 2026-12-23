package com.projectgraphite.strata.ui.money

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Transactions
import com.projectgraphite.strata.model.fileMerchant
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.ExpenseRow
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.SaveBar
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.DateSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Pill
import com.projectgraphite.strata.ui.design.Pills
import com.projectgraphite.strata.ui.design.SearchBox
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.Skeleton
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch
import java.io.IOException
import kotlinx.coroutines.delay

private val directions = listOf("spent" to "Spent", "received" to "Received", "refund" to "Refund", "transfer" to "Transfer")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(query: String, title: String) {
    val navigator = LocalNavigator.current
    val categories = data(Resources.categories).orEmpty()
    val accounts = data(Resources.accounts).orEmpty()
    var typed by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf("") }
    val filter = listOfNotNull(query.takeIf(String::isNotEmpty), searched.takeIf(String::isNotBlank)?.let { "q=${Uri.encode(it.trim())}" }, direction?.let { "direction=$it" }, category?.let { "category=${Uri.encode(it)}" }, account?.let { "account=$it" }).joinToString("&")
    val view by watch(Resources.transactions(filter))
    var older by remember(filter, view.data) { mutableStateOf<List<Transactions>>(emptyList()) }
    var failed by remember(filter, view.data) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { list.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) > totalItemsCount - 12 } } }
    val next = (older.lastOrNull() ?: view.data)?.next

    LaunchedEffect(typed) {
        delay(250)
        searched = typed
    }
    LaunchedEffect(nearEnd, next, failed) {
        if (!nearEnd || next == null || failed) return@LaunchedEffect
        try {
            older += json.decodeFromString(Transactions.serializer(), core.api.send("GET", "/me/expenses?limit=100&cursor=${Uri.encode(next)}${if (filter.isEmpty()) "" else "&$filter"}").body)
        } catch (_: IOException) {
            failed = true
        } catch (_: ApiException) {
            failed = true
        }
    }

    Detail(title, state = list) {
        item("search") {
            SearchBox(typed, { typed = it }, "Search transactions", Modifier.padding(horizontal = Gutter).padding(bottom = 10.dp))
            Pills(Modifier.padding(bottom = 4.dp)) {
                Pill(directions.find { it.first == direction }?.second ?: "Any type", direction != null, onClear = direction?.let { { direction = null } }) { picking = "direction" }
                if ("category=" !in query) Pill(category?.sentence() ?: "Any category", category != null, onClear = category?.let { { category = null } }) { picking = "category" }
                if (accounts.isNotEmpty() && "account=" !in query) Pill(accounts.find { it.id == account }?.name ?: "Any account", account != null, onClear = account?.let { { account = null } }) { picking = "account" }
            }
        }
        loaded(view, 10) { first ->
            val pages = listOf(first) + older
            val totals = pages.flatMap { it.days }.associateBy { it.day }
            val expenses = pages.flatMap { it.expenses }.distinctBy(Expense::id)
            if (expenses.isEmpty()) item("none") { Empty(Icons.wallet, "No transactions", if (filter.isEmpty()) "Add one with the plus button." else "Nothing matches these filters.") }
            expenses.groupBy(Expense::spentOn).forEach { (day, entries) ->
                stickyHeader("day:$day") {
                    Row(Modifier.fillMaxWidth().background(Tone.paper).padding(start = Gutter + 4.dp, end = Gutter + 16.dp, top = 14.dp, bottom = 8.dp)) {
                        Words(Days.label(day), Type.label, Modifier.weight(1f))
                        totals[day]?.takeIf { it.spentMinor > 0 }?.let { Words(Money.plain(it.spentMinor, first.currency), Type.label) }
                    }
                }
                panelItems(entries, Expense::id) { expense -> ExpenseRow(expense, categories.find { it.name == expense.category }, accounts.find { it.id == expense.accountId }?.name) { navigator.open(Route.Transaction(expense.id)) } }
            }
            if (failed) item("retry") { TextAction("Load more", { failed = false }, Modifier.padding(Gutter)) } else if (next != null) item("more") {
                Gap(8.dp)
                Skeleton(2)
            }
        }
    }
    when (picking) {
        "direction" -> ChoiceSheet("Type", directions.map { (value, label) -> Choice(value, label) }, direction, { picking = "" }) { direction = it }
        "category" -> ChoiceSheet("Category", categories.map { Choice(it.name, it.name.sentence(), dot = Tone.of(it.colour)) }, category, { picking = "" }) { category = it }
        "account" -> ChoiceSheet("Account", accounts.map { Choice(it.id, it.name, dot = Tone.of(it.colour)) }, account, { picking = "" }) { account = it }
    }
}

@Composable
fun TransactionScreen(id: String) {
    val navigator = LocalNavigator.current
    val listed = data(Resources.transactions)?.expenses?.find { it.id == id }
    val view by watch(Resources.expense(id))
    val categories = data(Resources.categories).orEmpty()
    val accounts = data(Resources.accounts).orEmpty()
    var edited by remember { mutableStateOf<Expense?>(null) }
    var amount by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf("") }
    val saved = view.data ?: listed
    val expense = edited ?: saved
    val minor = amount?.let { Money.typed(it, expense?.currency ?: "USD") } ?: expense?.amountMinor
    val changed = saved != null && (edited != null && edited != saved || minor != saved.amountMinor)
    val valid = expense != null && (minor ?: 0) > 0 && expense.title.isNotBlank() && (expense.direction != "transfer" || expense.accountId != null && expense.toAccountId != null && expense.accountId != expense.toAccountId)

    fun discard() {
        edited = null
        amount = null
    }

    fun save() {
        if (edited == null && amount == null || !changed || !valid) return
        core.act.updateExpense(saved, expense.copy(amountMinor = minor!!, title = expense.title.trim(), toAccountId = expense.toAccountId.takeIf { expense.direction == "transfer" }))
        discard()
        core.store.say("Saved")
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f)) {
            Detail("Transaction", actions = {
                if (saved != null) IconAction(Icons.trash, "Move to trash", {
                    discard()
                    core.act.trash(saved)
                    navigator.back()
                })
            }) {
                loaded(if (saved != null) view.copy(data = saved) else view) { stored ->
                    val shown = edited ?: stored
                    item("amount") {
                        Field(amount ?: Money.editable(shown.amountMinor, shown.currency), { amount = it }, "Amount in ${shown.currency}", Modifier.padding(horizontal = Gutter, vertical = 8.dp), style = Type.display, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Segments(directions, shown.direction, { edited = shown.copy(direction = it) }, Modifier.padding(vertical = 8.dp))
                    }
                    item("facts") {
                        Panel(padding = PaddingValues(0.dp)) {
                            Divided(
                                listOfNotNull(
                                    { BareField(shown.title, { edited = shown.copy(title = it) }, "What it was", Modifier.padding(16.dp), Type.strong, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), single = true) },
                                    if (shown.direction == "transfer") null else ({ Setting("Category", shown.category.sentence(), Icons.list) { picking = "category" } }),
                                    { Setting("Date", Days.label(shown.spentOn), Icons.calendar) { picking = "day" } },
                                    { Setting(if (shown.direction == "transfer") "From" else "Account", accounts.find { it.id == shown.accountId }?.name, Icons.card, onClear = shown.accountId?.let { { edited = shown.copy(accountId = null) } }) { picking = "account" } },
                                    if (shown.direction != "transfer") null else ({ Setting("To", accounts.find { it.id == shown.toAccountId }?.name, Icons.card) { picking = "to" } }),
                                ),
                            )
                        }
                    }
                    item("note") {
                        Heading("Note")
                        Panel { BareField(shown.note, { edited = shown.copy(note = it) }, "Add a note", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) }
                    }
                    val origin = listOfNotNull(
                        stored.merchant?.let { "Paid to $it" },
                        stored.cardDigits?.let { "with card $it" },
                        when (stored.source) {
                            "sms" -> "from a bank message"
                            "import" -> "from an imported statement"
                            else -> null
                        },
                    )
                    if (origin.isNotEmpty()) item("origin") { Words(origin.joinToString(", ").sentence(), Type.small, Modifier.padding(horizontal = Gutter + 4.dp, vertical = 14.dp)) }
                    if (stored.merchant != null && shown.category != stored.category) item("rule") {
                        TextAction("Always file ${stored.merchant} under ${shown.category.sentence()}", {
                            core.act.fileMerchant(stored.merchant, shown.category)
                            core.store.say("Saved as a rule")
                        }, Modifier.padding(horizontal = Gutter - 4.dp))
                    }
                }
            }
        }
        SaveBar(changed, valid, { discard() }, { save() })
    }
    if (expense == null) return
    when (picking) {
        "category" -> ChoiceSheet("Category", categories.sortedByDescending { it.uses }.map { Choice(it.name, it.name.sentence(), dot = Tone.of(it.colour)) }, expense.category, { picking = "" }) { edited = expense.copy(category = it) }
        "day" -> DateSheet("Date", Days.day(expense.spentOn), { picking = "" }) { edited = expense.copy(spentOn = it.toString()) }
        "account", "to" -> ChoiceSheet("Account", accounts.filter { it.archivedAt == null }.map { Choice(it.id, it.name, it.currency, dot = Tone.of(it.colour)) }, if (picking == "to") expense.toAccountId else expense.accountId, { picking = "" }) { edited = if (picking == "to") expense.copy(toAccountId = it) else expense.copy(accountId = it) }
    }
}
