package com.projectgraphite.strata.ui.library

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.model.Contact
import com.projectgraphite.strata.model.GiftIdea
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.saveGifts
import com.projectgraphite.strata.model.savePerson
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.CheckCircle
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.Choosable
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.SearchBox
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

private const val SOON = 45
private const val WORTH_FILTERING = 8

private fun monthName(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH)

private fun Contact.birthdayIn(): Long? = nextBirthday?.let { ChronoUnit.DAYS.between(Days.today(), Days.day(it)) }

private fun Contact.birthdayText(): String? = birthdayIn()?.let { away ->
    "${birthdayDay ?: ""} ${birthdayMonth?.let(::monthName).orEmpty()}${turning?.let { ", turns $it" }.orEmpty()}${when (away) { 0L -> ", today"; 1L -> ", tomorrow"; else -> ", in $away days" }}".trim()
}

private fun Context.reach(address: String) = try {
    startActivity(Intent(if (address.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_SENDTO, Uri.parse(address)))
} catch (_: ActivityNotFoundException) {
    core.store.say("No app on this phone can do that")
}

@Composable
fun PeopleScreen() {
    val navigator = LocalNavigator.current
    val view by watch(Resources.people)
    var filter by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    Detail("People", { IconAction(Icons.plus, "Add a person", { adding = true }) }) {
        loaded(view) { people ->
            if (people.isEmpty()) item("empty") { Empty(Icons.people, "Nobody here yet", "Keep birthdays, phone numbers and gift ideas for the people you care about.", action = "Add a person") { adding = true } }
            if (people.size > WORTH_FILTERING) item("filter") { SearchBox(filter, { filter = it }, "Find a person", Modifier.padding(horizontal = Gutter).padding(bottom = 4.dp)) }
            val soon = people.filter { (it.birthdayIn() ?: Long.MAX_VALUE) <= SOON }.sortedBy { it.nextBirthday }
            if (filter.isBlank() && soon.isNotEmpty()) {
                item("soon-heading") { Heading("Birthdays coming up") }
                panelItems(soon, { "soon-${it.id}" }) { person ->
                    Line(person.name, subtitle = person.birthdayText(), leading = { Avatar(person.name, 38.dp, if (person.birthdayIn() == 0L) Tone.of("pink").copy(alpha = .4f) else Tone.line) }, subtitleColor = if (person.birthdayIn()!! <= 7) Tone.of("pink") else Tone.muted) { navigator.open(Route.Person(person.id)) }
                }
                item("all-heading") { Heading("Everyone") }
            }
            panelItems(people.filter { it.name.contains(filter.trim(), ignoreCase = true) }.sortedBy { it.name.lowercase() }, Contact::id) { person ->
                Line(person.name, subtitle = person.relationship, leading = { Avatar(person.name, 38.dp) }) { navigator.open(Route.Person(person.id)) }
            }
        }
    }
    if (adding) PersonForm(Contact(localId(), "")) { adding = false }
}

@Composable
fun PersonScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val view by watch(Resources.people)
    val person = view.data?.find { it.id == id || it.id == core.store.resolve(id) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var gifting by remember { mutableStateOf(false) }
    Detail("", { if (person != null) IconAction(Icons.more, "More", { menu = true }) }) {
        if (person == null) {
            if (view.data == null) loaded(view) {} else item("gone") { Empty(Icons.person, "This person is not here", "They may be in the trash.") }
            return@Detail
        }
        item("head") {
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Avatar(person.name, 76.dp)
                Words(person.name, Type.title, Modifier.padding(top = 8.dp))
                if (!person.relationship.isNullOrBlank()) Words(person.relationship, Type.small)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    person.phone?.takeIf(String::isNotBlank)?.let { phone ->
                        QuietButton("Call", { context.reach("tel:${Uri.encode(phone)}") }, icon = Icons.phone)
                        QuietButton("Message", { context.reach("smsto:${Uri.encode(phone)}") }, icon = Icons.message)
                    }
                    person.email?.takeIf(String::isNotBlank)?.let { email -> QuietButton("Email", { context.reach("mailto:${Uri.encode(email)}") }, icon = Icons.open) }
                }
            }
        }
        item("facts") {
            Column(Modifier.padding(horizontal = Gutter).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                person.birthdayText()?.let { text ->
                    Panel {
                        Words("Birthday", Type.label)
                        Words(text, Type.body, Modifier.padding(top = 4.dp))
                    }
                }
                if (person.notes.isNotBlank()) {
                    Panel {
                        Words("Notes", Type.label)
                        Words(person.notes, Type.body, Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        item("gifts-heading") { Heading("Gift ideas", action = "Add") { gifting = true } }
        if (person.giftIdeas.isEmpty()) item("no-gifts") { Words("Nothing yet. Note it down when they mention something they like.", Type.small, Modifier.padding(horizontal = Gutter + 4.dp)) }
        panelItems(person.giftIdeas.sortedBy(GiftIdea::done), GiftIdea::id) { idea ->
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckCircle(idea.done, "Mark ${idea.text} as ${if (idea.done) "not given" else "given"}", { core.act.saveGifts(person, person.giftIdeas.map { if (it.id == idea.id) it.copy(done = !it.done) else it }) })
                Words(idea.text, if (idea.done) Type.body.copy(textDecoration = TextDecoration.LineThrough) else Type.body, Modifier.weight(1f).padding(vertical = 10.dp), color = if (idea.done) Tone.muted else Tone.ink)
                IconAction(Icons.close, "Remove ${idea.text}", { core.act.saveGifts(person, person.giftIdeas - idea) }, tint = Tone.muted)
            }
        }
    }
    if (person == null) return
    if (menu) {
        MenuSheet(
            listOf(
                MenuItem("Edit", Icons.text) { editing = true },
                MenuItem("Move to the trash", Icons.trash, danger = true) {
                    core.act.trash(person)
                    navigator.back()
                },
            ),
            { menu = false },
        )
    }
    if (gifting) NameSheet("Gift idea", "Idea", "Save", { gifting = false }) { core.act.saveGifts(person, person.giftIdeas + GiftIdea(UUID.randomUUID().toString(), it.take(200))) }
    if (editing) PersonForm(person) { editing = false }
}

@Composable
private fun PersonForm(person: Contact, onClose: () -> Unit) {
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    var name by rememberSaveable { mutableStateOf(person.name) }
    var relationship by rememberSaveable { mutableStateOf(person.relationship.orEmpty()) }
    var month by rememberSaveable { mutableStateOf(person.birthdayMonth) }
    var day by rememberSaveable { mutableStateOf(person.birthdayDay) }
    var year by rememberSaveable { mutableStateOf(person.birthYear?.toString().orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(person.phone.orEmpty()) }
    var email by rememberSaveable { mutableStateOf(person.email.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(person.notes) }
    var picking by remember { mutableStateOf("") }
    val isNew = person.name.isEmpty()
    val born = year.toIntOrNull()
    FormSheet(if (isNew) "Add a person" else "Edit person", "Save", onClose, name.isNotBlank() && (year.isEmpty() || born != null && born in 1_900..Days.today().year) && (email.isBlank() || Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()), onSubmit = {
        val known = month != null && day != null
        val next = if (known) (0..8).map { Days.today().year + it }.firstNotNullOf { at -> YearMonth.of(at, month!!).takeIf { it.isValidDay(day!!) || month == 2 }?.let { it.atDay(minOf(day!!, it.lengthOfMonth())) }?.takeIf { it >= Days.today() } } else null
        core.act.savePerson(
            person.copy(
                name = name.trim(),
                relationship = relationship.trim().ifEmpty { null },
                birthdayMonth = month.takeIf { known },
                birthdayDay = day.takeIf { known },
                birthYear = born.takeIf { known },
                nextBirthday = next?.toString(),
                turning = if (next != null && born != null) next.year - born else null,
                phone = phone.trim().ifEmpty { null },
                email = email.trim().ifEmpty { null },
                notes = notes.trim(),
            ),
            isNew,
        )
        onClose()
    }) {
        Field(name, { name = it.take(200) }, "Name", keyboard = words)
        Field(relationship, { relationship = it.take(60) }, "Relationship", placeholder = "Sister, friend, colleague", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Choosable("Birthday", day?.toString() ?: "Day", { picking = "day" }, Modifier.weight(.8f))
            Choosable("Month", month?.let(::monthName) ?: "Month", { picking = "month" }, Modifier.weight(1.3f))
            Field(year, { year = it.filter(Char::isDigit).take(4) }, "Year", Modifier.weight(1f), placeholder = "Optional", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Field(phone, { phone = it.take(40) }, "Phone", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Field(email, { email = it.take(200) }, "Email", keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))
        Field(notes, { notes = it.take(5_000) }, "Notes", single = false, minLines = 2, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
    when (picking) {
        "day" -> ChoiceSheet("Day", listOf(Choice<Int?>(null, "No birthday")) + (1..(month?.let { Month.of(it).maxLength() } ?: 31)).map { Choice(it, it.toString()) }, day, { picking = "" }) { day = it }
        "month" -> ChoiceSheet("Month", (1..12).map { Choice(it, monthName(it)) }, month, { picking = "" }) { picked ->
            month = picked
            day = day?.coerceAtMost(Month.of(picked).maxLength())
        }
    }
}
