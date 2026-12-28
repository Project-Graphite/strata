package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.Capture
import com.projectgraphite.strata.model.Category
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.categoryIcon
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Pill
import com.projectgraphite.strata.ui.design.Pills
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.homeCurrency
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch

@Composable
fun CaptureCard(capture: Capture, modifier: Modifier = Modifier) {
    val suggestion = capture.suggestion
    val categories = data(Resources.categories).orEmpty()
    val accounts = data(Resources.accounts).orEmpty()
    val account = accounts.find { it.id == suggestion.accountId }
    val from = accounts.find { it.id == suggestion.transfer?.fromAccountId }
    val to = accounts.find { it.id == suggestion.transfer?.toAccountId }
    val moved = from != null && to != null
    var editing by remember { mutableStateOf(false) }
    var ignoring by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val direction = suggestion.direction ?: "spent"
    val title = suggestion.title ?: suggestion.merchant ?: capture.sender
    val day = suggestion.occurredOn ?: Days.local(capture.receivedAt).toLocalDate().toString()
    val complete = suggestion.complete(accounts.isNotEmpty()) && (moved || suggestion.transfer == null)
    val recordOn = { accountId: String? -> core.act.record(capture, title, suggestion.amountMinor!!, suggestion.currency!!, direction, suggestion.category, accountId, day) }
    val unplaced = !complete && suggestion.transfer == null && suggestion.complete(false)
    Panel(modifier, onClick = { editing = true }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            categories.find { it.name == suggestion.category }.let { Badge(categoryIcon(it), Tone.of(it?.colour)) }
            Column(Modifier.weight(1f)) {
                Words(title, Type.strong, lines = 1)
                Words((if (moved) listOf("Moved from ${from.name} to ${to.name}?", Days.label(day)) else listOfNotNull(suggestion.category?.sentence(), account?.name ?: suggestion.cardDigits?.let { "Card $it" }, Days.label(day))).joinToString(" · "), Type.small, lines = 1)
            }
            if (suggestion.amountMinor != null && suggestion.currency != null) MoneyText(suggestion.amountMinor, suggestion.currency, Type.heading, color = if (direction == "spent") Tone.ink else Tone.live, sign = if (direction == "spent") "" else "+")
        }
        if (!complete) Words(capture.text, Type.small, Modifier.padding(top = 10.dp), lines = 3)
        if (unplaced) {
            Words(if (direction == "received") "Which account did it go to?" else "Which account paid?", Type.small, Modifier.padding(top = 12.dp, bottom = 8.dp), color = Tone.ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.filter { it.archivedAt == null }.forEach { Pill(it.name, false, dot = it.colour?.let(Tone::of)) { recordOn(it.id) } }
                Pill("New account…", false) { adding = true }
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Ignore", { ignoring = true }, Modifier.weight(1f))
            if (complete) PrimaryButton(
                "Save",
                {
                    if (moved) core.act.record(capture, "Transfer", suggestion.amountMinor!!, suggestion.currency!!, "transfer", null, from.id, day, to.id)
                    else recordOn(suggestion.accountId)
                },
                Modifier.weight(1f),
                icon = Icons.check,
            )
            else if (unplaced) QuietButton("Edit", { editing = true }, Modifier.weight(1f))
            else PrimaryButton("Fill in", { editing = true }, Modifier.weight(1f))
        }
    }
    if (editing) CaptureSheet(capture, categories, title, day) { editing = false }
    if (adding) AccountForm(null, capture, { recordOn(it.id) }) { adding = false }
    if (ignoring) MenuSheet(
        listOfNotNull(
            MenuItem("Ignore this one", Icons.close) { core.act.ignore(capture) },
            suggestion.merchant?.let { MenuItem("Always ignore $it", Icons.close) { core.act.ignore(capture, "merchant") } },
            suggestion.cardDigits?.let { MenuItem("Always ignore card $it", Icons.close) { core.act.ignore(capture, "card") } },
            MenuItem("Always ignore ${capture.sender}", Icons.close) { core.act.ignore(capture, "sender") },
        ),
        { ignoring = false },
    )
}

