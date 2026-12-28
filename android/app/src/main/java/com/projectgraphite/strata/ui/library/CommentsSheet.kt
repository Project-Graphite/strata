package com.projectgraphite.strata.ui.library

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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.plain
import com.projectgraphite.strata.model.Comment
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.comment
import com.projectgraphite.strata.model.deleteComment
import com.projectgraphite.strata.model.settle
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.profile

@Composable
fun CommentsSheet(noteId: String, blockId: String?, editor: PageEditor?, onClose: () -> Unit) = Sheet(onClose, if (blockId == null) "Comments" else "Comments on this block") {
    val comments = data(Resources.noteComments(noteId)).orEmpty()
    val me = profile()
    var text by rememberSaveable { mutableStateOf("") }
    var answering by remember { mutableStateOf<Comment?>(null) }
    val quotes = editor?.rows.orEmpty().associate { it.id to it.node.content.plain() }

    @Composable
    fun Entry(comment: Comment, answer: Boolean) = Row(Modifier.fillMaxWidth().padding(start = if (answer) 64.dp else 20.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(comment.author?.displayName.orEmpty(), if (answer) 26.dp else 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Words("${comment.author?.displayName ?: "Someone"} · ${Days.moment(comment.createdAt)}", Type.small, lines = 1)
            if (!answer && blockId == null) comment.blockId?.let(quotes::get)?.takeIf(String::isNotBlank)?.let { Words("“$it”", Type.small, color = Tone.faint, lines = 2) }
            Words(comment.body, Type.body, color = if (comment.resolvedAt == null) Tone.ink else Tone.muted)
            Row {
                if (!answer) TextAction("Reply", { answering = comment }, color = Tone.muted)
                if (!answer) TextAction(if (comment.resolvedAt == null) "Resolve" else "Reopen", { core.act.settle(noteId, comment) }, color = Tone.muted)
                if (comment.author?.id == me?.id) TextAction("Delete", { core.act.deleteComment(noteId, comment) }, color = Tone.muted)
            }
        }
    }

    comments.filter { it.parentId == null && (blockId == null || it.blockId == blockId) }.sortedBy { it.resolvedAt != null }.forEach { comment ->
        Entry(comment, answer = false)
        comments.filter { it.parentId == comment.id }.forEach { Entry(it, answer = true) }
    }
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        answering?.let { comment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words("Replying to ${comment.author?.displayName ?: "a comment"}", Type.small, Modifier.weight(1f), lines = 1)
                TextAction("Cancel", { answering = null }, color = Tone.muted)
            }
        }
        Field(text, { text = it.take(2_000) }, if (answering == null) "Comment" else "Reply", placeholder = "Type @name to mention someone", single = false, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        PrimaryButton("Post", {
            core.act.comment(noteId, text.trim(), me, blockId.takeIf { answering == null }, answering?.id)
            text = ""
            answering = null
        }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
    }
}
