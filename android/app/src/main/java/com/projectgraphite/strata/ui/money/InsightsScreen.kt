package com.projectgraphite.strata.ui.money

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.CategorySpend
import com.projectgraphite.strata.model.MerchantTotal
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.categoryIcon
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Bars
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InsightsScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.insights)
    val categories = data(Resources.categories).orEmpty()
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    Detail("Insights") {
        loaded(view) { insights ->
            val periods = insights.periods.sortedBy { it.month }
            if (periods.none { it.spentMinor > 0 }) {
                item { Empty(Icons.chart, "Not enough to compare yet", "Six months of spending show up here as you record them.") }
                return@loaded
            }
            val index = chosen?.takeIf { it in periods.indices } ?: periods.lastIndex
            val period = periods[index]
            val before = periods.getOrNull(index - 1)
            item("months") {
                Panel {
                    Words("Spent in ${Days.month(YearMonth.parse(period.month))}", Type.small)
                    MoneyText(period.spentMinor, insights.currency, Type.title, Modifier.padding(top = 2.dp))
                    if (before != null && before.spentMinor > 0) ((period.spentMinor - before.spentMinor) * 100.0 / before.spentMinor).roundToInt().let { change ->
                        Words(if (change == 0) "The same as the month before" else "${abs(change)}% ${if (change > 0) "more" else "less"} than the month before", Type.small, Modifier.padding(top = 4.dp), color = if (change > 0) Tone.warn else Tone.live)
                    }
                    Bars(periods.map { YearMonth.parse(it.month).month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) to it.spentMinor.toFloat() }, Tone.of("blue"), Modifier.padding(top = 18.dp), index) { chosen = it }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Fact("Received", period.receivedMinor, insights.currency, Tone.live)
                        Fact(if (period.receivedMinor >= period.spentMinor) "Kept" else "Short by", abs(period.receivedMinor - period.spentMinor), insights.currency)
                        Fact("Average month", periods.map { it.spentMinor }.filter { it > 0 }.average().toLong(), insights.currency)
                    }
                    MissingRates(insights.missing)
                }
            }
            val spent = period.categories.filter { it.spentMinor > 0 }.sortedByDescending(CategorySpend::spentMinor)
            if (spent.isNotEmpty()) {
                item("categories") { Heading("By category") }
                panelItems(spent, CategorySpend::category) { category ->
                    val known = categories.find { it.name == category.category }
                    val usual = before?.categories?.find { it.category == category.category }?.spentMinor ?: 0
                    BudgetLine(category.category.sentence(), categoryIcon(known), Tone.of(known?.colour), Money.plain(category.spentMinor, insights.currency), if (before == null) null else if (usual == 0L) "New this month" else "${Money.short(usual, insights.currency)} the month before", category.spentMinor.toFloat() / spent.first().spentMinor, false) {
                        navigator.open(Route.Transactions("category=${Uri.encode(category.category)}", category.category.sentence()))
                    }
                }
            }
            if (insights.merchants.isNotEmpty()) {
                item("merchants") { Heading("Where you go most") }
                panelItems(insights.merchants.take(10), MerchantTotal::merchant) { merchant ->
                    Line(merchant.merchant, subtitle = "${merchant.count} times · ${Money.plain(merchant.averageMinor, insights.currency)} each", trailing = { Words(Money.plain(merchant.totalMinor, insights.currency), Type.number, lines = 1) }) { navigator.open(Route.Transactions("q=${Uri.encode(merchant.merchant)}", merchant.merchant)) }
                }
            }
        }
    }
}