@Composable
private fun CaptureSheet(capture: Capture, categories: List<Category>, guessedTitle: String, day: String, onClose: () -> Unit) = Sheet(onClose, "Bank message") {
    val suggestion = capture.suggestion
    val currency = suggestion.currency ?: homeCurrency()
    var title by remember { mutableStateOf(guessedTitle) }
    var amount by remember { mutableStateOf(suggestion.amountMinor?.let { Money.editable(it, currency) }.orEmpty()) }
    val accounts = data(Resources.accounts).orEmpty().filter { it.archivedAt == null }
    var direction by remember { mutableStateOf(if (suggestion.transfer != null) "transfer" else suggestion.direction ?: "spent") }
    var category by remember { mutableStateOf(suggestion.category) }
    var account by remember { mutableStateOf(suggestion.transfer?.fromAccountId ?: suggestion.accountId) }
    var toAccount by remember { mutableStateOf(suggestion.transfer?.toAccountId) }
    val transfer = direction == "transfer"
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Words(capture.text, Type.small, Modifier.padding(horizontal = 20.dp))
        Field(title, { title = it }, "Description", Modifier.padding(horizontal = 20.dp))
        Field(amount, { amount = it }, "Amount in $currency", Modifier.padding(horizontal = 20.dp), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Pills { (listOf("spent" to "Spent", "received" to "Received", "refund" to "Refund") + listOfNotNull(("transfer" to "Transfer").takeIf { accounts.size > 1 })).forEach { (value, label) -> Pill(label, direction == value) { direction = value } } }
        if (!transfer) CategoryPills(categories, direction, category) { category = it }
        if (transfer) Words("From", Type.small, Modifier.padding(horizontal = 20.dp))
        Pills { accounts.forEach { Pill(it.name, it.id == account, dot = Tone.of(it.colour)) { account = it.id } } }
        if (transfer) {
            Words("To", Type.small, Modifier.padding(horizontal = 20.dp))
            Pills { accounts.filter { it.id != account }.forEach { Pill(it.name, it.id == toAccount, dot = Tone.of(it.colour)) { toAccount = it.id } } }
        }
        PrimaryButton("Save", {
            core.act.record(capture, title.trim(), Money.typed(amount, currency)!!, currency, direction, category.takeIf { !transfer }, account, day, toAccount.takeIf { transfer })
            onClose()
        }, Modifier.padding(horizontal = 20.dp).align(Alignment.End), enabled = title.isNotBlank() && (Money.typed(amount, currency) ?: 0) > 0 && (!transfer || (account != null && toAccount != null && toAccount != account)))
    }
}

@Composable
fun CategoryPills(categories: List<Category>, direction: String, selected: String?, onPick: (String) -> Unit) = Pills {
    val offered = categories.filter { (it.kind == "income") == (direction == "received") }
    remember(offered) { offered.sortedByDescending { if (it.name == selected) Int.MAX_VALUE else it.uses } }.forEach { Pill(it.name.sentence(), it.name == selected, categoryIcon(it)) { onPick(it.name) } }
}

@Composable
fun CapturesScreen() {
    val view by watch(Resources.captures)
    Detail("To confirm") {
        loaded(view) { captures ->
            if (captures.isEmpty()) item { Empty(Icons.check, "All caught up", "Bank messages that need your review appear here.") }
            val complete = captures.filter { it.suggestion.complete() }
            if (complete.size > 1) item("all") { PrimaryButton("Save all ${complete.size}", { core.act.recordAll(complete) }, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp), icon = Icons.check) }
            captures.sortedBy { !it.suggestion.complete() }.forEach { capture ->
                item(capture.id) {
                    CaptureCard(capture, Modifier.animateItem())
                    Gap(10.dp)
                }
            }
        }
    }
}
