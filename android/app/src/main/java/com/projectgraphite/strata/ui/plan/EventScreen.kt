package com.projectgraphite.strata.ui.plan

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.Event
import com.projectgraphite.strata.model.Guest
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.SaveBar
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.BareField
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.DateSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.TimeSheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

private val reminders = listOf(null to "No reminder", 0 to "When it starts", 15 to "15 minutes before", 60 to "An hour before", 1440 to "A day before")

@Composable
fun EventScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val view by watch(Resources.event(id))
    var edited by remember { mutableStateOf<Event?>(null) }
    var picking by remember { mutableStateOf("") }
    val saved = view.data
    val event = edited ?: saved
    val changed = edited != null && edited != saved

    fun save() {
        val draft = edited ?: return
        if (!changed || draft.title.isBlank()) return
        core.act.saveEvent(draft.copy(title = draft.title.trim()), existing = true)
        edited = null
        core.store.say("Saved")
    }

    fun move(start: LocalDate) {
        val current = event!!
        edited = current.copy(startsOn = start.toString(), endsOn = start.plusDays(LocalDate.parse(current.endsOn).toEpochDay() - LocalDate.parse(current.startsOn).toEpochDay()).toString())
    }

    fun begin(time: LocalTime) {
        val current = event!!
        val length = if (current.startTime == null || current.endTime == null) 60 else Duration.between(LocalTime.parse(current.startTime), LocalTime.parse(current.endTime)).toMinutes().takeIf { it > 0 } ?: 60
        val end = LocalDate.parse(current.startsOn).atTime(time).plusMinutes(length)
        edited = current.copy(startTime = time.toString().take(5), endTime = end.toLocalTime().toString().take(5), endsOn = end.toLocalDate().toString())
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f)) {
            Detail("Event", actions = { if (event != null) IconAction(Icons.more, "More", { picking = "menu" }) }) {
                loaded(view) { stored ->
                    val shown = edited ?: stored
                    item("title") { BareField(shown.title, { edited = shown.copy(title = it) }, "Title", Modifier.padding(horizontal = Gutter + 4.dp, vertical = 10.dp), Type.title, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) }
                    shown.meetingUrl?.takeIf(String::isNotBlank)?.let { url -> item("join") { PrimaryButton("Join the call", { context.browse(url) }, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp), icon = Icons.video) } }
                    item("when") {
                        Panel(padding = PaddingValues(0.dp)) {
                            Divided(
                                listOfNotNull(
                                    {
                                        Row(Modifier.padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Words("All day", Type.body, Modifier.weight(1f), color = Tone.soft)
                                            Switch(shown.startTime == null, { on -> if (on) edited = shown.copy(startTime = null, endTime = null) else begin(LocalTime.of(9, 0)) }, "All day")
                                        }
                                    },
                                    { Setting("Starts", Days.label(shown.startsOn), Icons.calendar) { picking = "start" } },
                                    if (shown.startTime == null) null else ({ Setting("At", Days.clock(LocalTime.parse(shown.startTime)), Icons.clock) { picking = "startTime" } }),
                                    { Setting("Ends", Days.label(shown.endsOn), Icons.calendar) { picking = "end" } },
                                    if (shown.startTime == null) null else ({ Setting("At", shown.endTime?.let { Days.clock(LocalTime.parse(it)) }, Icons.clock) { picking = "endTime" } }),
                                    { Setting("Repeat", repeatLabel(shown.repeatRule), Icons.repeat) { picking = "repeat" } },
                                    { Setting("Reminder", reminders.find { it.first == shown.reminderMinutes }?.second ?: "${shown.reminderMinutes} minutes before", Icons.bell) { picking = "reminder" } },
                                ),
                            )
                        }
                    }
                    item("where") {
                        Heading("Place", action = "Map".takeIf { !shown.location.isNullOrBlank() }) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(shown.location)}"))) }.onFailure { core.store.say("No map app on this phone") } }
                        Panel(padding = PaddingValues(horizontal = 16.dp)) {
                            BareField(shown.location.orEmpty(), { edited = shown.copy(location = it) }, "Where it is", Modifier.padding(vertical = 14.dp))
                            BareField(shown.meetingUrl.orEmpty(), { edited = shown.copy(meetingUrl = it) }, "Link to the call", Modifier.padding(vertical = 14.dp), keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), single = true)
                        }
                    }
                    item("about") {
                        Heading("Notes")
                        Panel { BareField(shown.description, { edited = shown.copy(description = it) }, "Add notes", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) }
                    }
                    if (stored.guests.isNotEmpty()) {
                        item("guests") { Heading("Guests · ${stored.headcount.yes} yes, ${stored.headcount.maybe} maybe, ${stored.headcount.no} no") }
                        panelItems(stored.guests, Guest::id) { guest ->
                            Line(guest.name.ifEmpty { guest.email.orEmpty() }, subtitle = guest.note, leading = { Avatar(guest.name) }, trailing = { Words(guest.response?.replaceFirstChar(Char::uppercase) ?: "Waiting", Type.small, color = when (guest.response) { "yes" -> Tone.live; "no" -> Tone.danger; else -> Tone.muted }) })
                        }
                    }
                    item("invite") { TextAction("Invite guests on the web", { context.browse("/events/${core.store.resolve(id)}") }, Modifier.padding(start = Gutter - 4.dp, top = 12.dp), color = Tone.muted) }
                }
            }
        }
        SaveBar(changed, event?.title.isNullOrBlank().not(), { edited = null }, { save() })
    }

    if (event == null) return
    when (picking) {
        "menu" -> MenuSheet(
            listOf(
                MenuItem("Open on the web", Icons.open) { context.browse("/events/${core.store.resolve(id)}") },
                MenuItem("Move to trash", Icons.trash, danger = true) {
                    edited = null
                    core.act.trash(event)
                    navigator.back()
                },
            ),
            { picking = "" },
        )
        "start" -> DateSheet("Starts", Days.day(event.startsOn), { picking = "" }) { move(it) }
        "end" -> DateSheet("Ends", Days.day(event.endsOn), { picking = "" }, quick = false) { edited = event.copy(endsOn = maxOf(it, LocalDate.parse(event.startsOn)).toString()) }
        "startTime" -> TimeSheet("Starts at", event.startTime?.let(LocalTime::parse), { picking = "" }) { begin(it) }
        "endTime" -> TimeSheet("Ends at", event.endTime?.let(LocalTime::parse), { picking = "" }) { time ->
            edited = event.copy(endTime = time.toString().take(5), endsOn = if (event.endsOn == event.startsOn && time <= LocalTime.parse(event.startTime)) LocalDate.parse(event.startsOn).plusDays(1).toString() else event.endsOn)
        }
        "repeat" -> RepeatSheet(event.repeatRule, { picking = "" }) { edited = event.copy(repeatRule = it) }
        "reminder" -> ChoiceSheet("Reminder", reminders.map { (minutes, label) -> Choice(minutes, label) }, event.reminderMinutes, { picking = "" }) { edited = event.copy(reminderMinutes = it) }
    }
}
