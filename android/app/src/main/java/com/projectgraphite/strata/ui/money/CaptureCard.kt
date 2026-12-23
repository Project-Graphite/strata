package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    val account = data(Resources.accounts)?.find { it.id == suggestion.accountId }
    var editing by remember { mutableStateOf(false) }
    var ignoring by remember { mutableStateOf(false) }
    val direction = suggestion.direction ?: "spent"
    val title = suggestion.title ?: suggestion.merchant ?: capture.sender
    val day = suggestion.occurredOn ?: Days.local(capture.receivedAt).toLocalDate().toString()
    val complete = suggestion.amountMinor != null && suggestion.currency != null && suggestion.transfer == null
    Panel(modifier, onClick = { editing = true }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            categories.find { it.name == suggestion.category }.let { Badge(categoryIcon(it), Tone.of(it?.colour)) }
            Column(Modifier.weight(1f)) {
                Words(title, Type.strong, lines = 1)
                Words(listOfNotNull(suggestion.category?.sentence(), account?.name ?: suggestion.cardDigits?.let { "Card $it" }, Days.label(day)).joinToString(" · "), Type.small, lines = 1)
            }
            if (complete) MoneyText(suggestion.amountMinor, suggestion.currency, Type.heading, color = if (direction == "spent") Tone.ink else Tone.live, sign = if (direction == "spent") "" else "+")
        }
        if (!complete) Words(capture.text, Type.small, Modifier.padding(top = 10.dp), lines = 3)
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Ignore", { ignoring = true }, Modifier.weight(1f))
            if (complete) PrimaryButton("Save", { core.act.record(capture, title, suggestion.amountMinor, suggestion.currency, direction, suggestion.category, suggestion.accountId, day) }, Modifier.weight(1f), icon = Icons.check)
            else PrimaryButton("Fill in", { editing = true }, Modifier.weight(1f))
        }
    }
    if (editing) CaptureSheet(capture, categories, title, day) { editing = false }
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
    var direction by remember { mutableStateOf(suggestion.direction ?: "spent") }
    var category by remember { mutableStateOf(suggestion.category) }
    var account by remember { mutableStateOf(suggestion.accountId) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Words(capture.text, Type.small, Modifier.padding(horizontal = 20.dp))
        Field(title, { title = it }, "What it was", Modifier.padding(horizontal = 20.dp))
        Field(amount, { amount = it }, "Amount in $currency", Modifier.padding(horizontal = 20.dp), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Pills { listOf("spent" to "Spent", "received" to "Received", "refund" to "Refund").forEach { (value, label) -> Pill(label, direction == value) { direction = value } } }
        CategoryPills(categories, direction, category) { category = it }
        Pills { data(Resources.accounts).orEmpty().filter { it.archivedAt == null }.forEach { Pill(it.name, it.id == account, dot = Tone.of(it.colour)) { account = it.id } } }
        PrimaryButton("Save", {
            core.act.record(capture, title.trim(), Money.typed(amount, currency)!!, currency, direction, category, account, day)
            onClose()
        }, Modifier.padding(horizontal = 20.dp).align(Alignment.End), enabled = title.isNotBlank() && (Money.typed(amount, currency) ?: 0) > 0)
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
            if (captures.isEmpty()) item { Empty(Icons.check, "All caught up", "Bank messages that need a look show up here.") }
            captures.forEach { capture ->
                item(capture.id) {
                    CaptureCard(capture, Modifier.animateItem())
                    Gap(10.dp)
                }
            }
        }
    }
}
