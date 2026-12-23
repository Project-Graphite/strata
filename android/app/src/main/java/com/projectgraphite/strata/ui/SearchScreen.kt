package com.projectgraphite.strata.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.SearchHit
import com.projectgraphite.strata.model.SearchResults
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.panelItems
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Hit(val id: String, val title: String, val hint: String, val icon: ImageVector, val group: String, val route: Route)

private const val PER_GROUP = 6

@Composable
fun SearchScreen() {
    val navigator = LocalNavigator.current
    val focus = remember { FocusRequester() }
    var typed by rememberSaveable { mutableStateOf("") }
    var here by remember { mutableStateOf<List<Hit>>(emptyList()) }
    var beyond by remember { mutableStateOf<List<Hit>>(emptyList()) }
    var settled by remember { mutableStateOf(true) }
    val hits = (here + beyond).distinctBy(Hit::id)

    LaunchedEffect(Unit) { if (typed.isEmpty()) focus.requestFocus() }
    LaunchedEffect(typed) {
        val words = typed.trim().lowercase().split(' ').filter(String::isNotEmpty)
        settled = false
        here = if (words.isEmpty()) emptyList() else withContext(Dispatchers.Default) { onThisPhone(words) }
        if (words.isEmpty()) beyond = emptyList() else {
            delay(200)
            beyond = try {
                json.decodeFromString(SearchResults.serializer(), core.api.send("GET", "/search?q=${Uri.encode(typed.trim())}").body).items.mapNotNull(::found)
            } catch (_: IOException) {
                emptyList()
            } catch (_: ApiException) {
                emptyList()
            }
        }
        settled = true
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = Gutter, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.back, "Back", { navigator.back() })
            Row(Modifier.weight(1f).background(Tone.surface, Corner.field).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BareField(typed, { typed = it }, "Search everything", Modifier.weight(1f).focusRequester(focus).padding(vertical = 13.dp), keyboard = KeyboardOptions(imeAction = ImeAction.Search), single = true)
                if (typed.isNotEmpty()) IconAction(Icons.close, "Clear the search", {
                    typed = ""
                    focus.requestFocus()
                }) else Glyph(Icons.search, modifier = Modifier.padding(12.dp), tint = Tone.muted, size = 20.dp)
            }
        }
        Scrolling(Modifier.weight(1f)) {
            if (typed.isNotBlank() && hits.isEmpty() && settled) item { Empty(Icons.search, "Nothing found", "Try another word, or check your connection to search everything.") }
            hits.groupBy(Hit::group).forEach { (group, found) ->
                item("group:$group") { Heading(group) }
                panelItems(found.take(PER_GROUP), Hit::id) { hit -> Line(hit.title.ifEmpty { "Untitled" }, subtitle = hit.hint, leading = { Glyph(hit.icon, tint = Tone.muted) }) { navigator.open(hit.route) } }
            }
        }
    }
}

private suspend fun onThisPhone(words: List<String>): List<Hit> {
    val store = core.store
    fun matches(vararg texts: String?) = words.all { word -> texts.any { it != null && word in it.lowercase() } }
    fun notes(list: List<Note>?, group: String, icon: ImageVector, route: (Note) -> Route) = list.orEmpty().filter { matches(it.title, it.preview) }.map { Hit(it.id, it.title.ifEmpty { it.preview.lineSequence().first() }, Days.moment(it.updatedAt), icon, group, route(it)) }
    return buildList {
        (1..5).flatMap { store.cached(Resources.tasks(it))?.results.orEmpty() }.filter { matches(it.title, *it.labels.map { label -> label.name }.toTypedArray()) }.forEach { add(Hit(it.id, it.title, it.dueDate?.let { day -> Days.due(day, it.dueTime) } ?: "No date", Icons.check, "Tasks", Route.Task(it.id))) }
        addAll(notes(store.cached(Resources.pages), "Pages", Icons.page) { Route.Note(it.id) })
        addAll(notes(store.cached(Resources.quickNotes), "Quick notes", Icons.note) { Route.Note(it.id) })
        addAll(notes(store.cached(Resources.boards), "Boards", Icons.board) { Route.Board(it.id) })
        store.cached(core.act.agenda()).orEmpty().filter { it.kind == "event" && it.calendar == null && matches(it.title, it.location) }.distinctBy { it.itemId }.forEach { add(Hit(it.itemId, it.title, Days.label(Days.local(it.start).toLocalDate()), Icons.calendar, "Events", Route.Event(it.itemId))) }
        store.cached(Resources.transactions)?.expenses.orEmpty().filter { matches(it.title, it.merchant, it.category, it.note) }.forEach { add(Hit(it.id, it.title, "${Money.format(it.amountMinor, it.currency)} · ${Days.label(it.spentOn)}", Icons.wallet, "Transactions", Route.Transaction(it.id))) }
        store.cached(Resources.people).orEmpty().filter { matches(it.name, it.relationship, it.email) }.forEach { add(Hit(it.id, it.name, it.relationship.orEmpty(), Icons.person, "People", Route.Person(it.id))) }
        store.cached(Resources.bookmarks).orEmpty().filter { matches(it.title, it.url, it.siteName) }.forEach { add(Hit(it.id, it.title, it.siteName ?: it.url, Icons.bookmark, "Bookmarks", Route.Bookmarks)) }
        store.cached(Resources.recipes).orEmpty().filter { matches(it.title) }.forEach { add(Hit(it.id, it.title, "Recipe", Icons.recipe, "Recipes", Route.Recipe(it.id))) }
        store.cached(Resources.goals).orEmpty().filter { matches(it.title) }.forEach { add(Hit(it.id, it.title, it.status.sentence(), Icons.target, "Goals", Route.Goals)) }
    }
}

private fun found(hit: SearchHit): Hit? {
    val (group, icon, route) = when (hit.kind) {
        "task" -> Triple("Tasks", Icons.check, Route.Task(hit.id))
        "note" -> if (hit.quick) Triple("Quick notes", Icons.note, Route.Note(hit.id)) else Triple("Pages", Icons.page, Route.Note(hit.id))
        "board" -> Triple("Boards", Icons.board, Route.Board(hit.id))
        "event" -> Triple("Events", Icons.calendar, Route.Event(hit.id))
        "person" -> Triple("People", Icons.person, Route.Person(hit.id))
        "bookmark" -> Triple("Bookmarks", Icons.bookmark, Route.Bookmarks)
        "recipe" -> Triple("Recipes", Icons.recipe, Route.Recipe(hit.id))
        "goal" -> Triple("Goals", Icons.target, Route.Goals)
        "file" -> Triple("Files", Icons.file, Route.Files())
        "folder" -> Triple("Files", Icons.folder, Route.Files("?folderId=${hit.id}", hit.title))
        else -> return null
    }
    return Hit(hit.id, hit.title, listOfNotNull(hit.spaceName, "Archived".takeIf { hit.archived }).joinToString(" · "), icon, group, route)
}
