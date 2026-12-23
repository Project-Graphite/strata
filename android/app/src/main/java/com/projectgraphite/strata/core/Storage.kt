package com.projectgraphite.strata.core

class StoredBody(val body: String, val etag: String?, val fetchedAt: Long, val stale: Boolean)

class Operation(val id: Long, val method: String, val path: String, val body: String?, val key: String, val localId: String?, val label: String, val attempts: Int)

interface Storage {
    fun body(path: String): StoredBody?
    fun saveBody(path: String, topics: Set<String>, stored: StoredBody)
    fun confirmBody(path: String, fetchedAt: Long)
    fun markStale(topic: String, itemId: String? = null)
    fun markAllStale()
    fun forget(path: String)
    fun operations(): List<Operation>
    fun addOperation(method: String, path: String, body: String?, key: String, localId: String?, label: String): Long
    fun removeOperation(id: Long)
    fun countAttempt(id: Long)
    fun replaceId(localId: String, realId: String)
    fun topics(): Map<String, Long>
    fun saveTopics(versions: Map<String, Long>)
    fun dropUnusedSince(moment: Long)
    fun clear()
}

private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

fun concerns(path: String, itemId: String?): Boolean = itemId == null || uuid.findAll(path).map { it.value }.toList().let { it.isEmpty() || itemId in it }
