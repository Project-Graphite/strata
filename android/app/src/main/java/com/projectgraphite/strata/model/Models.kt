package com.projectgraphite.strata.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class Page<T>(val page: Int = 1, val totalPages: Int = 1, val totalResults: Int = 0, val results: List<T> = emptyList())

@Serializable
data class Me(
    val id: String,
    val email: String = "",
    val handle: String = "",
    val displayName: String = "",
    val avatarId: String? = null,
    val timeZone: String = "UTC",
    val timeFormat: String = "auto",
    val homeCurrency: String? = null,
    val weekStart: Int = 1,
    val weekendDays: List<Int> = emptyList(),
    val monthStartDay: Int = 1,
    val budgetsEnabled: Boolean = true,
    val role: String = "member",
)

@Serializable
data class HomeSummary(val nextEvent: AgendaEntry? = null, val dueToday: Int = 0, val safeToSpend: Amount? = null, val toReview: Int = 0, val payments: Payments = Payments(), val invitations: Int = 0, val unread: Int = 0)

@Serializable
data class Amount(val amountMinor: Long, val currency: String)

@Serializable
data class Payments(val missed: Int = 0, val upcoming: Int = 0)

@Serializable
data class Person(val id: String, val handle: String = "", val displayName: String = "")

@Serializable
data class Tag(val id: String, val name: String, val color: String = "gray", val spaceId: String? = null)

@Serializable
data class Counts(val total: Int = 0, val done: Int = 0)

@Serializable
data class Task(
    val id: String,
    val spaceId: String? = null,
    val title: String,
    val listId: String? = null,
    val parentId: String? = null,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val timeZone: String? = null,
    val repeatRule: String? = null,
    val priority: Int = 0,
    val position: Double = 0.0,
    val status: String = "open",
    val type: String = "task",
    val columnId: String? = null,
    val labels: List<Tag> = emptyList(),
    val subtaskCounts: Counts = Counts(),
    val assignee: Person? = null,
    val completedAt: String? = null,
    val createdAt: String = "",
    val description: JsonObject? = null,
    val subtasks: List<Task> = emptyList(),
) {
    val done get() = status == "done"
}

@Serializable
data class TaskList(val id: String, val spaceId: String? = null, val title: String, val openTasks: Int = 0)

@Serializable
data class Comment(val id: String, val body: String = "", val parentId: String? = null, val blockId: String? = null, val author: Person? = null, val createdAt: String = "", val resolvedAt: String? = null)

@Serializable
data class AgendaEntry(
    val kind: String,
    val itemId: String,
    val spaceId: String? = null,
    val title: String,
    val allDay: Boolean = false,
    val start: String,
    val end: String? = null,
    val location: String? = null,
    val calendar: String? = null,
    val calendarId: String? = null,
    val uid: String? = null,
) {
    val happening get() = kind == "event" || kind == "external"
}

@Serializable
data class Guest(val id: String, val name: String = "", val email: String? = null, val response: String? = null, val note: String? = null)

@Serializable
data class Headcount(val yes: Int = 0, val no: Int = 0, val maybe: Int = 0, val pending: Int = 0)

@Serializable
data class Event(
    val id: String,
    val spaceId: String? = null,
    val title: String,
    val startsOn: String,
    val startTime: String? = null,
    val endsOn: String = startsOn,
    val endTime: String? = null,
    val timeZone: String? = null,
    val repeatRule: String? = null,
    val location: String? = null,
    val meetingUrl: String? = null,
    val description: String = "",
    val reminderMinutes: Int? = null,
    val guests: List<Guest> = emptyList(),
    val headcount: Headcount = Headcount(),
)

@Serializable
data class CalendarEvent(val repeatRule: String? = null, val meetingUrl: String? = null, val description: String = "", val organizer: String? = null)

@Serializable
data class SubscribedCalendar(val id: String, val name: String = "", val host: String = "", val lastError: String? = null, val events: Int = 0)

@Serializable
data class Expense(
    val id: String,
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val spentOn: String,
    val category: String = "other",
    val paymentLabel: String? = null,
    val note: String = "",
    val direction: String = "spent",
    val kind: String = "purchase",
    val status: String = "posted",
    val merchant: String? = null,
    val source: String = "manual",
    val accountId: String? = null,
    val toAccountId: String? = null,
    val cardDigits: String? = null,
    val trashedAt: String? = null,
)

@Serializable
data class DayTotal(val day: String, val spentMinor: Long = 0, val receivedMinor: Long = 0)

@Serializable
data class Transactions(val currency: String = "", val count: Int? = null, val next: String? = null, val days: List<DayTotal> = emptyList(), val expenses: List<Expense> = emptyList())

@Serializable
data class Pace(val projectedMinor: Long = 0, val overOn: String? = null)

@Serializable
data class CategorySpend(val category: String, val spentMinor: Long = 0, val budgetMinor: Long? = null, val carriedMinor: Long = 0, val committedMinor: Long = 0, val pace: Pace? = null)

@Serializable
data class SpendingPlan(val budgetMinor: Long? = null, val currency: String? = null, val startDay: Int = 1, val rollover: Boolean = false)

