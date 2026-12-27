package com.projectgraphite.strata.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.ui.design.Icons
import kotlinx.serialization.Serializable

enum class Tab(val label: String, val icon: ImageVector) { Today("Today", Icons.today), Plan("Plan", Icons.plan), Money("Spending", Icons.wallet), Library("Library", Icons.library) }

@Serializable
sealed interface Route {
    @Serializable data class Task(val id: String) : Route
    @Serializable data class Event(val id: String) : Route
    @Serializable data class CalendarEvent(val entry: AgendaEntry) : Route
    @Serializable data class Transaction(val id: String) : Route
    @Serializable data class Transactions(val query: String = "", val title: String = "Transactions") : Route
    @Serializable data class Account(val id: String) : Route
    @Serializable data object Accounts : Route
    @Serializable data object Recurring : Route
    @Serializable data class Subscription(val id: String) : Route
    @Serializable data object Insights : Route
    @Serializable data object Wealth : Route
    @Serializable data object Budgets : Route
    @Serializable data object Captures : Route
    @Serializable data object PhoneCapture : Route
    @Serializable data class Note(val id: String) : Route
    @Serializable data class Board(val id: String) : Route
    @Serializable data class Pages(val parentId: String? = null, val title: String = "Pages") : Route
    @Serializable data object QuickNotes : Route
    @Serializable data object Boards : Route
    @Serializable data object Bookmarks : Route
    @Serializable data class Files(val query: String = "", val title: String = "Files") : Route
    @Serializable data class Journal(val day: String? = null) : Route
    @Serializable data object Goals : Route
    @Serializable data object Habits : Route
    @Serializable data object People : Route
    @Serializable data class Person(val id: String) : Route
    @Serializable data object Recipes : Route
    @Serializable data class Recipe(val id: String) : Route
    @Serializable data class Space(val id: String) : Route
    @Serializable data object Inbox : Route
    @Serializable data object Search : Route
    @Serializable data object Settings : Route
    @Serializable data object Notifications : Route
    @Serializable data object Devices : Route
    @Serializable data object Trash : Route
    @Serializable data object About : Route
}

@Serializable
data class Place(val tab: Tab = Tab.Today, val stack: List<Route> = emptyList())

@Serializable
data class CaptureDraft(val text: String = "", val kind: String? = null, val day: String? = null, val spaceId: String? = null)

class Navigator(start: Place = Place()) {
    var place by mutableStateOf(start)
        private set
    var draft by mutableStateOf<CaptureDraft?>(null)

    val behind: Place get() = place.copy(stack = place.stack.dropLast(1))

    fun open(route: Route) {
        if (place.stack.lastOrNull() != route) place = place.copy(stack = place.stack + route)
    }

    fun replace(route: Route) {
        place = place.copy(stack = place.stack.dropLast(1) + route)
    }

    fun show(tab: Tab) {
        place = Place(tab)
    }

    fun back(): Boolean {
        if (place.stack.isEmpty()) return false
        place = behind
        return true
    }

    fun capture(text: String = "", kind: String? = null, day: String? = null, spaceId: String? = null) {
        draft = CaptureDraft(text, kind, day, spaceId)
    }

    companion object {
        val Saver = Saver<Navigator, String>(save = { json.encodeToString(Place.serializer(), it.place) }, restore = { Navigator(json.decodeFromString(Place.serializer(), it)) })
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
