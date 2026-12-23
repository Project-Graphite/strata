package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.layout.Arrangement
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
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Asset
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.SavingsGoal
import com.projectgraphite.strata.model.addTo
import com.projectgraphite.strata.model.assetKinds
import com.projectgraphite.strata.model.delete
import com.projectgraphite.strata.model.saveAsset
import com.projectgraphite.strata.model.saveSavings
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Ring
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.homeCurrency
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch

@Composable
fun WealthScreen() {
    val view by watch(Resources.netWorth)
    val goals = data(Resources.savings).orEmpty()
    var asset by remember { mutableStateOf<Asset?>(null) }
    var goal by remember { mutableStateOf<SavingsGoal?>(null) }
    var form by remember { mutableStateOf("") }
    Detail("Net worth") {
        loaded(view) { worth ->
            item("total") {
                Panel {
                    Words("Everything together", Type.small)
                    MoneyText(worth.totalMinor, worth.currency, Type.display, Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Fact("Accounts", worth.accountsMinor, worth.currency)
                        Fact("Things you own", worth.assetsMinor, worth.currency)
                        if (worth.installmentsMinor != 0L) Fact("Instalments left", worth.installmentsMinor, worth.currency, Tone.warn)
                    }
                }
            }
            item("goals") { Heading("Savings goals", action = "Add") { goal = null; form = "goal" } }
            if (goals.isEmpty()) item("no-goals") { Panel(onClick = { form = "goal" }) { Words("Save towards something, like a trip or a new laptop.", color = Tone.muted) } }
            panelItems(goals, SavingsGoal::id) { entry ->
                val saved = entry.savedMinor ?: 0
                Line(
                    entry.name,
                    subtitle = "${Money.plain(saved, entry.currency)} of ${Money.format(entry.targetMinor, entry.currency)}${entry.dueOn?.let { " by ${Days.label(it)}" }.orEmpty()}",
                    leading = { Ring(saved.toFloat() / entry.targetMinor.coerceAtLeast(1), Tone.live, 38.dp) { Words("${saved * 100 / entry.targetMinor.coerceAtLeast(1)}", Type.tiny, color = Tone.ink) } },
                ) { goal = entry; form = "goal-menu" }
            }
            item("assets") { Heading("Things you own", action = "Add") { asset = null; form = "asset" } }
            if (worth.assets.isEmpty()) item("no-assets") { Panel(onClick = { form = "asset" }) { Words("Add gold, certificates, property or a car to count them in.", color = Tone.muted) } }
            panelItems(worth.assets, Asset::id) { entry ->
                Line(
                    entry.name,
                    subtitle = listOfNotNull(assetKinds.find { it.first == entry.kind }?.second, entry.ratePercent?.let { "$it% a year" }, entry.maturesOn?.let { "until ${Days.label(it)}" }).joinToString(" · "),
                    leading = { Badge(Icons.sparkle) },
                    trailing = { Words(Money.format(entry.valueMinor, entry.currency), Type.number, lines = 1) },
                ) { asset = entry; form = "asset-menu" }
            }
        }
    }
    when (form) {
        "goal-menu" -> goal?.let { entry ->
            MenuSheet(
                listOfNotNull(
                    if (entry.accountId == null) MenuItem("Add money", Icons.plus) { form = "goal-add" } else null,
                    MenuItem("Edit", Icons.journal) { form = "goal" },
                    MenuItem("Delete", Icons.trash, danger = true) { core.act.delete(entry) },
                ),
                { if (form == "goal-menu") form = "" },
                entry.name,
            )
        }
        "asset-menu" -> asset?.let { entry -> MenuSheet(listOf(MenuItem("Edit", Icons.journal) { form = "asset" }, MenuItem("Delete", Icons.trash, danger = true) { core.act.delete(entry) }), { if (form == "asset-menu") form = "" }, entry.name) }
        "goal-add" -> goal?.let { entry ->
            var amount by remember { mutableStateOf<Long?>(null) }
            FormSheet("Add to ${entry.name}", "Add", { form = "" }, enabled = (amount ?: 0) > 0, onSubmit = {
                core.act.addTo(entry, amount!!)
                form = ""
            }) { AmountField("Amount", null, entry.currency) { amount = it } }
        }
        "goal" -> GoalForm(goal) { form = "" }
        "asset" -> AssetForm(asset) { form = "" }
    }
}

@Composable
private fun GoalForm(existing: SavingsGoal?, onClose: () -> Unit) {
    val currency = homeCurrency()
    var goal by remember { mutableStateOf(existing ?: SavingsGoal(localId(), null, "", currency, 0, 0)) }
    FormSheet(if (existing == null) "New savings goal" else "Edit savings goal", "Save", onClose, enabled = goal.name.isNotBlank() && goal.targetMinor > 0, onSubmit = {
        core.act.saveSavings(goal.copy(name = goal.name.trim()), existing != null)
        onClose()
    }) {
        Field(goal.name, { goal = goal.copy(name = it) }, "Name")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            AmountField("Target", goal.targetMinor.takeIf { it > 0 }, goal.currency, Modifier.weight(1f)) { goal = goal.copy(targetMinor = it ?: 0) }
            CurrencyField(goal.currency, Modifier.weight(1f)) { goal = goal.copy(currency = it) }
        }
        DateField("By", goal.dueOn?.let(Days::day)) { goal = goal.copy(dueOn = it.toString()) }
        AccountField("Follow the balance of", goal.accountId) { goal = goal.copy(accountId = it) }
    }
}

@Composable
private fun AssetForm(existing: Asset?, onClose: () -> Unit) {
    val currency = homeCurrency()
    var asset by remember { mutableStateOf(existing ?: Asset(localId(), "", "gold", currency, 0)) }
    var rate by remember { mutableStateOf(asset.ratePercent?.toString().orEmpty()) }
    FormSheet(if (existing == null) "Add something you own" else "Edit ${existing.name}", "Save", onClose, enabled = asset.name.isNotBlank() && asset.valueMinor > 0, onSubmit = {
        core.act.saveAsset(asset.copy(name = asset.name.trim(), ratePercent = rate.toDoubleOrNull()), existing != null)
        onClose()
    }) {
        Field(asset.name, { asset = asset.copy(name = it) }, "Name")
        ChoiceField("Kind", assetKinds.map { (value, label) -> Choice(value, label) }, asset.kind) { asset = asset.copy(kind = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            AmountField("Worth", asset.valueMinor.takeIf { it > 0 }, asset.currency, Modifier.weight(1f)) { asset = asset.copy(valueMinor = it ?: 0) }
            CurrencyField(asset.currency, Modifier.weight(1f)) { asset = asset.copy(currency = it) }
        }
        if (asset.kind == "certificate") {
            Field(rate, { rate = it }, "Interest a year, in percent", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            DateField("Matures on", asset.maturesOn?.let(Days::day)) { asset = asset.copy(maturesOn = it.toString()) }
        }
    }
}