@Serializable
data class Budget(val category: String, val amountMinor: Long, val currency: String)

@Serializable
data class SpendingMonth(
    val month: String,
    val from: String,
    val until: String,
    val currency: String,
    val spentMinor: Long = 0,
    val receivedMinor: Long = 0,
    val budgetMinor: Long? = null,
    val carriedMinor: Long = 0,
    val safeDailyMinor: Long? = null,
    val committedMinor: Long = 0,
    val upcomingMinor: Long = 0,
    val pace: Pace? = null,
    val budgetsEnabled: Boolean = true,
    val categories: List<CategorySpend> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val plan: SpendingPlan = SpendingPlan(),
    val missing: List<String> = emptyList(),
) {
    fun limit(minor: Long? = budgetMinor) = minor.takeIf { budgetsEnabled }
}

@Serializable
data class Period(val month: String, val spentMinor: Long = 0, val receivedMinor: Long = 0, val categories: List<CategorySpend> = emptyList())

@Serializable
data class MerchantTotal(val merchant: String, val count: Int = 0, val totalMinor: Long = 0, val averageMinor: Long = 0, val lastOn: String = "")

@Serializable
data class Insights(val currency: String, val missing: List<String> = emptyList(), val periods: List<Period> = emptyList(), val merchants: List<MerchantTotal> = emptyList(), val days: List<DayTotal> = emptyList())

@Serializable
data class BalancePoint(val at: String, val balanceMinor: Long, val source: String = "")

@Serializable
data class Account(
    val id: String,
    val name: String,
    val kind: String = "bank_current",
    val currency: String,
    val institution: String? = null,
    val colour: String? = null,
    val cardDigits: List<String> = emptyList(),
    val senders: List<String> = emptyList(),
    val history: List<BalancePoint> = emptyList(),
    val creditLimitMinor: Long? = null,
    val dueDay: Int? = null,
    val balanceMinor: Long = 0,
    val archivedAt: String? = null,
)

@Serializable
data class SuggestedTransfer(val expenseId: String = "", val fromAccountId: String = "", val toAccountId: String = "")

@Serializable
data class Suggestion(
    val direction: String? = null,
    val amountMinor: Long? = null,
    val currency: String? = null,
    val merchant: String? = null,
    val cardDigits: String? = null,
    val accountId: String? = null,
    val paymentLabel: String? = null,
    val occurredOn: String? = null,
    val title: String? = null,
    val category: String? = null,
    val transfer: SuggestedTransfer? = null,
) {
    fun complete(anyAccounts: Boolean = true) = direction != null && amountMinor != null && currency != null && (accountId != null || !anyAccounts)
}

@Serializable
data class Capture(val id: String, val sender: String, val text: String, val receivedAt: String, val suggestion: Suggestion = Suggestion())

@Serializable
data class Category(val name: String, val colour: String = "gray", val icon: String? = null, val kind: String = "expense", val uses: Int = 0)

@Serializable
data class Subscription(
    val id: String,
    val name: String,
    val amountMinor: Long,
    val currency: String,
    val repeatRule: String = "FREQ=MONTHLY",
    val startDate: String,
    val nextRenewal: String? = null,
    val trialEndsOn: String? = null,
    val category: String = "other",
    val paymentLabel: String? = null,
    val cancelUrl: String? = null,
    val usedBy: String? = null,
    val reminderDays: Int? = null,
    val lastUsedOn: String? = null,
    val cancelledOn: String? = null,
)

@Serializable
data class SubscriptionPrice(val amountMinor: Long, val currency: String, val effectiveFrom: String)

@Serializable
data class PeriodTotal(val currency: String, val yearlyMinor: Long = 0, val monthlyMinor: Long = 0)

@Serializable
data class SubscriptionSummary(val home: PeriodTotal? = null, val totals: List<PeriodTotal> = emptyList(), val upcoming: List<Subscription> = emptyList(), val trials: List<Subscription> = emptyList(), val stillWorthIt: List<Subscription> = emptyList())

@Serializable
data class Installment(
    val id: String,
    val accountId: String? = null,
    val name: String,
    val currency: String,
    val monthlyMinor: Long,
    val count: Int,
    val firstDueOn: String,
    val paidCount: Int = 0,
    val totalMinor: Long = 0,
    val remainingMinor: Long = 0,
    val nextDueOn: String? = null,
    val status: String = "due",
)

@Serializable
data class SavingsGoal(val id: String, val accountId: String? = null, val name: String, val currency: String, val targetMinor: Long, val savedMinor: Long? = null, val dueOn: String? = null)

@Serializable
data class Asset(val id: String, val name: String, val kind: String = "other", val currency: String, val valueMinor: Long, val ratePercent: Double? = null, val maturesOn: String? = null)

@Serializable
data class NetWorth(val currency: String, val missing: List<String> = emptyList(), val accountsMinor: Long = 0, val assetsMinor: Long = 0, val installmentsMinor: Long = 0, val totalMinor: Long = 0, val assets: List<Asset> = emptyList())

@Serializable
data class Habit(val id: String, val name: String, val perWeek: Int = 7, val today: String = "", val checkedToday: Boolean = false, val thisWeek: Int = 0, val streak: Int = 0, val recent: List<String> = emptyList())

