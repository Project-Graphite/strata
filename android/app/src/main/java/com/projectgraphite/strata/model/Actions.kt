package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Resource
import com.projectgraphite.strata.core.Store
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.given
import com.projectgraphite.strata.core.localId
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.JsonObject

private const val TASK_PAGES = 5
private const val AGENDA_BEFORE = 14L
private const val AGENDA_DAYS = 98L
private const val WEEK_DAYS = 7L

class Actions(internal val store: Store) {
    private fun taskLists(spaceId: String?): List<Resource<Page<Task>>> = (1..TASK_PAGES).map(Resources::tasks) + listOfNotNull(spaceId?.let(Resources::spaceTasks))

    private fun editTask(task: Task, change: (Task) -> Task) {
        val edit = { list: List<Task> -> list.map { if (it.id == task.id) change(it) else it } }
        store.change(Resources.today, edit)
        taskLists(task.spaceId).forEach { page -> store.change(page) { it.copy(results = edit(it.results)) } }
        store.change(Resources.task(task.id)) { change(it).copy(subtasks = it.subtasks) }
        task.parentId?.let { parent -> store.change(Resources.task(parent)) { it.copy(subtasks = edit(it.subtasks)) } }
        if (task.repeatRule == null) plan(change(task))
    }

    private fun dropTask(task: Task) {
        store.change(Resources.today) { list -> list.filter { it.id != task.id } }
        taskLists(task.spaceId).forEach { page -> store.change(page) { it.copy(results = it.results.filter { entry -> entry.id != task.id }) } }
        task.parentId?.let { parent -> store.change(Resources.task(parent)) { it.copy(subtasks = it.subtasks.filter { entry -> entry.id != task.id }) } }
        place(task.id, null)
    }

    private fun plan(task: Task) = place(task.id, task.dueDate?.takeIf { !task.done }?.let { AgendaEntry("task", task.id, task.spaceId, task.title, task.dueTime == null, moment(it, task.dueTime)) })

    private fun place(id: String, entry: AgendaEntry?) = listOf(agendaStart(YearMonth.from(Days.today())) to AGENDA_DAYS, Days.today() to WEEK_DAYS).forEach { (from, length) ->
        val shown = entry?.takeIf { Days.local(it.start).toLocalDate() < from.plusDays(length) && Days.local(it.end ?: it.start).toLocalDate() >= from }
        store.change(agenda(from, length)) { list -> (list.filter { it.itemId != id } + listOfNotNull(shown)).sortedBy(AgendaEntry::start) }
    }

    fun toggle(task: Task) {
        val done = !task.done
        store.send(if (done) "Completing ${task.title}" else "Reopening ${task.title}", "POST", "/tasks/${task.id}/${if (done) "complete" else "reopen"}") {
            editTask(task) { it.copy(status = if (done) "done" else "open") }
            if (task.dueDate != null && Days.day(task.dueDate) <= Days.today()) store.change(Resources.home) { it.copy(dueToday = (it.dueToday + if (done) -1 else 1).coerceAtLeast(0)) }
        }
        if (done) store.say("Completed ${task.title}", "Undo") { toggle(task.copy(status = "done")) }
    }

    fun updateTask(task: Task, changes: JsonObject, change: (Task) -> Task) = store.send("The change to ${task.title}", "PATCH", "/tasks/${task.id}", changes) { editTask(task, change) }

    fun reschedule(task: Task, day: LocalDate?) {
        updateTask(task, if (day == null) fields("dueDate" to null, "dueTime" to null) else fields("dueDate" to day.toString())) { it.copy(dueDate = day?.toString(), dueTime = if (day == null) null else it.dueTime) }
        val undone = fields("dueDate" to task.dueDate, "dueTime" to task.dueTime)
        store.say(if (day == null) "Removed the date" else "Moved to ${Days.label(day)}", "Undo") { updateTask(task, undone) { it.copy(dueDate = task.dueDate, dueTime = task.dueTime) } }
    }

