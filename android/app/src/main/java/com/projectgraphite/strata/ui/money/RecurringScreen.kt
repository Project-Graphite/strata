package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Installment
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Subscription
import com.projectgraphite.strata.model.cancel
import com.projectgraphite.strata.model.delete
import com.projectgraphite.strata.model.pay
import com.projectgraphite.strata.model.saveInstallment
import com.projectgraphite.strata.model.saveSubscription
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ConfirmSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Ring
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.homeCurrency
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch

private val periods = listOf("FREQ=WEEKLY" to "Every week", "FREQ=MONTHLY" to "Every month", "FREQ=MONTHLY;INTERVAL=3" to "Every three months", "FREQ=MONTHLY;INTERVAL=6" to "Every six months", "FREQ=YEARLY" to "Every year")
private val subscriptionCategories = listOf("streaming", "music", "software", "cloud", "news", "fitness", "utilities", "phone and internet", "insurance", "housing", "transport", "education", "other")
private val reminders = listOf(null to "Never", 0 to "On the day", 1 to "The day before", 3 to "Three days before", 7 to "A week before")

@Composable
fun RecurringScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.subscriptions)
    val plans = data(Resources.installments).orEmpty()
    val total = data(Resources.subscriptionSummary)?.home
    var plan by remember { mutableStateOf<Installment?>(null) }
    var form by remember { mutableStateOf("") }
    fun show(kind: String, chosen: Installment? = null) {
        plan = chosen
        form = kind
    }
    Detail("Recurring", actions = { IconAction(Icons.plus, "Add", { form = "add" }) }) {
        loaded(view) { subscriptions ->
            val active = subscriptions.filter { it.cancelledOn == null }.sortedBy { it.nextRenewal ?: "9999" }
            if (total != null && active.isNotEmpty()) item("total") {
                Panel {
                    Words("Subscriptions a month", Type.small)
                    MoneyText(total.monthlyMinor, total.currency, Type.title, Modifier.padding(top = 2.dp))
                    Words("${Money.rounded(total.yearlyMinor, total.currency)} a year", Type.small, Modifier.padding(top = 4.dp))
                }
            }
            if (active.isEmpty() && plans.isEmpty()) item { Empty(Icons.repeat, "Nothing recurring yet", "Add subscriptions and instalments to be reminded before they are due.", action = "Add a subscription") { show("subscription") } }
            if (plans.any { it.status != "done" }) {
                item("plans") { Heading("Instalments") }
                panelItems(plans.filter { it.status != "done" }, Installment::id) { entry ->
                    Line(
                        entry.name,
                        subtitle = "${entry.paidCount} of ${entry.count} paid · ${entry.nextDueOn?.let { if (entry.status == "missed") "missed ${Days.label(it)}" else "due ${Days.label(it)}" }.orEmpty()}",
                        subtitleColor = if (entry.status == "missed") Tone.danger else Tone.muted,
                        leading = { Ring(entry.paidCount.toFloat() / entry.count, Tone.live, 36.dp) },
                        trailing = { Words(Money.plain(entry.monthlyMinor, entry.currency), Type.number, lines = 1) },
                    ) { show("plan-menu", entry) }
                }
            }
            if (active.isNotEmpty()) {
                item("subscriptions") { Heading("Subscriptions") }
                panelItems(active, Subscription::id) { entry ->
                    Line(
                        entry.name,
                        subtitle = listOfNotNull(entry.trialEndsOn?.takeIf { it >= Days.today().toString() }?.let { "Trial ends ${Days.label(it)}" } ?: entry.nextRenewal?.let { "Renews ${Days.label(it)}" }, periods.find { it.first == entry.repeatRule }?.second?.lowercase()).joinToString(" · "),
                        leading = { Avatar(entry.name, 36.dp) },
                        trailing = { Words("${Money.plain(entry.amountMinor, entry.currency)} ${entry.currency}", Type.number, lines = 1) },
                    ) { navigator.open(Route.Subscription(entry.id)) }
                }
            }
            val cancelled = subscriptions.filter { it.cancelledOn != null }
            if (cancelled.isNotEmpty()) {
                item("cancelled") { Heading("Cancelled") }
                panelItems(cancelled, Subscription::id) { entry -> Line(entry.name, subtitle = "Cancelled ${Days.label(entry.cancelledOn!!)}", titleColor = Tone.muted, leading = { Avatar(entry.name, 36.dp) }) { navigator.open(Route.Subscription(entry.id)) } }
            }
        }
    }
    when (form) {
        "add" -> MenuSheet(listOf(MenuItem("Subscription", Icons.repeat) { show("subscription") }, MenuItem("Instalment plan", Icons.card) { show("plan") }), { if (form == "add") form = "" }, "Add")
        "plan-menu" -> plan?.let { entry ->
            MenuSheet(
                listOf(
                    MenuItem("Mark the next payment as paid", Icons.check) { core.act.pay(entry) },
                    MenuItem("Edit", Icons.journal) { show("plan", entry) },
                    MenuItem("Delete", Icons.trash, danger = true) { core.act.delete(entry) },
                ),
                { if (form == "plan-menu") form = "" },
                entry.name,
            )
        }
        "subscription" -> SubscriptionForm(null) { form = "" }
        "plan" -> InstallmentForm(plan) { form = "" }
    }
}

