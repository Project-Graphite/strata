package com.projectgraphite.strata.ui.money

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.Category
import com.projectgraphite.strata.model.CategorySpend
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.SpendingMonth
import com.projectgraphite.strata.ui.ExpenseRow
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.RootHeader
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.Scrolling
import com.projectgraphite.strata.ui.categoryIcon
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.today.passed
import com.projectgraphite.strata.ui.watch
import java.time.YearMonth

@Composable
fun MoneyScreen() {
    val navigator = LocalNavigator.current
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    val current by watch(Resources.month())
    val chosen by watch(Resources.month(month))
    val categories = data(Resources.categories).orEmpty()
    val captures = data(Resources.captures).orEmpty()
    val recent = data(Resources.transactions)
    val accounts = data(Resources.accounts)
    val shown = YearMonth.parse(month ?: current.data?.month ?: YearMonth.from(Days.today()).toString())
    val newest = current.data?.month?.let(YearMonth::parse)

    fun turn(by: Long) {
        month = shown.plusMonths(by).toString().takeIf { it != current.data?.month }
    }

    Column {
        RootHeader("Money")
        Scrolling(root = true) {
            item("month") {
                Row(Modifier.fillMaxWidth().padding(start = Gutter + 4.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words(Days.month(shown), Type.strong, Modifier.weight(1f))
                    IconAction(Icons.before, "Month before", { turn(-1) })
                    IconAction(Icons.chevron, "Month after", { turn(1) }, enabled = newest != null && shown < newest)
                }
            }
            loaded(chosen, 5) { data ->
                item("summary") { Summary(data, month == null) { navigator.open(Route.Budgets) } }
                if (captures.isNotEmpty() && month == null) item("captures") {
                    Panel(Modifier.padding(top = 10.dp), PaddingValues(0.dp)) {
                        Line("${captures.size} bank message${if (captures.size == 1) "" else "s"} to confirm", leading = { Badge(Icons.message, Tone.warn) }, trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }) { navigator.open(Route.Captures) }
                    }
                }
                if (month == null) item("places") { Places(accounts?.filter { it.archivedAt == null && it.currency == data.currency }?.sumOf { it.balanceMinor }?.takeIf { accounts.isNotEmpty() }, data.currency) }
                val spent = data.categories.filter { it.spentMinor > 0 || it.budgetMinor != null }.sortedByDescending(CategorySpend::spentMinor)
                if (spent.isNotEmpty()) {
                    item("categories") { Heading("Where it went", action = "Budgets") { navigator.open(Route.Budgets) } }
                    val top = spent.maxOf(CategorySpend::spentMinor).coerceAtLeast(1)
                    panelItems(spent, CategorySpend::category) { category ->
                        val known = categories.find { it.name == category.category }
                        val budget = category.budgetMinor?.plus(category.carriedMinor)
                        BudgetLine(
                            category.category.sentence(),
                            categoryIcon(known),
                            Tone.of(known?.colour),
                            Money.plain(category.spentMinor, data.currency),
                            budget?.let { if (it >= category.spentMinor) "${Money.short(it - category.spentMinor, data.currency)} left" else "${Money.short(category.spentMinor - it, data.currency)} over" },
                            if (budget != null) category.spentMinor.toFloat() / budget.coerceAtLeast(1) else category.spentMinor.toFloat() / top,
                            budget != null && category.spentMinor > budget,
                        ) { navigator.open(Route.Transactions("category=${Uri.encode(category.category)}&from=${data.from}&until=${data.until}", category.category.sentence())) }
                    }
                }
                if (month == null) recent(recent?.expenses.orEmpty(), categories, accounts.orEmpty().associate { it.id to it.name })
                else item("all") { Panel(Modifier.padding(top = 16.dp), PaddingValues(0.dp)) { Line("Every transaction in ${Days.month(shown)}", trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }) { navigator.open(Route.Transactions("from=${data.from}&until=${data.until}", Days.month(shown))) } } }
            }
        }
    }
}

