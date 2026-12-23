package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Blocks
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.Resource
import com.projectgraphite.strata.core.Transport
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.given
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.core.readNode
import com.projectgraphite.strata.core.rebase
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val MOST_OPS = 200
private val documentPath = Regex("/notes/[^/]+/document")

private fun now(): String = Days.now().toInstant().toString()

private fun <T> List<T>.swapped(match: (T) -> Boolean, change: (T) -> T) = map { if (match(it)) change(it) else it }

private fun pageLists(spaceId: String?): List<Resource<List<Note>>> = listOf(Resources.pages, Resources.boards, Resources.quickNotes) + listOfNotNull(spaceId?.let(Resources::spacePages))

private val journalTitle = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)

fun Actions.createJournalPage(day: LocalDate): String {
    val note = Note(localId(), title = journalTitle.format(day), journal = true, updatedAt = now())
    store.send("The journal page", "POST", "/me/journal/$day/page", localId = note.id) {
        put(Resources.note(note.id), note)
        put(Resources.document(note.id), Document())
        change(Resources.day(day.toString())) { it.copy(page = DayPage(note.id, note.title)) }
        change(Resources.journal) { year -> year.copy(days = year.days.filter { it.day != day.toString() } + JournalDay(day.toString(), year.days.find { it.day == day.toString() }?.mood, note.id)) }
    }
    return note.id
}

suspend fun mendDocument(server: Transport, path: String, body: String): Boolean {
    if (!documentPath.matches(path)) return false
    val ops = (json.parseToJsonElement(body).jsonObject.getValue("ops") as JsonArray).map { it.jsonObject }
    val current = json.decodeFromString(Document.serializer(), server.send("GET", path).body).blocks.map(::readNode)
    rebase(ops, current).chunked(MOST_OPS).forEach { server.send("PATCH", path, fields("ops" to it).toString()) }
    return true
}

fun Actions.saveDocument(id: String, ops: List<JsonObject>, blocks: Blocks) = ops.chunked(MOST_OPS).forEach { part ->
    store.send("The last change to this page", "PATCH", "/notes/$id/document", fields("ops" to part)) { put(Resources.document(id), Document(blocks = blocks.map(Node::json))) }
}

fun Actions.createPage(title: String = "", parent: Note? = null, spaceId: String? = parent?.spaceId, board: Boolean = false): String {
    val note = Note(localId(), title = title, spaceId = spaceId, kind = if (board) "board" else "note", parentId = parent?.id, position = Double.MAX_VALUE, updatedAt = now(), path = parent?.let { it.path + Crumb(it.id, it.title) }.orEmpty())
    store.send(
        title.ifEmpty { if (board) "The new board" else "The new page" },
        "POST",
        if (spaceId == null) "/me/notes" else "/spaces/$spaceId/notes",
        given("title" to title.takeIf(String::isNotEmpty), "parentId" to parent?.id, "board" to true.takeIf { board }),
        localId = note.id,
    ) {
        put(Resources.note(note.id), note)
        if (!board) put(Resources.document(note.id), Document())
        change(if (board) Resources.boards else Resources.pages) { listOf(note) + it }
        if (spaceId != null) change(Resources.spacePages(spaceId)) { it + note }
    }
    return note.id
}

fun Actions.updateNote(note: Note, changes: JsonObject, change: (Note) -> Note) = store.send("The change to ${note.title.ifEmpty { "this page" }}", "PATCH", "/notes/${note.id}", changes) {
    change(Resources.note(note.id), change)
    pageLists(note.spaceId).forEach { list -> change(list) { notes -> notes.swapped({ it.id == note.id }, change) } }
}

fun Actions.pin(note: Note) = updateNote(note, fields("pinned" to (note.pinnedAt == null))) { it.copy(pinnedAt = if (note.pinnedAt == null) now() else null) }

fun Actions.trash(note: Note, name: String) = trash(note.id, name) { pageLists(note.spaceId).forEach { list -> change(list) { notes -> notes.filter { it.id != note.id } } } }