@Composable
fun SubscriptionScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val listed = data(Resources.subscriptions)?.find { it.id == id }
    val view by watch(Resources.subscription(id))
    val prices = data(Resources.subscriptionPrices(id)).orEmpty()
    val subscription = view.data ?: listed
    var showing by remember { mutableStateOf("") }
    Detail("Subscription", actions = { if (subscription != null) IconAction(Icons.more, "More", { showing = "menu" }) }) {
        loaded(view.copy(data = subscription)) { shown ->
            item("price") {
                Panel {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(shown.name, 36.dp)
                        Words(shown.name, Type.heading)
                    }
                    MoneyText(shown.amountMinor, shown.currency, Type.display, Modifier.padding(top = 14.dp))
                    Words(periods.find { it.first == shown.repeatRule }?.second ?: "Custom", Type.small, Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        shown.cancelUrl?.let { url -> QuietButton("Cancel link", { context.browse(url) }, Modifier.weight(1f)) }
                        QuietButton("Edit", { showing = "edit" }, Modifier.weight(1f))
                    }
                }
            }
            item("facts") {
                Panel(Modifier.padding(top = 10.dp), PaddingValues(0.dp)) {
                    Divided(
                        listOfNotNull(
                            shown.cancelledOn?.let { { Setting("Cancelled", Days.label(it), Icons.close) } } ?: shown.nextRenewal?.let { { Setting("Renews", Days.label(it), Icons.repeat) } },
                            shown.trialEndsOn?.let { { Setting("Free trial ends", Days.label(it), Icons.flag) } },
                            { Setting("First payment", Days.label(shown.startDate), Icons.calendar) },
                            { Setting("Category", shown.category.sentence(), Icons.list) },
                            { Setting("Reminder", reminders.find { it.first == shown.reminderDays }?.second ?: "${shown.reminderDays} days before", Icons.bell) },
                            shown.paymentLabel?.let { { Setting("Paid with", it, Icons.card) } },
                            shown.usedBy?.let { { Setting("Who uses it", it, Icons.people) } },
                            shown.lastUsedOn?.let { { Setting("Last used", Days.label(it), Icons.clock) } },
                        ),
                    )
                }
            }
            if (prices.size > 1) {
                item("prices") { Heading("Price history") }
                panelItems(prices.withIndex().toList(), { it.index }) { (_, price) -> Line("From ${Days.label(price.effectiveFrom)}", trailing = { Words("${Money.plain(price.amountMinor, price.currency)} ${price.currency}", Type.number, lines = 1) }) }
            }
        }
    }
    if (subscription == null) return
    when (showing) {
        "menu" -> MenuSheet(
            listOf(
                if (subscription.cancelledOn == null) MenuItem("Mark as cancelled", Icons.close) { core.act.cancel(subscription, true) } else MenuItem("Start again", Icons.undo) { core.act.cancel(subscription, false) },
                MenuItem("Delete", Icons.trash, danger = true) { showing = "delete" },
            ),
            { showing = "" },
        )
        "delete" -> ConfirmSheet("Delete ${subscription.name}?", "Its price history and reminders go with it. This cannot be undone.", "Delete", { showing = "" }) {
            core.act.delete(subscription)
            navigator.back()
        }
        "edit" -> SubscriptionForm(subscription) { showing = "" }
    }
}