private fun LazyListScope.recent(expenses: List<Expense>, categories: List<Category>, accounts: Map<String, String>) {
    item("recent") {
        val navigator = LocalNavigator.current
        Heading("Latest", action = "All") { navigator.open(Route.Transactions()) }
        if (expenses.isEmpty()) Empty(Icons.wallet, "No transactions yet", "Add one with the plus button, or let the app read bank messages.", action = "Set up bank messages") { navigator.open(Route.PhoneCapture) }
    }
    panelItems(expenses.take(8), Expense::id) { expense ->
        val navigator = LocalNavigator.current
        ExpenseRow(expense, categories.find { it.name == expense.category }, listOfNotNull(accounts[expense.accountId], Days.label(expense.spentOn)).joinToString(" · ")) { navigator.open(Route.Transaction(expense.id)) }
    }
}

@Composable
private fun Summary(month: SpendingMonth, current: Boolean, onBudget: () -> Unit) = Panel(onClick = onBudget) {
    val budget = month.budgetMinor?.plus(month.carriedMinor)
    val safe = month.safeDailyMinor.takeIf { current }
    Words(if (safe != null) "Safe to spend a day" else "Spent", Type.small)
    MoneyText(safe ?: month.spentMinor, month.currency, Type.display, Modifier.padding(top = 2.dp), color = if ((safe ?: 0) < 0) Tone.danger else Tone.ink)
    if (budget != null && budget > 0) {
        val spent = month.spentMinor.toFloat() / budget
        val projected = month.pace?.projectedMinor ?: 0
        Meter(spent, if (spent > 1f) Tone.danger else if (projected > budget) Tone.warn else Tone.live, Modifier.padding(top = 14.dp), 8.dp, month.passed().takeIf { current })
        Words(
            when {
                month.spentMinor > budget -> "${Money.rounded(month.spentMinor - budget, month.currency)} over the budget"
                current && projected > budget -> "At this pace you end ${Money.rounded(projected - budget, month.currency)} over"
                else -> "${Money.rounded(budget - month.spentMinor, month.currency)} left of ${Money.rounded(budget, month.currency)}"
            },
            Type.small,
            Modifier.padding(top = 8.dp),
        )
    }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Fact("Spent", month.spentMinor, month.currency)
        Fact("Received", month.receivedMinor, month.currency, Tone.live)
        if (month.committedMinor > 0) Fact("Still to pay", month.committedMinor, month.currency)
    }
    if (month.missing.isNotEmpty()) Words("No exchange rate for ${month.missing.joinToString()}, so those are left out.", Type.small, Modifier.padding(top = 12.dp), color = Tone.warn)
}

@Composable
fun Fact(label: String, minor: Long, currency: String, color: Color = Tone.ink) = Column {
    Words(label, Type.small)
    Words(Money.rounded(minor, currency).replace("$currency ", ""), Type.number.merge(Type.strong), Modifier.padding(top = 2.dp), color = color, lines = 1)
}

@Composable
private fun Places(balance: Long?, currency: String) = Column(Modifier.padding(horizontal = Gutter).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val navigator = LocalNavigator.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Place("Accounts", balance?.let { Money.short(it, currency) }, Icons.card, Modifier.weight(1f)) { navigator.open(Route.Accounts) }
        Place("Recurring", data(Resources.subscriptionSummary)?.home?.let { "${Money.short(it.monthlyMinor, it.currency)} a month" }, Icons.repeat, Modifier.weight(1f)) { navigator.open(Route.Recurring) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Place("Net worth", data(Resources.netWorth)?.let { Money.short(it.totalMinor, it.currency) }, Icons.chart, Modifier.weight(1f)) { navigator.open(Route.Wealth) }
        Place("Insights", "Six months", Icons.sparkle, Modifier.weight(1f)) { navigator.open(Route.Insights) }
    }
}

@Composable
private fun Place(label: String, value: String?, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.clip(Corner.card).background(Tone.surface).clickable(onClick = onClick).padding(14.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Glyph(icon, tint = Tone.muted, size = 20.dp)
    Column {
        Words(label, Type.strong, lines = 1)
        Words(value ?: "Open", Type.small, lines = 1)
    }
}

@Composable
fun BudgetLine(title: String, icon: ImageVector, color: Color, value: String, note: String?, progress: Float, over: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Badge(icon, color)
    Column(Modifier.weight(1f)) {
        Row {
            Words(title, Type.body, Modifier.weight(1f), lines = 1)
            Words(value, Type.number, lines = 1)
        }
        Meter(progress, if (over) Tone.danger else color, Modifier.padding(top = 8.dp), 4.dp)
        if (note != null) Words(note, Type.small, Modifier.padding(top = 6.dp), color = if (over) Tone.danger else Tone.muted)
    }
}
