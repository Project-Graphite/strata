package com.projectgraphite.strata.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.model.InboxItem
import com.projectgraphite.strata.model.Page
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.today.InvitationCard
import java.io.IOException

@Composable
fun InboxScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val view by watch(Resources.inbox)
    val invitations = data(Resources.invitations).orEmpty()
    var older by remember(view.data) { mutableStateOf<List<InboxItem>>(emptyList()) }
    var page by remember(view.data) { mutableStateOf(1) }
    Detail("Inbox", actions = { if (view.data?.results?.any { !it.read } == true) TextAction("Mark all read", { core.act.readAllInbox() }) }) {
        invitations.forEach { invitation -> item("invitation:${invitation.id}") { InvitationCard(invitation) } }
        loaded(view) { first ->
            val items = (first.results + older).distinctBy(InboxItem::id)
            if (items.isEmpty() && invitations.isEmpty()) item { Empty(Icons.bell, "Nothing new", "Reminders, mentions and invitations arrive here.") }
            items.groupBy { Days.local(it.createdAt).toLocalDate() }.forEach { (day, entries) ->
                item("day:$day") { Heading(Days.label(day)) }
                panelItems(entries, InboxItem::id) { item ->
                    val (icon, color) = inboxIcon(item.kind)
                    Line(
                        item.title,
                        subtitle = listOfNotNull(item.body?.takeIf(String::isNotBlank), Days.moment(item.createdAt)).joinToString(" · "),
                        titleColor = if (item.read) Tone.soft else Tone.ink,
                        leading = { Badge(icon, color) },
                        trailing = { if (!item.read) Dot(Tone.of("blue")) },
                    ) {
                        core.act.readInbox(item)
                        item.link?.let { if (!navigator.follow(it)) context.browse(it) }
                    }
                }
            }
            if (page < first.totalPages) item("more:$page") {
                LaunchedEffect(page) {
                    try {
                        older += json.decodeFromString(Page.serializer(InboxItem.serializer()), core.api.send("GET", "/me/inbox?page=${page + 1}").body).results
                        page++
                    } catch (_: IOException) {
                        core.store.say("Older notifications need a connection")
                    } catch (error: ApiException) {
                        core.store.say(error.message!!)
                    }
                }
            }
        }
    }
}

private fun inboxIcon(kind: String): Pair<ImageVector, Color> = when (kind) {
    "task_assigned", "task_due" -> Icons.check to Tone.of("yellow")
    "event_soon", "event_response" -> Icons.calendar to Tone.of("blue")
    "comment", "watching" -> Icons.message to Tone.of("purple")
    "birthday" -> Icons.gift to Tone.of("pink")
    "subscription_due", "budget_alert", "payment_due", "capture_review" -> Icons.wallet to Tone.of("green")
    "invitation", "member_joined", "role_changed", "removed_from_space" -> Icons.spaces to Tone.of("teal")
    "journal_reminder", "weekly_review" -> Icons.journal to Tone.of("orange")
    else -> Icons.bell to Tone.soft
}