fun Actions.comment(noteId: String, body: String, author: Me?, blockId: String? = null, parentId: String? = null) {
    val comment = Comment(localId(), body, parentId, blockId, author?.let { Person(it.id, it.handle, it.displayName) }, now())
    store.send("Your comment", "POST", "/notes/$noteId/comments", given("body" to body, "blockId" to blockId, "parentId" to parentId), localId = comment.id) { change(Resources.noteComments(noteId)) { it + comment } }
}

fun Actions.settle(noteId: String, comment: Comment) = store.send("The comment", if (comment.resolvedAt == null) "PUT" else "DELETE", "/comments/${comment.id}/resolved") {
    change(Resources.noteComments(noteId)) { list -> list.swapped({ it.id == comment.id }) { it.copy(resolvedAt = if (comment.resolvedAt == null) now() else null) } }
}

fun Actions.deleteComment(noteId: String, comment: Comment) = store.send("Deleting a comment", "DELETE", "/comments/${comment.id}") { change(Resources.noteComments(noteId)) { list -> list.filter { it.id != comment.id && it.parentId != comment.id } } }

fun Actions.trash(bookmark: Bookmark) = trash(bookmark.id, bookmark.title) { change(Resources.bookmarks) { list -> list.filter { it.id != bookmark.id } } }

fun Actions.createFolder(name: String, parentId: String?, query: String) {
    val folder = DriveEntry(localId(), "folder", name, updatedAt = now())
    store.send(name, "POST", "/folders", given("name" to name, "parentId" to parentId), localId = folder.id) { change(Resources.drive(query)) { it.copy(entries = listOf(folder) + it.entries) } }
}

fun Actions.rename(entry: DriveEntry, name: String, query: String) = store.send("Renaming ${entry.name}", "PATCH", "/drive/${entry.id}", fields("name" to name)) {
    change(Resources.drive(query)) { listing -> listing.copy(entries = listing.entries.swapped({ it.id == entry.id }) { it.copy(name = name) }) }
}

fun Actions.trash(entry: DriveEntry, query: String) {
    val ids = fields("itemIds" to listOf(entry.id))
    store.send("Deleting ${entry.name}", "POST", "/drive/trash", ids) { change(Resources.drive(query)) { listing -> listing.copy(entries = listing.entries.filter { it.id != entry.id }) } }
    store.say("Moved ${entry.name} to the trash", "Undo") { store.send("Restoring ${entry.name}", "POST", "/drive/restore", ids) { change(Resources.drive(query)) { it.copy(entries = it.entries + entry) } } }
}

fun Actions.saveGoal(goal: Goal, isNew: Boolean) {
    val months = when (goal.period) { "year" -> 12; "quarter" -> 3; else -> 1 }
    val from = YearMonth.from(LocalDate.parse(goal.startsOn)).let { it.withMonth((it.monthValue - 1) / months * months + 1) }
    val shown = goal.copy(startsOn = from.atDay(1).toString(), endsOn = from.plusMonths(months - 1L).atEndOfMonth().toString(), progress = if (goal.target != null && goal.target > 0) ((goal.current ?: 0.0) / goal.target).coerceIn(0.0, 1.0) else goal.progress)
    val body = fields("title" to goal.title, "period" to goal.period, "startsOn" to goal.startsOn, "why" to goal.why, "target" to goal.target, "current" to goal.current, "unit" to goal.unit)
    store.send(goal.title, if (isNew) "POST" else "PATCH", if (isNew) "/me/goals" else "/goals/${goal.id}", body, localId = goal.id.takeIf { isNew }) { change(Resources.goals) { goals -> if (isNew) goals + shown else goals.swapped({ it.id == goal.id }) { shown } } }
}

fun Actions.settle(goal: Goal, status: String) {
    fun send(to: String) = store.send("The change to ${goal.title}", "PATCH", "/goals/${goal.id}", fields("status" to to)) {
        change(Resources.goals) { goals -> goals.filter { it.id != goal.id } + listOf(goal.copy(status = to)).filter { to == "active" } }
        change(LibraryResources.finishedGoals) { goals -> listOf(goal.copy(status = to)).filter { to != "active" } + goals.filter { it.id != goal.id } }
    }
    send(status)
    store.say(when (status) { "done" -> "Reached ${goal.title}"; "dropped" -> "Let go of ${goal.title}"; else -> "${goal.title} is active again" }, "Undo") { send(goal.status) }
}

