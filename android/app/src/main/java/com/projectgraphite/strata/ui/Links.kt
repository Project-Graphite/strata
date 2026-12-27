package com.projectgraphite.strata.ui

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.content.IntentCompat
import com.projectgraphite.strata.MainActivity
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.EntryKind
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.library.uploadFile
import kotlinx.coroutines.launch

private const val SCHEME = "strata"

fun linkIntent(context: Context, link: String): Intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("$SCHEME:$link"))

fun Navigator.follow(intent: Intent) {
    val link = intent.data
    val files = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
    val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
    when {
        intent.action == Intent.ACTION_VIEW && link?.scheme == SCHEME -> follow(link.schemeSpecificPart)
        files.isNotEmpty() -> {
            open(Route.Files())
            core.scope.launch {
                val saved = files.mapNotNull { uploadFile(core.context, it, null)?.name }
                if (saved.isNotEmpty()) core.store.say(if (saved.size == 1) "Saved ${saved.single()}" else "Saved ${saved.size} files")
            }
        }
        text.isNotBlank() -> capture(listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() && it !in text }, text.trim()).joinToString(" "), (if ("://" in text) EntryKind.Bookmark else EntryKind.Note).name)
    }
}

fun Navigator.follow(link: String): Boolean {
    val uri = Uri.parse(link)
    val parts = uri.pathSegments
    val id = parts.getOrNull(1)
    when (parts.firstOrNull()) {
        null -> show(Tab.Today)
        "capture" -> capture(uri.getQueryParameter("text").orEmpty(), uri.getQueryParameter("kind")?.let { kind -> EntryKind.entries.find { it.name.equals(kind, true) }?.name })
        "search" -> open(Route.Search)
        "inbox" -> open(Route.Inbox)
        "tasks" -> uri.getQueryParameter("task")?.let { open(Route.Task(it)) } ?: show(Tab.Plan)
        "agenda" -> show(Tab.Plan)
        "events" -> id?.let { open(Route.Event(it)) }
        "pages", "notes" -> when (id) {
            null, "drafts" -> open(Route.Pages())
            "quick-notes" -> open(Route.QuickNotes)
            else -> open(Route.Note(id))
        }
        "boards" -> if (id == null || id == "drafts") open(Route.Boards) else open(Route.Board(id))
        "journal" -> if (id == null) open(Route.Journal()) else open(Route.Note(id))
        "bookmarks" -> open(Route.Bookmarks)
        "files" -> open(Route.Files())
        "goals" -> open(Route.Goals)
        "habits" -> open(Route.Habits)
        "people" -> open(if (id == null) Route.People else Route.Person(id))
        "recipes" -> open(if (id == null || id == "plan") Route.Recipes else Route.Recipe(id))
        "spaces" -> if (id == null || id == "invitations") open(Route.Inbox) else open(Route.Space(id))
        "spending" -> when (id) {
            "transactions" -> open(Route.Transactions())
            "accounts" -> open(Route.Accounts)
            "recurring" -> open(uri.getQueryParameter("subscription")?.let(Route::Subscription) ?: Route.Recurring)
            "insights" -> open(Route.Insights)
            "net-worth" -> open(Route.Accounts)
            "budgets" -> open(Route.Budgets)
            "review" -> open(Route.Captures)
            else -> show(Tab.Money)
        }
        "settings" -> when (id) {
            "about" -> open(Route.About)
            "capture" -> open(Route.PhoneCapture)
            "notifications" -> open(Route.Notifications)
            "security" -> open(Route.Devices)
            "trash" -> open(Route.Trash)
            else -> open(Route.Settings)
        }
        else -> return false
    }
    return true
}

const val GOOGLE_RETURN = "/google/callback"
const val GOOGLE_STATE = "google_state"

fun Context.passOn(intent: Intent): Boolean {
    val returned = intent.data?.takeIf { it.path == GOOGLE_RETURN && it.getQueryParameter("state") != core.settings.text(GOOGLE_STATE) } ?: return false
    browse(returned.toString(), Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE))
    return true
}

fun Context.browse(address: String, browser: Intent? = null) {
    val url = if (address.startsWith("/")) core.settings.server + address else address
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply { selector = browser })
    } catch (_: ActivityNotFoundException) {
        core.store.say("No app on this phone opens that link")
    }
}

fun Context.map(location: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(location)}"))) }.onFailure { core.store.say("No map app on this phone") }
}

private val address = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

fun String.linked(): AnnotatedString = buildAnnotatedString {
    append(this@linked)
    address.findAll(this@linked).forEach { found ->
        val url = found.value.trimEnd('.', ',', ';', ')')
        addLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = Tone.of("blue"), textDecoration = TextDecoration.Underline))), found.range.first, found.range.first + url.length)
    }
}
