package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.FakeServer
import com.projectgraphite.strata.core.FakeStorage
import com.projectgraphite.strata.core.Store
import com.projectgraphite.strata.core.json
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MoneyActionsTest {
    private val server = FakeServer()
    private val month = SpendingMonth("2026-12", "2026-12-01", "2026-12-31", "EGP", spentMinor = 50_000, budgetMinor = 120_000, carriedMinor = 20_000, categories = listOf(CategorySpend("shopping", 50_000, budgetMinor = 120_000, carriedMinor = 20_000)), budgets = listOf(Budget("shopping", 100_000, "EGP")))
    private val purchase = Suggestion("spent", 9_500, "EGP", accountId = "cib")

    private suspend fun TestScope.actions(): Actions {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = Store(FakeStorage(), server, this, dispatcher, work = dispatcher)
        store.open(listOf(Resources.month(), Resources.captures, Resources.home, Resources.accounts, Resources.transactions))
        store.put(Resources.month(), month)
        return Actions(store)
    }

    @Test
    fun `a refund takes money off what was spent`() = runTest {
        val act = actions()
        act.createExpense("Shoes back", 15_000, "EGP", LocalDate.parse("2026-12-10"), "refund", "shopping")
        val changed = act.store.peek(Resources.month())!!
        assertEquals(35_000, changed.spentMinor)
        assertEquals(35_000, changed.categories.single().spentMinor)
    }

    @Test
    fun `a new budget keeps what was carried over, and shows only while budgets are on`() = runTest {
        val act = actions()
        act.saveBudget("shopping", 200_000, "EGP")
        val changed = act.store.peek(Resources.month())!!
        assertEquals(Budget("shopping", 200_000, "EGP"), changed.budgets.single())
        assertEquals(220_000L, changed.categories.single().budgetMinor)
        assertEquals(120_000L, month.limit())
        assertNull(month.copy(budgetsEnabled = false).limit())
    }

    @Test
    fun `saving every message sends one request and clears the ones that were complete`() = runTest {
        val act = actions()
        val ready = List(3) { Capture("c$it", "CIB", "", "2026-12-10T10:00:00Z", purchase) }
        val unclear = Capture("c9", "Unknown", "", "2026-12-10T10:00:00Z", purchase.copy(accountId = null))
        act.store.put(Resources.captures, ready + unclear)
        act.store.put(Resources.home, HomeSummary(toReview = 4))
        assertFalse(unclear.suggestion.complete())
        assertTrue(unclear.suggestion.complete(anyAccounts = false))
        act.recordAll(ready)
        assertEquals(listOf(unclear), act.store.peek(Resources.captures))
        assertEquals(1, act.store.peek(Resources.home)!!.toReview)
        advanceUntilIdle()
        assertEquals(listOf("/me/captures/record"), server.sent.filter { it.method == "POST" }.map { it.path })
    }

    @Test
    fun `a move between accounts is sent as a transfer and not counted as spending`() = runTest {
        val act = actions()
        act.record(Capture("c1", "NBE", "", "2026-12-10T10:00:00Z", purchase), "Transfer", 9_500, "EGP", "transfer", null, "nbe", "2026-12-10", "wallet")
        assertEquals(50_000, act.store.peek(Resources.month())!!.spentMinor)
        advanceUntilIdle()
        val body = json.parseToJsonElement(server.sent.single { it.path == "/captures/c1/record" }.body!!).jsonObject
        assertEquals(listOf("transfer", "nbe", "wallet"), listOf("direction", "accountId", "toAccountId").map { body.getValue(it).jsonPrimitive.content })
    }

    @Test
    fun `cancelling a subscription shows in its details and in the list`() = runTest {
        val act = actions()
        val netflix = Subscription("s1", "Netflix", 24_000, "EGP", startDate = "2026-01-05")
        act.store.put(Resources.subscriptions, listOf(netflix))
        act.store.put(Resources.subscription("s1"), netflix)
        act.cancel(netflix, true)
        val shown = act.store.peek(Resources.subscription("s1"))!!
        assertEquals(Days.today().toString(), shown.cancelledOn)
        assertEquals(listOf(shown), act.store.peek(Resources.subscriptions))
        advanceUntilIdle()
        assertEquals("/subscriptions/s1/cancel", server.sent.single { it.method == "POST" }.path)
    }
}