fun Actions.trash(goal: Goal) = trash(goal.id, goal.title) { listOf(Resources.goals, LibraryResources.finishedGoals).forEach { list -> change(list) { goals -> goals.filter { it.id != goal.id } } } }

fun Actions.saveHabit(habit: Habit, isNew: Boolean) = store.send(habit.name, if (isNew) "POST" else "PATCH", if (isNew) "/me/habits" else "/habits/${habit.id}", fields("name" to habit.name, "perWeek" to habit.perWeek), localId = habit.id.takeIf { isNew }) {
    change(Resources.habits) { habits -> if (isNew) habits + habit else habits.swapped({ it.id == habit.id }) { habit } }
}

fun Actions.checkYesterday(habit: Habit) {
    val day = Days.today().minusDays(1).toString()
    val done = day in habit.recent
    store.send(habit.name, if (done) "DELETE" else "PUT", "/habits/${habit.id}/check-ins/$day") { change(Resources.habits) { habits -> habits.swapped({ it.id == habit.id }) { it.copy(recent = if (done) it.recent - day else it.recent + day) } } }
}

fun Actions.deleteHabit(habit: Habit) = store.send("Deleting ${habit.name}", "DELETE", "/habits/${habit.id}") { change(Resources.habits) { habits -> habits.filter { it.id != habit.id } } }

fun Actions.savePerson(person: Contact, isNew: Boolean) = store.send(
    person.name,
    if (isNew) "POST" else "PATCH",
    if (isNew) "/me/people" else "/people/${person.id}",
    fields("name" to person.name, "relationship" to person.relationship, "birthdayMonth" to person.birthdayMonth, "birthdayDay" to person.birthdayDay, "birthYear" to person.birthYear, "email" to person.email, "phone" to person.phone, "notes" to person.notes),
    localId = person.id.takeIf { isNew },
) { change(Resources.people) { people -> if (isNew) people + person else people.swapped({ it.id == person.id }) { person } } }

fun Actions.saveGifts(person: Contact, ideas: List<GiftIdea>) = store.send("Gift ideas for ${person.name}", "PATCH", "/people/${person.id}", fields("giftIdeas" to ideas.map { fields("id" to it.id, "text" to it.text, "done" to it.done) })) {
    change(Resources.people) { people -> people.swapped({ it.id == person.id }) { it.copy(giftIdeas = ideas) } }
}

fun Actions.trash(person: Contact) = trash(person.id, person.name) { change(Resources.people) { people -> people.filter { it.id != person.id } } }

fun Actions.saveRecipe(recipe: Recipe, isNew: Boolean) = store.send(
    recipe.title,
    if (isNew) "POST" else "PATCH",
    if (isNew) "/me/recipes" else "/recipes/${recipe.id}",
    fields("title" to recipe.title, "servings" to recipe.servings, "prepMinutes" to recipe.prepMinutes, "cookMinutes" to recipe.cookMinutes, "ingredients" to recipe.ingredients, "steps" to recipe.steps, "sourceUrl" to recipe.sourceUrl),
    localId = recipe.id.takeIf { isNew },
) { change(Resources.recipes) { recipes -> if (isNew) recipes + recipe else recipes.swapped({ it.id == recipe.id }) { recipe } } }

fun Actions.trash(recipe: Recipe) = trash(recipe.id, recipe.title) { change(Resources.recipes) { recipes -> recipes.filter { it.id != recipe.id } } }

fun Actions.planMeal(day: LocalDate, meal: String, recipe: Recipe?, note: String, week: LocalDate) {
    val planned = Meal(localId(), day.toString(), meal, note, recipe?.let { RecipeName(it.id, it.title) })
    store.send("The meal", "POST", "/me/meal-plan", given("day" to planned.day, "meal" to meal, "recipeId" to recipe?.id, "note" to note.takeIf(String::isNotEmpty)), localId = planned.id) { change(Resources.meals(week.toString())) { it + planned } }
}

fun Actions.removeMeal(meal: Meal, week: LocalDate) = store.send("Removing the meal", "DELETE", "/meal-plan/${meal.id}") { change(Resources.meals(week.toString())) { meals -> meals.filter { it.id != meal.id } } }