    fun createTask(title: String, day: LocalDate? = null, time: LocalTime? = null, priority: Int = 0, spaceId: String? = null, listId: String? = null, parent: Task? = null, tagIds: List<String> = emptyList()): Task {
        val id = localId()
        val task = Task(id = id, spaceId = spaceId, title = title, listId = listId, parentId = parent?.id, dueDate = day?.toString(), dueTime = time?.toString()?.take(5), priority = priority, position = Double.MAX_VALUE)
        store.send(
            title,
            "POST",
            if (spaceId == null) "/me/tasks" else "/spaces/$spaceId/tasks",
            given("title" to title, "dueDate" to task.dueDate, "dueTime" to task.dueTime, "priority" to priority.takeIf { it > 0 }, "listId" to listId, "parentId" to parent?.id),
            localId = id,
        ) {
            store.put(Resources.task(id), task)
            store.change(if (spaceId == null) Resources.tasks() else Resources.spaceTasks(spaceId)) { it.copy(results = it.results + task, totalResults = it.totalResults + 1) }
            if (day != null && day <= Days.today()) store.change(Resources.today) { it + task }
            if (parent != null) store.change(Resources.task(parent.id)) { it.copy(subtasks = it.subtasks + task) }
            plan(task)
        }
        if (tagIds.isNotEmpty()) store.send("The labels of $title", "PUT", "/items/$id/tags", fields("tagIds" to tagIds))
        return task
    }

    fun trash(id: String, name: String, apply: Store.() -> Unit) {
        store.send("Deleting $name", "POST", "/items/$id/trash", apply = apply)
        store.say("Moved $name to the trash", "Undo") { store.send("Restoring $name", "POST", "/items/$id/restore") }
    }

    fun trash(task: Task) = trash(task.id, task.title) { dropTask(task) }

    fun check(habit: Habit, on: Boolean) = store.send(habit.name, if (on) "PUT" else "DELETE", "/habits/${habit.id}/check-ins/${Days.today()}") {
        store.change(Resources.habits) { habits ->
            habits.map { if (it.id == habit.id) it.copy(checkedToday = on, thisWeek = (it.thisWeek + if (on) 1 else -1).coerceAtLeast(0), streak = if (it.perWeek < 7) it.streak else (it.streak + if (on) 1 else -1).coerceAtLeast(0)) else it }
        }
    }

    fun mood(day: LocalDate, mood: Int?) = store.send("Your mood", "PUT", "/me/journal/$day/mood", fields("mood" to mood)) {
        store.change(Resources.journal) { year -> year.copy(days = year.days.filter { it.day != day.toString() } + JournalDay(day.toString(), mood, year.days.find { it.day == day.toString() }?.noteId)) }
        store.change(Resources.day(day.toString())) { it.copy(mood = mood) }
    }

    fun createExpense(
        title: String,
        amountMinor: Long,
        currency: String,
        day: LocalDate,
        direction: String = "spent",
        category: String? = null,
        accountId: String? = null,
        toAccountId: String? = null,
        note: String = "",
    ) {
        val expense = Expense(localId(), title, amountMinor, currency, day.toString(), category ?: "other", direction = direction, accountId = accountId, toAccountId = toAccountId, note = note)
        store.send(
            title,
            "POST",
            "/me/expenses",
            given("title" to title, "amountMinor" to amountMinor, "currency" to currency, "spentOn" to day.toString(), "direction" to direction, "category" to category, "accountId" to accountId, "toAccountId" to toAccountId, "note" to note.takeIf(String::isNotEmpty)),
            localId = expense.id,
        ) {
            store.put(Resources.expense(expense.id), expense)
            store.change(Resources.transactions) { it.copy(expenses = (it.expenses + expense).sortedByDescending(Expense::spentOn), count = it.count?.plus(1)) }
            countExpense(expense, 1)
        }
    }

