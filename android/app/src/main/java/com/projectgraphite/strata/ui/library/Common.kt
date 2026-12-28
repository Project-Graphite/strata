package com.projectgraphite.strata.ui.library

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Node
import com.projectgraphite.strata.core.atomLabel
import com.projectgraphite.strata.core.mark
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.model.Note
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okio.buffer
import okio.source

val Note.name: String get() = title.ifEmpty { preview.lineSequence().firstOrNull(String::isNotBlank)?.take(80) ?: "Untitled" }

fun linkMark(address: String) = mark("link", "href" to address)

fun inlineLabel(node: Node): String = when (node.type) {
    "pageLink" -> node.attrs.text("pageId")?.let { id -> (core.store.peek(Resources.pages).orEmpty() + core.store.peek(Resources.boards).orEmpty()).find { it.id == id }?.name } ?: "Linked page"
    else -> atomLabel(node)
}

@Composable
fun PageMark(note: Note, size: Dp = 20.dp) = Box(Modifier.height(size), contentAlignment = Alignment.Center) {
    if (note.icon.isNullOrEmpty()) Glyph(if (note.kind == "board") Icons.board else if (note.quick) Icons.note else Icons.page, size = size, tint = Tone.muted) else Words(note.icon, Type.body, lines = 1)
}

fun fileSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "${bytes shr 10} KB"
    else -> "$bytes bytes"
}

suspend fun online(doing: String, work: suspend () -> Unit): Boolean = try {
    work()
    true
} catch (_: IOException) {
    core.store.say("$doing needs a connection. Try again when you are online.")
    false
} catch (error: ApiException) {
    core.store.say(error.message!!)
    false
}

@Composable
fun NameSheet(title: String, label: String, action: String, onClose: () -> Unit, start: String = "", required: Boolean = true, keyboard: KeyboardType = KeyboardType.Text, single: Boolean = true, onDone: (String) -> Unit) = Sheet(onClose, title) {
    var text by rememberSaveable { mutableStateOf(start) }
    val focus = remember { FocusRequester() }
    fun finish() {
        if (required && text.isBlank()) return
        onDone(text.trim())
        onClose()
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Field(
            text,
            { text = it },
            label,
            Modifier.focusRequester(focus),
            single = single,
            keyboard = KeyboardOptions(capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, keyboardType = keyboard, imeAction = if (single) ImeAction.Done else ImeAction.Default),
            actions = KeyboardActions(onDone = { finish() }),
        )
        PrimaryButton(action, { finish() }, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = !required || text.isNotBlank())
    }
}

object Pictures {
    private val held = object : LruCache<String, ImageBitmap>(24 shl 20) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun held(path: String): ImageBitmap? = held[path]

    private fun file(context: Context, path: String) = File(context.cacheDir, "pictures/${path.filter(Char::isLetterOrDigit)}")

    suspend fun keep(context: Context, path: String, content: ByteArray) = withContext(Dispatchers.IO) {
        val file = file(context, path)
        file.parentFile!!.mkdirs()
        file.writeBytes(content)
    }

    suspend fun load(context: Context, path: String, most: Int = 1_440): ImageBitmap? = held[path] ?: withContext(Dispatchers.IO) {
        val file = file(context, path)
        if (!file.exists()) fetch(path, file)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = Integer.highestOneBit((maxOf(size.outWidth, size.outHeight) / most).coerceAtLeast(1))
            },
        )?.asImageBitmap()?.also { held.put(path, it) }
    }

    suspend fun fetch(path: String, file: File) = withContext(Dispatchers.IO) {
        file.parentFile!!.mkdirs()
        val partial = File(file.path + ".part")
        core.api.download(core.store.resolved(path)).use { response -> partial.outputStream().use { response.body.byteStream().copyTo(it) } }
        partial.renameTo(file)
    }
}

@Composable
fun Picture(path: String, description: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.FillWidth) {
    val context = LocalContext.current
    var picture by remember(path) { mutableStateOf(Pictures.held(path)) }
    var failed by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        if (picture == null) picture = try { Pictures.load(context, path) } catch (_: IOException) { null } catch (_: ApiException) { null }
        failed = picture == null
    }
    val shown = picture
    if (shown != null) Image(shown, description, modifier.clip(Corner.small), contentScale = scale)
    else Box(modifier.fillMaxWidth().height(140.dp).clip(Corner.small).background(Tone.raised), contentAlignment = Alignment.Center) { if (failed) Words("This picture could not be loaded", Type.small) }
}

suspend fun openFile(context: Context, path: String, name: String, mimeType: String?) = online("Opening a file") {
    val folder = File(context.cacheDir, "opened")
    withContext(Dispatchers.IO) { folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach(File::deleteRecursively) }
    val file = File(folder, "${path.filter(Char::isLetterOrDigit)}/${name.replace('/', '_')}")
    if (!file.exists()) Pictures.fetch(path, file)
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file), mimeType ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        core.store.say("No app on this phone opens $name")
    }
}

class Uploaded(val id: String, val name: String, val content: ByteArray)

private const val LARGEST_FILE = 25L shl 20

private fun ContentResolver.pick(uri: Uri): Pair<String, ByteArray?> {
    val (name, size) = query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) to it.getLong(1) else null } ?: (null to 0L)
    val content = if (size > LARGEST_FILE) null else (openInputStream(uri) ?: throw FileNotFoundException()).source().buffer().use { source -> if (source.request(LARGEST_FILE + 1)) null else source.readByteArray() }
    return (name ?: uri.lastPathSegment ?: "File") to content
}

suspend fun uploadFile(context: Context, uri: Uri, spaceId: String?, folderId: String? = null): Uploaded? {
    val (name, content) = try {
        withContext(Dispatchers.IO) { context.contentResolver.pick(uri) }
    } catch (_: IOException) {
        null to null
    } catch (_: SecurityException) {
        null to null
    }
    if (name == null || content == null) {
        core.store.say(if (name == null) "Upload failed. Select the file again so Strata can read it." else "$name exceeds the 25 MB file limit. Choose a smaller file.")
        return null
    }
    var id: String? = null
    online("Uploading") { id = core.api.upload(if (spaceId == null) "/me/files${if (folderId == null) "" else "?folderId=$folderId"}" else "/spaces/$spaceId/files", name, content.toRequestBody("application/octet-stream".toMediaType())).read(JsonElement.serializer()).text("id") }
    return id?.let { Uploaded(it, name, content) }
}