@Serializable
data class JournalDay(val day: String, val mood: Int? = null, val noteId: String? = null)

@Serializable
data class JournalYear(val year: Int, val today: String, val days: List<JournalDay> = emptyList())

@Serializable
data class DayPage(val id: String, val title: String = "", val preview: String = "")

@Serializable
data class DayTransaction(val id: String, val title: String, val amountMinor: Long, val currency: String, val direction: String = "spent")

@Serializable
data class HabitName(val id: String, val name: String)

@Serializable
data class DaySummary(
    val day: String,
    val mood: Int? = null,
    val page: DayPage? = null,
    val agenda: List<AgendaEntry> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val habits: List<HabitName> = emptyList(),
    val transactions: List<DayTransaction> = emptyList(),
)

@Serializable
data class Note(
    val id: String,
    val slug: String = "",
    val spaceId: String? = null,
    val title: String = "",
    val kind: String = "note",
    val parentId: String? = null,
    val position: Double = 0.0,
    val icon: String? = null,
    val pinnedAt: String? = null,
    val template: Boolean = false,
    val quick: Boolean = false,
    val database: Boolean = false,
    val journal: Boolean = false,
    val draft: Boolean = false,
    val updatedAt: String = "",
    val editable: Boolean = true,
    val preview: String = "",
    val path: List<Crumb> = emptyList(),
)

@Serializable
data class Crumb(val id: String, val title: String = "", val name: String = "")

@Serializable
data class Document(val revision: String = "", val blocks: List<JsonObject> = emptyList())

@Serializable
data class Board(val elements: List<JsonObject> = emptyList(), val files: JsonElement? = null)

@Serializable
data class Bookmark(val id: String, val title: String = "", val url: String, val siteName: String? = null, val description: String? = null, val readAt: String? = null, val createdAt: String = "")

@Serializable
data class Goal(
    val id: String,
    val title: String,
    val period: String = "year",
    val startsOn: String = "",
    val endsOn: String = "",
    val status: String = "active",
    val why: String = "",
    val target: Double? = null,
    val current: Double? = null,
    val unit: String? = null,
    val tasks: Counts = Counts(),
    val habitCount: Int = 0,
    val progress: Double? = null,
)

@Serializable
data class GiftIdea(val id: String, val text: String, val done: Boolean = false)

@Serializable
data class Contact(
    val id: String,
    val name: String,
    val relationship: String? = null,
    val birthdayMonth: Int? = null,
    val birthdayDay: Int? = null,
    val birthYear: Int? = null,
    val nextBirthday: String? = null,
    val turning: Int? = null,
    val email: String? = null,
    val phone: String? = null,
    val notes: String = "",
    val giftIdeas: List<GiftIdea> = emptyList(),
)

@Serializable
data class Recipe(
    val id: String = "",
    val title: String,
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val sourceUrl: String? = null,
)

@Serializable
data class RecipeName(val id: String, val title: String)

@Serializable
data class Meal(val id: String, val day: String, val meal: String, val note: String = "", val recipe: RecipeName? = null)

@Serializable
data class Space(val id: String, val slug: String = "", val name: String, val color: String = "gray", val description: String = "", val archived: Boolean = false, val role: String = "viewer") {
    val editable get() = role != "viewer" && !archived
}

@Serializable
data class Member(val userId: String, val handle: String = "", val displayName: String = "", val role: String = "viewer")

@Serializable
data class Invitation(val id: String, val space: SpaceName? = null, val inviter: Inviter? = null, val role: String? = null, val note: String? = null)

@Serializable
data class Inviter(val handle: String = "", val displayName: String = "")

@Serializable
data class SpaceName(val id: String = "", val name: String = "")

@Serializable
data class InboxItem(val id: String, val kind: String, val title: String, val body: String? = null, val link: String? = null, val read: Boolean = false, val createdAt: String)

@Serializable
data class InboxSummary(val unread: Int = 0)

@Serializable
data class DriveEntry(val id: String, val kind: String = "file", val name: String = "", val sizeBytes: Long? = null, val mimeType: String? = null, val updatedAt: String? = null, val createdAt: String? = null)

@Serializable
data class DriveListing(val path: List<Crumb> = emptyList(), val entries: List<DriveEntry> = emptyList())

@Serializable
data class StorageUse(val quotaBytes: Long = 0, val usedBytes: Long = 0)

@Serializable
data class Device(val id: String, val deviceLabel: String = "", val signedInAt: String = "", val lastUsedAt: String = "", val current: Boolean = false)

@Serializable
data class SearchHit(val id: String, val spaceId: String? = null, val spaceName: String? = null, val kind: String, val quick: Boolean = false, val slug: String? = null, val journal: Boolean = false, val title: String = "", val archived: Boolean = false)

@Serializable
data class SearchResults(val items: List<SearchHit> = emptyList(), val tags: List<Tag> = emptyList())

@Serializable
data class Trashed(val id: String, val kind: String, val title: String = "", val trashedAt: String? = null)

@Serializable
data class TwoStep(val enabled: Boolean = false)
