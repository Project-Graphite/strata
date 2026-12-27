package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Store
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.given
import kotlinx.serialization.json.JsonObject

val owedKinds = setOf("credit_card", "loan", "bnpl")

val accountKinds = listOf(
    "bank_current" to "Bank account",
    "bank_savings" to "Savings account",
    "credit_card" to "Credit card",
    "prepaid" to "Prepaid card",
    "wallet" to "Wallet",
    "online" to "Online account",
    "bnpl" to "Buy now, pay later",
    "loan" to "Loan",
    "cash" to "Cash",
    "investment" to "Investment",
)

val assetKinds = listOf("gold" to "Gold or silver", "certificate" to "Certificate or deposit", "property" to "Property", "vehicle" to "Vehicle", "investment" to "Investment", "cash" to "Cash", "other" to "Other")

fun Actions.saveAccount(account: Account, existing: Boolean, setBalance: Boolean) = store.send(
    account.name,
    if (existing) "PATCH" else "POST",
    if (existing) "/accounts/${account.id}" else "/me/accounts",
    JsonObject(
        fields(
            "name" to account.name,
            "kind" to account.kind,
            "currency" to account.currency,
            "institution" to account.institution?.takeIf(String::isNotBlank),
            "colour" to account.colour,
            "cardDigits" to account.cardDigits,
            "senders" to account.senders,
            "creditLimitMinor" to account.creditLimitMinor,
            "dueDay" to account.dueDay,
        ) + given("balanceMinor" to account.balanceMinor.takeIf { setBalance && !existing }),
    ),
    localId = account.id.takeIf { !existing },
) { change(Resources.accounts) { list -> if (existing) list.map { if (it.id == account.id) account else it } else list + account } }

fun Actions.reconcile(account: Account, balanceMinor: Long) = store.send("The balance of ${account.name}", "POST", "/accounts/${account.id}/reconcile", fields("balanceMinor" to balanceMinor)) {
    change(Resources.accounts) { list -> list.map { if (it.id == account.id) it.copy(balanceMinor = balanceMinor) else it } }
}

fun Actions.archive(account: Account, archived: Boolean) = store.send(account.name, "PATCH", "/accounts/${account.id}", fields("archived" to archived)) {
    change(Resources.accounts) { list -> list.map { if (it.id == account.id) it.copy(archivedAt = if (archived) Days.now().toInstant().toString() else null) else it } }
}

fun Actions.deleteAccount(account: Account) = store.send("Deleting ${account.name}", "DELETE", "/accounts/${account.id}") { change(Resources.accounts) { list -> list.filter { it.id != account.id } } }

fun Actions.saveSubscription(subscription: Subscription, existing: Boolean) = store.send(
    subscription.name,
    if (existing) "PATCH" else "POST",
    if (existing) "/subscriptions/${subscription.id}" else "/me/subscriptions",
    fields(
        "name" to subscription.name,
        "amountMinor" to subscription.amountMinor,
        "currency" to subscription.currency,
        "repeatRule" to subscription.repeatRule,
        "startDate" to subscription.startDate,
        "category" to subscription.category,
        "reminderDays" to subscription.reminderDays,
        "trialEndsOn" to subscription.trialEndsOn,
    ),
    localId = subscription.id.takeIf { !existing },
) { if (existing) replace(subscription) else change(Resources.subscriptions) { it + subscription } }

fun Actions.cancel(subscription: Subscription, cancelled: Boolean) = store.send(subscription.name, "POST", "/subscriptions/${subscription.id}/${if (cancelled) "cancel" else "resume"}") {
    replace(subscription.copy(cancelledOn = if (cancelled) Days.today().toString() else null))
}

private fun Store.replace(subscription: Subscription) {
    change(Resources.subscriptions) { list -> list.map { if (it.id == subscription.id) subscription else it } }
    change(Resources.subscription(subscription.id)) { subscription }
}

fun Actions.delete(subscription: Subscription) = store.send("Deleting ${subscription.name}", "DELETE", "/subscriptions/${subscription.id}") { change(Resources.subscriptions) { list -> list.filter { it.id != subscription.id } } }

fun Actions.saveInstallment(plan: Installment, existing: Boolean) = store.send(
    plan.name,
    if (existing) "PATCH" else "POST",
    if (existing) "/installments/${plan.id}" else "/me/installments",
    fields("name" to plan.name, "currency" to plan.currency, "monthlyMinor" to plan.monthlyMinor, "count" to plan.count, "firstDueOn" to plan.firstDueOn, "accountId" to plan.accountId),
    localId = plan.id.takeIf { !existing },
) { change(Resources.installments) { list -> if (existing) list.map { if (it.id == plan.id) plan else it } else list + plan } }

