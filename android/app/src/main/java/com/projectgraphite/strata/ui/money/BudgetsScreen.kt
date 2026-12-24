package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.Budget
import com.projectgraphite.strata.model.Category
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.saveBudget
import com.projectgraphite.strata.model.saveCategories
import com.projectgraphite.strata.model.savePlan
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.categoryIcon
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch

@Composable
fun BudgetsScreen() {
    val view by watch(Resources.month())
    val categories = data(Resources.categories).orEmpty()
    var editing by remember { mutableStateOf<Category?>(null) }
    var picking by remember { mutableStateOf("") }
    Detail("Budgets") {
        loaded(view) { month ->
            val plan = month.plan
            item("plan") {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        listOf(
                            { Setting("Monthly budget", plan.budgetMinor?.let { Money.format(it, plan.currency ?: month.currency) }, Icons.wallet) { picking = "budget" } },
                            { Setting("Month starts on day", plan.startDay.toString(), Icons.calendar) { picking = "start" } },
                            {
                                Row(Modifier.padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Words("Carry what is left to next month", Type.body, Modifier.weight(1f).padding(vertical = 14.dp), color = Tone.soft)
                                    Switch(plan.rollover, { core.act.savePlan(plan.copy(rollover = it)) }, "Carry what is left to next month")
                                }
                            },
                        ),
                    )
                }
            }
            listOf("expense" to "Spending categories", "income" to "Income categories").forEach { (kind, title) ->
                item("heading:$kind") { Heading(title, action = "Add") { editing = Category("", "blue", kind = kind) } }
                panelItems(categories.filter { it.kind == kind }, { "$kind:${it.name}" }) { category ->
                    val budget = month.budgets.find { it.category == category.name }
                    Line(category.name.sentence(), leading = { Badge(categoryIcon(category), Tone.of(category.colour)) }, trailing = { if (kind == "expense") Words(budget?.let { Money.format(it.amountMinor, it.currency) } ?: "No budget", Type.number, color = if (budget == null) Tone.faint else Tone.ink) }) { editing = category }
                }
            }
        }
    }
    val month = view.data ?: return
    when (picking) {
        "budget" -> {
            var amount by remember { mutableStateOf(month.plan.budgetMinor) }
            var currency by remember { mutableStateOf(month.plan.currency ?: month.currency) }
            FormSheet("Monthly budget", "Save", { picking = "" }, enabled = true, onSubmit = {
                core.act.savePlan(month.plan.copy(budgetMinor = amount?.takeIf { it > 0 }, currency = currency.takeIf { (amount ?: 0) > 0 }))
                picking = ""
            }) {
                AmountField("Budget", amount, currency) { amount = it }
                CurrencyField(currency) { currency = it }
                Words("Leave it empty to have no overall budget.", Type.small)
            }
        }
        "start" -> ChoiceSheet("Month starts on day", (1..28).map { Choice(it, it.toString()) }, month.plan.startDay, { picking = "" }) { core.act.savePlan(month.plan.copy(startDay = it)) }
    }
    editing?.let { category -> CategoryForm(category, categories, month.budgets.find { it.category == category.name }, month.currency) { editing = null } }
}

@Composable
private fun CategoryForm(existing: Category, all: List<Category>, budget: Budget?, monthCurrency: String, onClose: () -> Unit) {
    val currency = budget?.currency ?: monthCurrency
    var category by remember { mutableStateOf(existing) }
    var amount by remember { mutableStateOf(budget?.amountMinor) }
    val new = existing.name.isEmpty()
    val name = category.name.trim()
    FormSheet(if (new) "New category" else existing.name.sentence(), "Save", onClose, enabled = name.isNotEmpty() && all.none { it.name == name && it.name != existing.name }, onSubmit = {
        val saved = category.copy(name = if (existing.name == "other") "other" else name)
        if (saved != existing) core.act.saveCategories(if (new) all + saved else all.map { if (it.name == existing.name) saved else it }, if (new || saved.name == existing.name) emptyMap() else mapOf(saved.name to existing.name))
        if (amount != budget?.amountMinor) core.act.saveBudget(saved.name, amount?.takeIf { it > 0 }, currency)
        onClose()
    }) {
        if (existing.name != "other") Field(category.name, { category = category.copy(name = it) }, "Name")
        if (new) Segments(listOf("expense" to "Spending", "income" to "Income"), category.kind, { category = category.copy(kind = it) })
        if (category.kind == "expense") AmountField("Budget a month", amount, currency) { amount = it }
        ColourField(category.colour) { category = category.copy(colour = it) }
        if (!new && existing.name != "other") TextAction("Delete this category", {
            core.act.saveCategories(all.filter { it.name != existing.name })
            onClose()
        }, color = Tone.danger)
    }
}
