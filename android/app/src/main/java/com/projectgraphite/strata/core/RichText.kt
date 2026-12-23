package com.projectgraphite.strata.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

object RichText {
    fun of(text: String): JsonObject? = if (text.isBlank()) null else fields("type" to "doc", "content" to text.trimEnd().lines().map { line -> if (line.isEmpty()) fields("type" to "paragraph") else fields("type" to "paragraph", "content" to listOf(fields("type" to "text", "text" to line))) })

    fun plain(node: JsonObject?): String = node.children().joinToString("\n", transform = ::line).trimEnd()

    fun isPlain(node: JsonObject?): Boolean = node.children().all { block -> block.text("type") == "paragraph" && block.children().all { it.text("type") in setOf("text", "hardBreak") && "marks" !in it } }

    private fun line(block: JsonObject): String = when (block.text("type")) {
        "text" -> block.text("text").orEmpty()
        "hardBreak" -> "\n"
        "mention" -> "@${(block["attrs"] as? JsonObject)?.text("label").orEmpty()}"
        "paragraph", "heading", "codeBlock" -> block.children().joinToString("", transform = ::line)
        "listItem" -> "• ${block.children().joinToString("\n", transform = ::line)}"
        "taskItem" -> "${if ((block["attrs"] as? JsonObject)?.text("checked") == "true") "☑" else "☐"} ${block.children().joinToString("\n", transform = ::line)}"
        else -> block.children().joinToString("\n", transform = ::line)
    }

    private fun JsonObject?.children(): List<JsonObject> = (this?.get("content") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
}
