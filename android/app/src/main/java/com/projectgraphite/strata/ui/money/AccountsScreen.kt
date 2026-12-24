package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Account
import com.projectgraphite.strata.model.BalancePoint
import com.projectgraphite.strata.model.Capture
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.accountKinds
import com.projectgraphite.strata.model.archive
import com.projectgraphite.strata.model.deleteAccount
import com.projectgraphite.strata.model.owedKinds
import com.projectgraphite.strata.model.reconcile
import com.projectgraphite.strata.model.saveAccount
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.ExpenseRow
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.MoneyText
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ConfirmSheet
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.homeCurrency
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch

@Composable
fun AccountsScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.accounts)
    val worth = data(Resources.netWorth)
    val goals = data(Resources.savings).orEmpty()
    val forms = remember { WealthForms() }
    Detail("Accounts", actions = { IconAction(Icons.plus, "Add", { forms.open("add") }) }) {
        loaded(view) { accounts ->
            val open = accounts.filter { it.archivedAt == null }
            if (worth != null && (accounts.isNotEmpty() || worth.assets.isNotEmpty())) item("total") { NetWorthPanel(worth) }
            if (open.isEmpty()) item { Empty(Icons.card, "No accounts yet", "Add your bank accounts, cards and cash to see balances and match bank messages.", action = "Add an account") { forms.open("account") } }
            open.groupBy { it.kind in owedKinds }.toSortedMap().forEach { (owed, group) ->
                item("group:$owed") { if (owed) Heading("What you owe") else Gap(10.dp) }
                panelItems(group, Account::id) { account -> AccountRow(account) { navigator.open(Route.Account(account.id)) } }
            }
            wealth(forms, goals, worth?.assets.orEmpty())
            val archived = accounts.filter { it.archivedAt != null }
            if (archived.isNotEmpty()) {
                item("archived") { Heading("Archived") }
                panelItems(archived, Account::id) { account -> AccountRow(account) { navigator.open(Route.Account(account.id)) } }
            }
        }
    }
    when (forms.form) {
        "add" -> MenuSheet(
            listOf(
                MenuItem("Account", Icons.card) { forms.open("account") },
                MenuItem("Savings goal", Icons.target) { forms.open("goal") },
                MenuItem("Something you own", Icons.sparkle) { forms.open("asset") },
            ),
            { if (forms.form == "add") forms.form = "" },
            "Add",
        )
        "account" -> AccountForm(null) { forms.form = "" }
    }
    WealthSheets(forms)
}

@Composable
private fun AccountRow(account: Account, onClick: () -> Unit) = Line(
    account.name,
    subtitle = listOfNotNull(accountKinds.find { it.first == account.kind }?.second, account.institution, account.cardDigits.takeIf { it.isNotEmpty() }?.joinToString { "•$it" }).joinToString(" · "),
    leading = { Badge(Icons.card, Tone.of(account.colour)) },
    trailing = { Words(Money.format(account.balanceMinor, account.currency), Type.number, lines = 1) },
    onClick = onClick,
)

@Composable
fun AccountScreen(id: String) {
    val navigator = LocalNavigator.current
    val view by watch(Resources.accounts)
    val account = view.data?.find { it.id == id }
    val categories = data(Resources.categories).orEmpty()
    val transactions = data(Resources.transactions("account=$id"))
    var showing by remember { mutableStateOf("") }
    Detail(account?.name ?: "Account", actions = { if (account != null) IconAction(Icons.more, "More", { showing = "menu" }) }) {
        loaded(view) { accounts ->
            @Suppress("NAME_SHADOWING") val account = accounts.find { it.id == id }
            if (account == null) {
                item { Empty(Icons.card, "Account not found", "It may have been deleted.") }
                return@loaded
            }
            item("balance") {
                Panel {
                    Words(if (account.kind in owedKinds) "Balance, minus means you owe it" else "Balance", Type.small)
                    MoneyText(account.balanceMinor, account.currency, Type.display, Modifier.padding(top = 2.dp))
                    account.creditLimitMinor?.takeIf { it > 0 }?.let { limit ->
                        val used = (-account.balanceMinor).coerceAtLeast(0)
                        Meter(used.toFloat() / limit, if (used > limit * .8) Tone.warn else Tone.live, Modifier.padding(top = 12.dp))
                        Words("${Money.rounded(limit - used, account.currency)} of ${Money.rounded(limit, account.currency)} available${account.dueDay?.let { ", due on day $it" }.orEmpty()}", Type.small, Modifier.padding(top = 8.dp))
                    }
                    if (account.history.size > 1) Trend(account.history, Tone.of(account.colour ?: "blue"))
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuietButton("Set balance", { showing = "balance" }, Modifier.weight(1f))
                        QuietButton("Edit", { showing = "edit" }, Modifier.weight(1f))
                    }
                }
            }
            if (!transactions?.expenses.isNullOrEmpty()) {
                item("recent") { Heading("Transactions", action = "All") { navigator.open(Route.Transactions("account=$id", account.name)) } }
                panelItems(transactions.expenses.take(20), Expense::id) { expense -> ExpenseRow(expense, categories.find { it.name == expense.category }, Days.label(expense.spentOn)) { navigator.open(Route.Transaction(expense.id)) } }
            }
        }
    }
    if (account == null) return
    when (showing) {
        "menu" -> MenuSheet(
            listOf(
                MenuItem(if (account.archivedAt == null) "Archive" else "Bring back", Icons.folder) { core.act.archive(account, account.archivedAt == null) },
                MenuItem("Delete", Icons.trash, danger = true) { showing = "delete" },
            ),
            { showing = "" },
        )
        "delete" -> ConfirmSheet("Delete ${account.name}?", "Its transactions stay, without an account. This cannot be undone.", "Delete", { showing = "" }) {
            core.act.deleteAccount(account)
            navigator.back()
        }
        "balance" -> BalanceSheet(account) { showing = "" }
        "edit" -> AccountForm(account) { showing = "" }
    }
}

