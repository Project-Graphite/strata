package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.createPage
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.RootHeader
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.Scrolling
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.sentence

private const val RECENT = 12
private const val BIRTHDAY_SOON = 30L

@Composable
fun LibraryScreen() {
    val navigator = LocalNavigator.current
    val pages = data(Resources.pages)
    val boards = data(Resources.boards)
    val spaces = data(Resources.spaces).orEmpty()
    val recent = (pages.orEmpty() + boards.orEmpty()).filter { !it.template }.sortedWith(compareByDescending<Note> { it.pinnedAt != null }.thenByDescending(Note::updatedAt)).take(RECENT)
    Column {
        RootHeader("Library")
        Scrolling(root = true) {
            item("recent-heading") { Heading("Recent pages", action = "New page") { navigator.open(Route.Note(core.act.createPage())) } }
            if (recent.isNotEmpty()) item("recent") {
                LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(recent, Note::id) { RecentPage(it, Modifier.animateItem()) } }
            }
            item("places") { Places(pages?.count { !it.template }, boards?.size) }
            if (spaces.isNotEmpty()) {
                item("spaces-heading") { Heading("Spaces") }
                panelItems(spaces.sortedBy { it.archived }, { it.id }) { space ->
                    Line(
                        space.name,
                        subtitle = if (space.archived) "Archived" else space.role.sentence(),
                        leading = { Badge(Icons.spaces, Tone.of(space.color)) },
                        trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) },
                        titleColor = if (space.archived) Tone.muted else Tone.ink,
                    ) { navigator.open(Route.Space(space.id)) }
                }
            }
        }
    }
}

@Composable
private fun RecentPage(note: Note, modifier: Modifier) {
    val navigator = LocalNavigator.current
    Column(
        modifier.width(138.dp).height(116.dp).clip(Corner.card).background(Tone.surface).clickable { navigator.open(if (note.kind == "board") Route.Board(note.id) else Route.Note(note.id)) }.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PageMark(note)
            if (note.pinnedAt != null) Glyph(Icons.pin, "Pinned", tint = Tone.muted, size = 14.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Words(note.name, Type.label.copy(fontSize = Type.small.fontSize), color = Tone.ink, lines = 2)
            Words(Days.moment(note.updatedAt), Type.tiny, lines = 1)
        }
    }
}

@Composable
private fun Places(pages: Int?, boards: Int?) {
    val today = Days.today()
    val quick = data(Resources.quickNotes)?.size
    val unread = data(Resources.bookmarks)?.count { it.readAt == null }
    val habits = data(Resources.habits)
    val goals = data(Resources.goals)?.size
    val recipes = data(Resources.recipes)?.size
    val mood = data(Resources.journal)?.days?.find { it.day == today.toString() }?.mood
    val people = data(Resources.people)
    val birthday = people?.filter { it.nextBirthday != null && Days.day(it.nextBirthday) <= today.plusDays(BIRTHDAY_SOON) }?.minByOrNull { it.nextBirthday!! }
    val space = data(Resources.storage)?.usedBytes
    fun count(number: Int?, one: String, none: String) = when (number) {
        null -> null
        0 -> none
        1 -> "1 $one"
        else -> "$number ${one}s"
    }
    listOf(
        Place("Pages", Icons.page, "blue", count(pages, "page", "None yet"), Route.Pages()),
        Place("Quick notes", Icons.note, "yellow", count(quick, "note", "None yet"), Route.QuickNotes),
        Place("Journal", Icons.journal, "purple", if (mood == null) "How is today?" else "${moods[mood - 1]} today", Route.Journal()),
        Place("Boards", Icons.board, "teal", count(boards, "board", "None yet"), Route.Boards),
        Place("Bookmarks", Icons.bookmark, "red", if (unread == 0) "All read" else unread?.let { "$it to read later" }, Route.Bookmarks),
        Place("Files", Icons.folder, "brown", space?.let { if (it == 0L) "Empty" else "${fileSize(it)} used" }, Route.Files()),
        Place("Goals", Icons.target, "orange", count(goals, "goal", "None yet"), Route.Goals),
        Place("Habits", Icons.habit, "green", habits?.let { all -> if (all.isEmpty()) "None yet" else "${all.count { it.checkedToday }} of ${all.size} today" }, Route.Habits),
        Place("People", Icons.people, "pink", birthday?.let { "${it.name.substringBefore(' ')}, ${Days.label(it.nextBirthday!!)}" } ?: people?.size?.let { if (it == 0) "None yet" else if (it == 1) "1 person" else "$it people" }, Route.People),
        Place("Recipes", Icons.recipe, "gray", count(recipes, "recipe", "None yet"), Route.Recipes),
    ).chunked(2).let { rows ->
        Column(Modifier.padding(start = Gutter, end = Gutter, top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { PlaceTile(it, Modifier.weight(1f)) } } }
        }
    }
}

private class Place(val name: String, val icon: ImageVector, val color: String, val fact: String?, val route: Route)

@Composable
private fun PlaceTile(place: Place, modifier: Modifier) {
    val navigator = LocalNavigator.current
    Row(
        modifier.clip(Corner.field).background(Tone.surface).clickable { navigator.open(place.route) }.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(place.icon, tint = if (place.color == "gray") Tone.soft else Tone.of(place.color), size = 22.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Words(place.name, Type.strong, lines = 1)
            Words(place.fact ?: " ", Type.small, lines = 1)
        }
    }
}