fun Actions.pay(plan: Installment) = store.send("The payment for ${plan.name}", "POST", "/installments/${plan.id}/paid") {
    change(Resources.installments) { list ->
        list.map { if (it.id == plan.id) it.copy(paidCount = it.paidCount + 1, remainingMinor = (it.remainingMinor - it.monthlyMinor).coerceAtLeast(0), nextDueOn = if (it.paidCount + 1 >= it.count) null else it.nextDueOn?.let { due -> Days.day(due).plusMonths(1).toString() }, status = if (it.paidCount + 1 >= it.count) "done" else "due") else it }
    }
}

fun Actions.delete(plan: Installment) = store.send("Deleting ${plan.name}", "DELETE", "/installments/${plan.id}") { change(Resources.installments) { list -> list.filter { it.id != plan.id } } }

fun Actions.saveAsset(asset: Asset, existing: Boolean) = store.send(
    asset.name,
    if (existing) "PATCH" else "POST",
    if (existing) "/assets/${asset.id}" else "/me/assets",
    fields("name" to asset.name, "kind" to asset.kind, "currency" to asset.currency, "valueMinor" to asset.valueMinor, "ratePercent" to asset.ratePercent, "maturesOn" to asset.maturesOn),
    localId = asset.id.takeIf { !existing },
) { change(Resources.netWorth) { worth -> worth.copy(assets = if (existing) worth.assets.map { if (it.id == asset.id) asset else it } else worth.assets + asset) } }

fun Actions.delete(asset: Asset) = store.send("Deleting ${asset.name}", "DELETE", "/assets/${asset.id}") { change(Resources.netWorth) { worth -> worth.copy(assets = worth.assets.filter { it.id != asset.id }) } }

fun Actions.saveSavings(goal: SavingsGoal, existing: Boolean) = store.send(
    goal.name,
    if (existing) "PATCH" else "POST",
    if (existing) "/savings-goals/${goal.id}" else "/me/savings-goals",
    fields("name" to goal.name, "currency" to goal.currency, "targetMinor" to goal.targetMinor, "dueOn" to goal.dueOn, "accountId" to goal.accountId),
    localId = goal.id.takeIf { !existing },
) { change(Resources.savings) { list -> if (existing) list.map { if (it.id == goal.id) goal else it } else list + goal } }

fun Actions.addTo(goal: SavingsGoal, amountMinor: Long) = store.send("The saving for ${goal.name}", "POST", "/savings-goals/${goal.id}/add", fields("amountMinor" to amountMinor)) {
    change(Resources.savings) { list -> list.map { if (it.id == goal.id) it.copy(savedMinor = (it.savedMinor ?: 0) + amountMinor) else it } }
}

fun Actions.delete(goal: SavingsGoal) = store.send("Deleting ${goal.name}", "DELETE", "/savings-goals/${goal.id}") { change(Resources.savings) { list -> list.filter { it.id != goal.id } } }

fun Actions.savePlan(plan: SpendingPlan) = store.send("Your budget", "PUT", "/me/spending-plan", fields("budgetMinor" to plan.budgetMinor, "currency" to plan.currency, "startDay" to plan.startDay, "rollover" to plan.rollover)) {
    change(Resources.month()) { it.copy(plan = plan, budgetMinor = plan.budgetMinor) }
}

fun Actions.saveBudget(category: String, amountMinor: Long?, currency: String) = store.send("The budget for $category", if (amountMinor == null) "DELETE" else "PUT", "/me/budgets/${android.net.Uri.encode(category)}", amountMinor?.let { fields("amountMinor" to it, "currency" to currency) }) {
    change(Resources.month()) { month ->
        val budgets = month.budgets.filter { it.category != category } + listOfNotNull(amountMinor?.let { Budget(category, it, currency) })
        if (currency != month.currency) return@change month.copy(budgets = budgets)
        month.copy(budgets = budgets, categories = if (month.categories.any { it.category == category }) month.categories.map { if (it.category == category) it.copy(budgetMinor = amountMinor?.plus(it.carriedMinor)) else it } else month.categories + CategorySpend(category, budgetMinor = amountMinor))
    }
}

fun Actions.saveCategories(categories: List<Category>, renamed: Map<String, String> = emptyMap()) = store.send(
    "Your categories",
    "PUT",
    "/me/spending-categories",
    fields("categories" to categories.map { given("name" to it.name, "colour" to it.colour, "icon" to it.icon, "kind" to it.kind, "previous" to renamed[it.name]) }),
) { change(Resources.categories) { categories } }

fun Actions.fileMerchant(merchant: String, category: String) = store.send("The rule for $merchant", "POST", "/me/merchant-rules", fields("match" to merchant, "category" to category))
