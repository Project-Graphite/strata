package com.projectgraphite.strata.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.DEFAULT_SERVER
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.core.Store
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.model.Device
import com.projectgraphite.strata.model.Expense
import com.projectgraphite.strata.model.Me
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Trashed
import com.projectgraphite.strata.system.TodayWidget
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.canLock
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.ConfirmSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Setting
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.launch

private val timeFormats = listOf("auto" to "Same as this phone", "12h" to "5:30 pm", "24h" to "17:30")

@Composable
fun SettingsScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val view by watch(Resources.me)
    var lockable by remember { mutableStateOf(canLock(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { lockable = canLock(context) }
    var picking by remember { mutableStateOf("") }
    val unsent by core.store.pending.collectAsStateWithLifecycle()
    val capture by core.capture.state.collectAsStateWithLifecycle()
    fun change(label: String, key: String, value: Any?, apply: (Me) -> Me) = core.store.send(label, "PATCH", "/me", fields(key to value)) { change(Resources.me, apply) }

    Detail("Settings") {
        item("update") { UpdateNotice() }
        loaded(view) { me ->
            item("me") {
                Panel(onClick = { picking = "name" }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Avatar(me.displayName, 48.dp)
                        Column(Modifier.weight(1f)) {
                            Words(me.displayName, Type.heading, lines = 1)
                            Words("@${me.handle} · ${me.email}", Type.small, Modifier.padding(top = 2.dp), lines = 1)
                        }
                        Glyph(Icons.journal, "Change your name", tint = Tone.faint, size = 18.dp)
                    }
                }
            }
            group("This phone") {
                Divided(
                    listOf(
                        { Go("Bank messages", Icons.message) { navigator.open(Route.PhoneCapture) } },
                        { Go("Notifications", Icons.bell) { navigator.open(Route.Notifications) } },
                        {
                            Line("App lock", subtitle = if (lockable) "Ask for your fingerprint, face or screen lock" else "Set a screen lock on this phone first", leading = { Glyph(Icons.lock, tint = Tone.muted, size = 20.dp) }, trailing = {
                                Switch(core.settings.locked, {
                                    core.settings.locked = it
                                    core.scope.launch { TodayWidget.refresh(context) }
                                }, "App lock", enabled = lockable || core.settings.locked)
                            })
                        },
                    ),
                )
            }
            group("Preferences") {
                Divided(
                    listOf(
                        { Setting("Currency", me.homeCurrency ?: "Not set", Icons.wallet) { picking = "currency" } },
                        { Setting("Time zone", me.timeZone.substringAfterLast('/').replace('_', ' '), Icons.location) { picking = "zone" } },
                        { Setting("Time format", timeFormats.find { it.first == me.timeFormat }?.second, Icons.clock) { picking = "clock" } },
                        { Setting("Week starts on", dayName(me.weekStart), Icons.calendar) { picking = "week" } },
                    ),
                )
            }
            group("Account") {
                Divided(
                    listOf<@Composable () -> Unit>(
                        { Go("Signed-in devices", Icons.phone) { navigator.open(Route.Devices) } },
                        { Go("Trash", Icons.trash) { navigator.open(Route.Trash) } },
                        { Go("Password, two-step sign-in and data", Icons.open) { context.browse("/settings/security") } },
                        { Go("Connected apps and calendars", Icons.open) { context.browse("/settings/apps") } },
                    ) + if (me.role == "admin") listOf<@Composable () -> Unit>({ Go("Administration", Icons.open) { context.browse("/admin") } }) else emptyList(),
                )
            }
            group("Strata") {
                Divided(
                    listOfNotNull(
                        { Go("About and updates", Icons.sparkle) { navigator.open(Route.About) } },
                        if (core.settings.server == DEFAULT_SERVER) null else ({ Line("Server", subtitle = core.settings.server.substringAfter("://"), leading = { Glyph(Icons.link, tint = Tone.muted, size = 20.dp) }) }),
                        { Line("Sign out", titleColor = Tone.danger, leading = { Glyph(Icons.signOut, tint = Tone.danger, size = 20.dp) }) { picking = "out" } },
                    ),
                )
            }
        }
    }

    val me = view.data ?: return
    when (picking) {
        "name" -> {
            var name by remember { mutableStateOf(me.displayName) }
            FormSheet("Your name", "Save", { picking = "" }, enabled = name.isNotBlank(), onSubmit = {
                change("Your name", "displayName", name.trim()) { it.copy(displayName = name.trim()) }
                picking = ""
            }) { Field(name, { name = it }, "Name") }
        }
        "currency" -> ChoiceSheet("Currency", remember { Currency.getAvailableCurrencies().sortedBy { it.currencyCode }.map { Choice(it.currencyCode, it.currencyCode, it.getDisplayName(Locale.ENGLISH)) } }, me.homeCurrency, { picking = "" }) { code -> change("Your currency", "homeCurrency", code) { it.copy(homeCurrency = code) } }
        "zone" -> ChoiceSheet("Time zone", remember { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc") && !it.startsWith("SystemV") }.sortedBy { if (it == ZoneId.systemDefault().id) "" else it }.map { Choice(it, it.substringAfterLast('/').replace('_', ' '), it.substringBefore('/')) } }, me.timeZone, { picking = "" }) { zone -> change("Your time zone", "timeZone", zone) { it.copy(timeZone = zone) } }
        "clock" -> ChoiceSheet("Clock", timeFormats.map { (value, label) -> Choice(value, label) }, me.timeFormat, { picking = "" }) { format -> change("Time format", "timeFormat", format) { it.copy(timeFormat = format) } }
        "week" -> ChoiceSheet("Week starts on", listOf(6, 0, 1).map { Choice(it, dayName(it)) }, me.weekStart, { picking = "" }) { day -> change("First day of the week", "weekStart", day) { it.copy(weekStart = day) } }
        "out" -> ConfirmSheet("Sign out?", listOfNotNull(if (unsent > 0) "$unsent change${if (unsent == 1) " has" else "s have"} not reached the server yet and will be lost." else "What this phone keeps for offline use is removed.", if (capture.connected) "Strata also stops reading bank messages on this phone${if (capture.waiting > 0) " and deletes the ${capture.waiting} not sent yet" else ""}." else null).joinToString(" "), "Sign out", { picking = "" }) { core.scope.launch { core.signOut() } }
    }
}

private fun dayName(day: Int) = DayOfWeek.of(if (day == 0) 7 else day).getDisplayName(TextStyle.FULL, Locale.ENGLISH)

private fun LazyListScope.group(title: String, content: @Composable () -> Unit) = item("group:$title") {
    Heading(title)
    Panel(padding = PaddingValues(0.dp)) { content() }
}

@Composable
private fun Go(label: String, icon: ImageVector, onClick: () -> Unit) = Line(label, leading = { Glyph(icon, tint = Tone.muted, size = 20.dp) }, trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }, onClick = onClick)

@Composable
fun DevicesScreen() {
    val view by watch(Resources.devices)
    Detail("Signed-in devices") {
        loaded(view) { devices ->
            panelItems(devices.sortedByDescending { it.current }, Device::id) { device ->
                Line(
                    device.deviceLabel.ifEmpty { "Unknown device" },
                    subtitle = if (device.current) "This phone" else "Last used ${Days.moment(device.lastUsedAt)}",
                    leading = { Glyph(Icons.phone, tint = if (device.current) Tone.live else Tone.muted) },
                    trailing = { if (!device.current) TextAction("Sign out", { core.store.send("Signing out ${device.deviceLabel}", "DELETE", "/me/sessions/${device.id}") { change(Resources.devices) { list -> list.filter { it.id != device.id } } } }, color = Tone.danger) },
                )
            }
            if (devices.size > 1) item("others") { TextAction("Sign out everywhere else", { core.store.send("Signing out other devices", "DELETE", "/me/sessions") { change(Resources.devices) { list -> list.filter { it.current } } } }, Modifier.padding(12.dp), color = Tone.danger) }
        }
    }
}

@Composable
fun TrashScreen() {
    val view by watch(Resources.trash)
    val expenses = data(Resources.trashedExpenses).orEmpty()
    var deleting by remember { mutableStateOf<Trashed?>(null) }
    Detail("Trash") {
        loaded(view) { page ->
            if (page.results.isEmpty() && expenses.isEmpty()) item { Empty(Icons.trash, "The trash is empty", "Items stay in the trash for 30 days.") }
            panelItems(page.results, Trashed::id) { entry ->
                Line(entry.title.ifEmpty { "Untitled" }, subtitle = listOfNotNull(entry.kind.sentence(), entry.trashedAt?.let { "deleted ${Days.moment(it).lowercase()}" }).joinToString(" · "), trailing = { TextAction("Restore", { core.store.send("Restoring ${entry.title}", "POST", "/items/${entry.id}/restore") { drop(entry) } }) }, onLongClick = { deleting = entry }) { deleting = entry }
            }
            if (expenses.isNotEmpty()) {
                item("money") { Heading("Transactions") }
                panelItems(expenses, Expense::id) { expense ->
                    Line(expense.title, subtitle = "${Money.format(expense.amountMinor, expense.currency)} · ${Days.label(expense.spentOn)}", trailing = {
                        TextAction("Restore", { core.store.send("Restoring ${expense.title}", "POST", "/me/expenses/restore", fields("ids" to listOf(expense.id))) { change(Resources.trashedExpenses) { list -> list.filter { it.id != expense.id } } } })
                    })
                }
            }
        }
    }
    deleting?.let { entry -> ConfirmSheet("Delete ${entry.title.ifEmpty { "this" }} for good?", "This can’t be undone.", "Delete", { deleting = null }) { core.store.send("Deleting ${entry.title}", "DELETE", "/items/${entry.id}") { drop(entry) } } }
}

private fun Store.drop(entry: Trashed) = change(Resources.trash) { page -> page.copy(results = page.results.filter { it.id != entry.id }) }
