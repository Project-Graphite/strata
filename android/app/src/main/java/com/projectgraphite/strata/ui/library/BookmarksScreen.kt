package com.projectgraphite.strata.ui.library

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.Bookmark
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.SwipeRow
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch

@Composable
fun BookmarksScreen() {
    val context = LocalContext.current
    val view by watch(Resources.bookmarks)
    var read by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Bookmark?>(null) }
    Detail("Bookmarks", { IconAction(Icons.plus, "Add a bookmark", { adding = true }) }) {
        loaded(view) { all ->
            val (done, unread) = all.partition { it.readAt != null }
            val shown = if (read) done.sortedByDescending(Bookmark::readAt) else unread
            item("filter") { Segments(listOf(false to "Read later ${unread.size}", true to "Read ${done.size}"), read, { read = it }, Modifier.padding(bottom = 12.dp)) }
            if (shown.isEmpty()) {
                item("empty") {
                    if (read) Empty(Icons.bookmark, "Nothing read yet", "Swipe a bookmark to the right once you have read it.")
                    else Empty(Icons.bookmark, if (all.isEmpty()) "No bookmarks yet" else "All read", "Share a link to Strata from any app, or add one here.", action = "Add a bookmark") { adding = true }
                }
            }
            panelItems(shown, Bookmark::id) { bookmark ->
                SwipeRow(if (read) "Read later" else "Read", { core.act.read(bookmark, !read) }, "Trash", { core.act.trash(bookmark) }) {
                    Line(
                        bookmark.title.ifEmpty { bookmark.url },
                        subtitle = "${bookmark.siteName?.takeIf(String::isNotBlank) ?: bookmark.url.substringAfter("://").removePrefix("www.").substringBefore('/')} · ${Days.moment(bookmark.readAt ?: bookmark.createdAt)}",
                        onLongClick = { chosen = bookmark },
                    ) { context.browse(bookmark.url) }
                }
            }
        }
    }
    chosen?.let { bookmark ->
        MenuSheet(
            listOf(
                MenuItem(if (bookmark.readAt == null) "Mark as read" else "Mark as unread", Icons.check) { core.act.read(bookmark, bookmark.readAt == null) },
                MenuItem("Share", Icons.link) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, bookmark.url), null)) },
                MenuItem("Move to trash", Icons.trash, danger = true) { core.act.trash(bookmark) },
            ),
            { chosen = null },
            bookmark.title,
        )
    }
    if (adding) NameSheet("Add a bookmark", "Web address", "Save", { adding = false }, keyboard = KeyboardType.Uri) { core.act.saveBookmark(if ("://" in it) it else "https://$it", "") }
}
