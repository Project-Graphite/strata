package com.projectgraphite.strata.model

import android.net.Uri
import com.projectgraphite.strata.core.HALF_DAY
import com.projectgraphite.strata.core.Resource
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

object Resources {
    val me = Resource("/me", Me.serializer(), setOf("spending"), maxAgeMillis = 10 * 60_000)
    val home = Resource("/me/home", HomeSummary.serializer(), setOf("items", "tasks", "subscriptions", "spending", "inbox", "spaces"), daily = true, maxAgeMillis = 30 * 60_000)
    val today = list("/tasks/today", Task.serializer(), "tasks", "items", daily = true)
    val lists = list("/me/lists", TaskList.serializer(), "tasks")
    val spaces = list("/spaces", Space.serializer(), "spaces")
    val habits = list("/me/habits", Habit.serializer(), "habits", daily = true)
    val captures = list("/me/captures", Capture.serializer(), "spending", "items")
    val accounts = list("/me/accounts", Account.serializer(), "spending", "items")
    val categories = list("/me/spending-categories", Category.serializer(), "spending", "items")
    val subscriptions = list("/me/subscriptions", Subscription.serializer(), "subscriptions", "items", daily = true)
    val subscriptionSummary = Resource("/subscriptions/summary", SubscriptionSummary.serializer(), setOf("subscriptions", "spending"), daily = true)
    val installments = list("/me/installments", Installment.serializer(), "spending", daily = true)
    val savings = list("/me/savings-goals", SavingsGoal.serializer(), "spending", "items")
    val netWorth = Resource("/me/net-worth", NetWorth.serializer(), setOf("spending", "items"))
    val insights = Resource("/me/spending/insights?months=6", Insights.serializer(), setOf("spending", "items"), daily = true)
    val transactions = Resource("/me/expenses?limit=60", Transactions.serializer(), setOf("spending", "items"))
    val journal = Resource("/me/journal", JournalYear.serializer(), setOf("journal"), daily = true)
    val pages = list("/me/notes?kind=note", Note.serializer(), "pages", "page-details", "items", "spaces")
    val quickNotes = list("/me/notes?kind=quick", Note.serializer(), "pages", "page-details", "items", "spaces")
    val boards = list("/me/notes?kind=board", Note.serializer(), "pages", "page-details", "items", "spaces")
    val bookmarks = list("/me/bookmarks", Bookmark.serializer(), "items")
    val goals = list("/me/goals", Goal.serializer(), "items", "tasks", "habits")
    val people = list("/me/people", Contact.serializer(), "items", daily = true)
    val recipes = list("/me/recipes", Recipe.serializer(), "items")
    val inbox = Resource("/me/inbox?page=1", Page.serializer(InboxItem.serializer()), setOf("inbox"))
    val unread = Resource("/me/inbox/summary", InboxSummary.serializer(), setOf("inbox"))
    val invitations = list("/me/invitations", Invitation.serializer(), "spaces", "inbox")
    val storage = Resource("/me/storage", StorageUse.serializer(), setOf("items"))
    val devices = list("/me/sessions", Device.serializer(), maxAge = 0)
    val twoStep = Resource("/me/two-step", TwoStep.serializer(), emptySet(), maxAgeMillis = 0)
    val calendars = list("/me/calendars", SubscribedCalendar.serializer(), "items")
    val tags = list("/me/tags", Tag.serializer(), "items", "tasks")
    val trash = Resource("/trash?page=1", Page.serializer(Trashed.serializer()), setOf("items", "tasks", "pages"))

    val trashedExpenses = list("/me/expenses/trash", Expense.serializer(), "spending")

    fun tasks(page: Int = 1, completed: Boolean = false) =
        Resource("/me/tasks?page=$page${if (completed) "&completed=true" else ""}", Page.serializer(Task.serializer()), setOf("tasks", "items"))

    fun spaceTasks(spaceId: String) = Resource("/spaces/$spaceId/tasks?page=1", Page.serializer(Task.serializer()), setOf("tasks", "items"))

    fun spacePages(spaceId: String) = list("/spaces/$spaceId/notes", Note.serializer(), "page-details", "pages", "items")

    fun spaceTags(spaceId: String) = list("/spaces/$spaceId/tags", Tag.serializer(), "items", "tasks")

    fun members(spaceId: String) = list("/spaces/$spaceId/members", Member.serializer(), "spaces")

    fun task(id: String) = Resource("/tasks/$id", Task.serializer(), setOf("tasks", "task-details"))

    fun taskComments(id: String) = list("/tasks/$id/comments", Comment.serializer(), "task-details")

    fun agenda(from: String, to: String) = list("/agenda?from=$from&to=$to", AgendaEntry.serializer(), "items", "tasks", "subscriptions", "spending")

    fun event(id: String) = Resource("/events/$id", Event.serializer(), setOf("items"))

    fun calendarEvent(entry: AgendaEntry) = Resource("/calendars/${entry.calendarId}/event?uid=${Uri.encode(entry.uid)}", CalendarEvent.serializer(), setOf("items"))

    fun month(month: String? = null) = Resource("/me/spending${if (month == null) "" else "?month=$month"}", SpendingMonth.serializer(), setOf("spending", "items"), daily = month == null)

    fun transactions(query: String) = if (query.isEmpty()) transactions else Resource("/me/expenses?limit=60&$query", Transactions.serializer(), setOf("spending", "items"))

    fun expense(id: String) = Resource("/expenses/$id", Expense.serializer(), setOf("spending"))

    fun subscription(id: String) = Resource("/subscriptions/$id", Subscription.serializer(), setOf("subscriptions"), daily = true)

    fun subscriptionPrices(id: String) = list("/subscriptions/$id/prices", SubscriptionPrice.serializer(), "subscriptions")

    fun day(day: String) = Resource("/me/journal/$day", DaySummary.serializer(), setOf("journal", "items", "tasks", "habits", "spending"))

    fun note(id: String) = Resource("/notes/$id", Note.serializer(), setOf("page-details", "items"))

    fun document(id: String) = Resource("/notes/$id/document", Document.serializer(), setOf("page-details", "pages"), maxAgeMillis = 15_000)

    fun noteComments(id: String) = list("/notes/$id/comments", Comment.serializer(), "page-comments")

    fun board(id: String) = Resource("/notes/$id/board", Board.serializer(), setOf("page-details", "pages"), maxAgeMillis = 15_000)

    fun drive(query: String = "") = Resource("/me/drive$query", DriveListing.serializer(), setOf("items"))

    fun meals(from: String) = list("/me/meal-plan?from=$from", Meal.serializer(), "items")

    val startup: List<Resource<*>> = listOf(me, home, today, habits, captures, unread, spaces, categories, accounts, tasks(), month())

    val offline: List<Resource<*>> = startup + listOf(lists, transactions, subscriptions, subscriptionSummary, installments, savings, netWorth, insights, journal, pages, quickNotes, boards, bookmarks, goals, people, recipes, inbox)

    private fun <T> list(path: String, item: KSerializer<T>, vararg topics: String, daily: Boolean = false, maxAge: Long = HALF_DAY) =
        Resource(path, ListSerializer(item), topics.toSet(), daily, maxAge)
}
