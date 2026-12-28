package com.projectgraphite.strata.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.DriveEntry
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.createFolder
import com.projectgraphite.strata.model.rename
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.watch
import kotlinx.coroutines.launch

private const val NEARLY_FULL = .9f

private fun fileIcon(entry: DriveEntry): ImageVector = when {
    entry.kind == "folder" -> Icons.folder
    entry.mimeType?.startsWith("image/") == true -> Icons.image
    entry.mimeType?.startsWith("video/") == true -> Icons.video
    else -> Icons.file
}

@Composable
fun FilesScreen(query: String, title: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view by watch(Resources.drive(query))
    val storage = data(Resources.storage)
    val spaces = data(Resources.spaces).orEmpty().filter { !it.archived }
    val spaceId = query.substringAfter("?spaceId=", "").ifEmpty { null }
    val folderId = query.substringAfter("?folderId=", "").ifEmpty { null }
    val editable = spaceId == null || spaces.find { it.id == spaceId }?.editable == true
    var busy by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<DriveEntry?>(null) }
    var renaming by remember { mutableStateOf<DriveEntry?>(null) }
    fun open(entry: DriveEntry) {
        if (entry.kind == "folder") navigator.open(Route.Files("?folderId=${entry.id}", entry.name))
        else scope.launch {
            busy = entry.id
            openFile(context, "/files/${entry.id}", entry.name, entry.mimeType)
            busy = null
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            uris.forEach { uri ->
                busy = "upload"
                uploadFile(context, uri, spaceId, folderId)
            }
            busy = null
            core.store.refresh(Resources.drive(query))
            core.store.refresh(Resources.storage)
        }
    }
    Detail(title, { if (busy == "upload") CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), Tone.soft, 2.dp) else if (editable) IconAction(Icons.plus, "Add", { if (spaceId == null) adding = true else picker.launch(arrayOf("*/*")) }) }) {
        if (query.isEmpty() && storage != null && storage.quotaBytes > 0) item("storage") {
            val share = storage.usedBytes.toFloat() / storage.quotaBytes
            Column(Modifier.padding(horizontal = Gutter + 4.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Words("${fileSize(storage.usedBytes)} of ${fileSize(storage.quotaBytes)} used", Type.small)
                Meter(share, if (share > NEARLY_FULL) Tone.danger else Tone.soft)
            }
        }
        loaded(view) { listing ->
            if (listing.entries.isEmpty()) item("empty") {
                if (editable) Empty(Icons.folder, if (query.isEmpty()) "No files yet" else "This folder is empty", "Files up to 25 MB each.", action = "Upload a file") { picker.launch(arrayOf("*/*")) }
                else Empty(Icons.folder, "No files yet", "Files shared in this space appear here.")
            }
            panelItems(listing.entries.sortedWith(compareBy({ it.kind != "folder" }, { it.name.lowercase() })), DriveEntry::id) { entry ->
                Line(
                    entry.name,
                    subtitle = listOfNotNull(entry.sizeBytes?.takeIf { entry.kind != "folder" }?.let(::fileSize), (entry.updatedAt ?: entry.createdAt)?.let(Days::moment)).joinToString(" · "),
                    leading = { Badge(fileIcon(entry), if (entry.kind == "folder") Tone.of("blue") else Tone.soft) },
                    trailing = { if (busy == entry.id) CircularProgressIndicator(Modifier.size(18.dp), Tone.soft, 2.dp) else if (entry.kind == "folder") Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) },
                    onLongClick = { if (editable) chosen = entry },
                ) { open(entry) }
            }
        }
        if (query.isEmpty() && spaces.isNotEmpty()) {
            item("spaces") { Heading("In spaces") }
            panelItems(spaces, { it.id }) { space -> Line(space.name, leading = { Badge(Icons.spaces, Tone.of(space.color)) }, trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) }) { navigator.open(Route.Files("?spaceId=${space.id}", space.name)) } }
        }
    }
    if (adding) MenuSheet(listOf(MenuItem("Upload files", Icons.up) { picker.launch(arrayOf("*/*")) }, MenuItem("New folder", Icons.folder) { naming = true }), { adding = false })
    if (naming) NameSheet("New folder", "Name", "Create", { naming = false }) { core.act.createFolder(it, folderId, query) }
    renaming?.let { entry -> NameSheet("Rename", "Name", "Save", { renaming = null }, start = entry.name) { core.act.rename(entry, it, query) } }
    chosen?.let { entry ->
        MenuSheet(
            listOfNotNull(
                MenuItem("Open", Icons.open) { open(entry) },
                MenuItem("Rename", Icons.text) { renaming = entry }.takeIf { spaceId == null },
                MenuItem("Move to trash", Icons.trash, danger = true) {
                    if (spaceId == null) core.act.trash(entry, query)
                    else core.act.trash(entry.id, entry.name) { change(Resources.drive(query)) { listing -> listing.copy(entries = listing.entries.filter { it.id != entry.id }) } }
                },
            ),
            { chosen = null },
            entry.name,
        )
    }
}