    private fun countExpense(expense: Expense, sign: Int) {
        store.change(Resources.month()) { month ->
            if (expense.currency != month.currency || expense.spentOn !in month.from..month.until) return@change month
            val change = expense.amountMinor * if (expense.direction == "refund") -sign else sign
            when (expense.direction) {
                "spent", "refund" -> month.copy(
                    spentMinor = month.spentMinor + change,
                    categories = if (month.categories.any { it.category == expense.category }) month.categories.map { if (it.category == expense.category) it.copy(spentMinor = it.spentMinor + change) else it } else month.categories + CategorySpend(expense.category, change),
                )
                "received" -> month.copy(receivedMinor = month.receivedMinor + change)
                else -> month
            }
        }
        store.change(Resources.accounts) { accounts ->
            accounts.map {
                val flow = when {
                    it.id == expense.toAccountId -> expense.amountMinor
                    it.id != expense.accountId -> 0
                    expense.direction == "received" || expense.direction == "refund" -> expense.amountMinor
                    else -> -expense.amountMinor
                }
                if (it.currency == expense.currency) it.copy(balanceMinor = it.balanceMinor + flow * sign) else it
            }
        }
    }

    fun updateExpense(expense: Expense, changed: Expense) {
        store.send(
            "The change to ${changed.title}",
            "PATCH",
            "/expenses/${expense.id}",
            fields("title" to changed.title, "amountMinor" to changed.amountMinor, "currency" to changed.currency, "spentOn" to changed.spentOn, "category" to changed.category, "direction" to changed.direction, "accountId" to changed.accountId, "toAccountId" to changed.toAccountId, "note" to changed.note),
        ) {
            store.put(Resources.expense(expense.id), changed)
            store.change(Resources.transactions) { page -> page.copy(expenses = page.expenses.map { if (it.id == expense.id) changed else it }) }
            countExpense(expense, -1)
            countExpense(changed, 1)
        }
    }

    fun trash(expense: Expense) {
        store.send("Deleting ${expense.title}", "POST", "/me/expenses/trash", fields("ids" to listOf(expense.id))) {
            store.change(Resources.transactions) { page -> page.copy(expenses = page.expenses.filter { it.id != expense.id }) }
            countExpense(expense, -1)
        }
        store.say("Moved ${expense.title} to the trash", "Undo") { store.send("Restoring ${expense.title}", "POST", "/me/expenses/restore", fields("ids" to listOf(expense.id))) { countExpense(expense, 1) } }
    }

    fun record(capture: Capture, title: String, amountMinor: Long, currency: String, direction: String, category: String?, accountId: String?, day: String, toAccountId: String? = null) {
        store.send(
            title,
            "POST",
            "/captures/${capture.id}/record",
            given(
                "title" to title,
                "amountMinor" to amountMinor,
                "currency" to currency,
                "spentOn" to day,
                "direction" to direction,
                "category" to category,
                "accountId" to accountId,
                "toAccountId" to toAccountId,
                "merchant" to capture.suggestion.merchant,
                "cardDigits" to capture.suggestion.cardDigits,
                "paymentLabel" to capture.suggestion.paymentLabel,
                "remember" to true,
            ),
        ) {
            dropCapture(capture)
            if (direction != "transfer") countExpense(Expense("", title, amountMinor, currency, day, category ?: "other", direction = direction, accountId = accountId), 1)
        }
        store.say("Saved $title")
    }

    fun recordAll(captures: List<Capture>) {
        store.send("Your bank messages", "POST", "/me/captures/record") { captures.forEach(::dropCapture) }
        store.say("Saving ${captures.size} bank messages")
    }

    fun ignore(capture: Capture, always: String? = null) {
        store.send("Ignoring a message", "POST", "/captures/${capture.id}/ignore", given("always" to always)) { dropCapture(capture) }
        store.say(if (always == null) "Ignored" else "Messages like this will be ignored from now on")
    }

    private fun dropCapture(capture: Capture) {
        store.change(Resources.captures) { list -> list.filter { it.id != capture.id } }
        store.change(Resources.home) { it.copy(toReview = (it.toReview - 1).coerceAtLeast(0)) }
    }