@Composable
private fun Trend(points: List<BalancePoint>, color: Color) = Canvas(Modifier.fillMaxWidth().padding(top = 18.dp).height(56.dp)) {
    val ordered = points.sortedBy(BalancePoint::at)
    val low = ordered.minOf(BalancePoint::balanceMinor)
    val spread = (ordered.maxOf(BalancePoint::balanceMinor) - low).coerceAtLeast(1)
    val path = Path()
    ordered.forEachIndexed { index, point ->
        val at = Offset(size.width * index / (ordered.size - 1), size.height * (1f - (point.balanceMinor - low).toFloat() / spread))
        if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun BalanceSheet(account: Account, onClose: () -> Unit) {
    var balance by remember { mutableStateOf<Long?>(account.balanceMinor) }
    FormSheet("Set the balance", "Save", onClose, enabled = balance != null, onSubmit = {
        core.act.reconcile(account, balance!!)
        onClose()
    }) {
        Words("Enter what the bank shows now. Use a minus for money you owe.", Type.small)
        SignedAmountField(account, account.balanceMinor) { balance = it }
    }
}

@Composable
private fun SignedAmountField(account: Account, initial: Long, onChange: (Long?) -> Unit) {
    var text by remember(account.currency) { mutableStateOf(Money.editable(initial, account.currency)) }
    Field(text, {
        text = it
        onChange(Money.typed(it.replace('−', '-'), account.currency))
    }, "Balance in ${account.currency}", keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
}

@Composable
fun AccountForm(existing: Account?, seen: Capture? = null, onSaved: (Account) -> Unit = {}, onClose: () -> Unit) {
    val currency = seen?.suggestion?.currency ?: homeCurrency()
    var account by remember { mutableStateOf(existing ?: Account(localId(), seen?.sender.orEmpty(), currency = currency, colour = "blue")) }
    var digits by remember { mutableStateOf((existing?.cardDigits ?: listOfNotNull(seen?.suggestion?.cardDigits)).joinToString(", ")) }
    var senders by remember { mutableStateOf((existing?.senders ?: listOfNotNull(seen?.sender)).joinToString(", ")) }
    val cards = digits.split(',', ' ').filter(String::isNotBlank)
    FormSheet(if (existing == null) "New account" else "Edit account", "Save", onClose, enabled = account.name.isNotBlank() && cards.all { card -> card.length == 4 && card.all(Char::isDigit) }, onSubmit = {
        core.act.saveAccount(account.copy(name = account.name.trim(), cardDigits = cards, senders = senders.split(',').map(String::trim).filter(String::isNotEmpty)), existing != null, setBalance = true)
        onSaved(account)
        onClose()
    }) {
        Field(account.name, { account = account.copy(name = it) }, "Name")
        ChoiceField("Kind", accountKinds.map { (value, label) -> Choice(value, label) }, account.kind) { account = account.copy(kind = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            CurrencyField(account.currency, Modifier.weight(1f)) { account = account.copy(currency = it) }
            Field(account.institution.orEmpty(), { account = account.copy(institution = it) }, "Bank", Modifier.weight(1f))
        }
        if (existing == null) SignedAmountField(account, 0) { account = account.copy(balanceMinor = it ?: 0) }
        if (account.kind == "credit_card") AmountField("Credit limit", account.creditLimitMinor, account.currency) { account = account.copy(creditLimitMinor = it) }
        Field(digits, { digits = it }, "Last four digits of its cards", placeholder = "1234, 5678", keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
        Field(senders, { senders = it }, "Names its messages come from", placeholder = "CIB, InstaPay")
        ColourField(account.colour) { account = account.copy(colour = it) }
    }
}