@Composable
private fun SubscriptionForm(existing: Subscription?, onClose: () -> Unit) {
    val currency = homeCurrency()
    var entry by remember { mutableStateOf(existing ?: Subscription(localId(), "", 0, currency, startDate = Days.today().toString(), reminderDays = 3)) }
    FormSheet(if (existing == null) "New subscription" else "Edit subscription", "Save", onClose, enabled = entry.name.isNotBlank() && entry.amountMinor > 0, onSubmit = {
        core.act.saveSubscription(entry.copy(name = entry.name.trim(), nextRenewal = entry.nextRenewal ?: entry.startDate), existing != null)
        onClose()
    }) {
        Field(entry.name, { entry = entry.copy(name = it) }, "Name")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            AmountField("Price", entry.amountMinor.takeIf { it > 0 }, entry.currency, Modifier.weight(1f)) { entry = entry.copy(amountMinor = it ?: 0) }
            CurrencyField(entry.currency, Modifier.weight(1f)) { entry = entry.copy(currency = it) }
        }
        ChoiceField("How often", periods.map { (rule, label) -> Choice(rule, label) }.let { if (periods.any { period -> period.first == entry.repeatRule }) it else it + Choice(entry.repeatRule, "Custom") }, entry.repeatRule) { entry = entry.copy(repeatRule = it) }
        DateField("First payment", Days.day(entry.startDate)) { entry = entry.copy(startDate = it.toString()) }
        ChoiceField("Category", subscriptionCategories.map { Choice(it, it.sentence()) }, entry.category) { entry = entry.copy(category = it) }
        ChoiceField("Remind me", reminders.map { (days, label) -> Choice(days, label) }, entry.reminderDays) { entry = entry.copy(reminderDays = it) }
        DateField("Trial ends", entry.trialEndsOn?.let(Days::day)) { entry = entry.copy(trialEndsOn = it.toString()) }
        if (entry.trialEndsOn != null) TextAction("No trial", { entry = entry.copy(trialEndsOn = null) }, color = Tone.muted)
    }
}

@Composable
private fun InstallmentForm(existing: Installment?, onClose: () -> Unit) {
    val currency = homeCurrency()
    var plan by remember { mutableStateOf(existing ?: Installment(localId(), null, "", currency, 0, 12, Days.today().toString(), nextDueOn = Days.today().toString())) }
    var count by remember { mutableStateOf(plan.count.toString()) }
    FormSheet(if (existing == null) "New instalment plan" else "Edit instalment plan", "Save", onClose, enabled = plan.name.isNotBlank() && plan.monthlyMinor > 0 && plan.count in 1..120, onSubmit = {
        core.act.saveInstallment(plan.copy(name = plan.name.trim(), totalMinor = plan.monthlyMinor * plan.count, remainingMinor = plan.monthlyMinor * (plan.count - plan.paidCount)), existing != null)
        onClose()
    }) {
        Field(plan.name, { plan = plan.copy(name = it) }, "Name", placeholder = "Phone")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            AmountField("Each month", plan.monthlyMinor.takeIf { it > 0 }, plan.currency, Modifier.weight(1f)) { plan = plan.copy(monthlyMinor = it ?: 0) }
            Field(count, {
                count = it.filter(Char::isDigit).take(3)
                plan = plan.copy(count = count.toIntOrNull() ?: 0)
            }, "Months", Modifier.weight(.6f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        CurrencyField(plan.currency) { plan = plan.copy(currency = it) }
        DateField("First payment", Days.day(plan.firstDueOn)) { plan = plan.copy(firstDueOn = it.toString(), nextDueOn = if (plan.paidCount == 0) it.toString() else plan.nextDueOn) }
        AccountField("Paid from", plan.accountId) { plan = plan.copy(accountId = it) }
    }
}