    fun saveEvent(event: Event, existing: Boolean) {
        val body = fields(
            "title" to event.title,
            "startsOn" to event.startsOn,
            "startTime" to event.startTime,
            "endsOn" to event.endsOn,
            "endTime" to event.endTime,
            "timeZone" to (event.timeZone ?: Days.zone.id),
            "repeatRule" to event.repeatRule,
            "location" to event.location?.takeIf(String::isNotBlank),
            "meetingUrl" to event.meetingUrl?.takeIf(String::isNotBlank),
            "description" to event.description,
            "reminderMinutes" to event.reminderMinutes,
        )
        val entry = AgendaEntry("event", event.id, event.spaceId, event.title, event.startTime == null, moment(event.startsOn, event.startTime), if (event.endTime == null) null else moment(event.endsOn, event.endTime), event.location)
        store.send(event.title, if (existing) "PATCH" else "POST", if (existing) "/events/${event.id}" else "/me/events", body, localId = event.id.takeIf { !existing }) {
            store.put(Resources.event(event.id), event)
            place(event.id, entry)
        }
    }

    fun trash(event: Event) = trash(event.id, event.title) { place(event.id, null) }

    private fun moment(day: String, time: String?): String = if (time == null) day else LocalDateTime.of(LocalDate.parse(day), LocalTime.parse(time)).atZone(Days.zone).toInstant().truncatedTo(ChronoUnit.SECONDS).toString()

    private fun agendaStart(month: YearMonth) = month.atDay(1).minusDays(AGENDA_BEFORE)

    private fun agenda(from: LocalDate, length: Long) = Resources.agenda(from.toString(), from.plusDays(length).toString())

    fun agenda(month: YearMonth = YearMonth.from(Days.today())): Resource<List<AgendaEntry>> = agenda(agendaStart(month), AGENDA_DAYS)

    fun nextWeek(): Resource<List<AgendaEntry>> = agenda(Days.today(), WEEK_DAYS)

    fun saveBookmark(url: String, title: String) {
        val bookmark = Bookmark(localId(), title.ifEmpty { url.substringAfter("://").removePrefix("www.").trimEnd('/') }, url)
        store.send(bookmark.title, "POST", "/me/bookmarks", given("url" to url, "title" to title.takeIf(String::isNotEmpty), "fetch" to true), localId = bookmark.id) { store.change(Resources.bookmarks) { listOf(bookmark) + it } }
    }

    fun read(bookmark: Bookmark, read: Boolean) = store.send(bookmark.title, "PATCH", "/bookmarks/${bookmark.id}", fields("read" to read)) {
        store.change(Resources.bookmarks) { list -> list.map { if (it.id == bookmark.id) it.copy(readAt = if (read) Days.now().toInstant().toString() else null) else it } }
    }

    fun quickNote(text: String) {
        val note = Note(localId(), quick = true, preview = text.take(200), updatedAt = Days.now().toInstant().toString())
        store.send("Your note", "POST", "/me/notes", fields("quick" to true, "text" to text), localId = note.id) {
            store.put(Resources.note(note.id), note)
            store.change(Resources.quickNotes) { listOf(note) + it }
        }
    }

    fun readInbox(item: InboxItem) {
        if (item.read) return
        store.send("Marking a notification as read", "PATCH", "/me/inbox/${item.id}", fields("read" to true)) {
            store.change(Resources.inbox) { page -> page.copy(results = page.results.map { if (it.id == item.id) it.copy(read = true) else it }) }
            store.change(Resources.unread) { it.copy(unread = (it.unread - 1).coerceAtLeast(0)) }
        }
    }

    fun readAllInbox() = store.send("Marking everything as read", "POST", "/me/inbox/read") {
        store.change(Resources.inbox) { page -> page.copy(results = page.results.map { it.copy(read = true) }) }
        store.change(Resources.unread) { it.copy(unread = 0) }
    }
}
