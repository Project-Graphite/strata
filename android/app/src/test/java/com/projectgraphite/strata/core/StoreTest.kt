package com.projectgraphite.strata.core

import java.io.IOException
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
private data class Item(val id: String, val title: String = "")

private class Sent(val method: String, val path: String, val body: String?, val etag: String?, val key: String?)

private class FakeServer : Transport {
    val sent = mutableListOf<Sent>()
    var answer: suspend (Sent) -> Reply = { Reply(200, "[]", "e1") }

    override suspend fun send(method: String, path: String, body: String?, etag: String?, key: String?): Reply = Sent(method, path, body, etag, key).let {
        sent += it
        answer(it)
    }
}

private class FakeStorage : Storage {
    val bodies = mutableMapOf<String, StoredBody>()
    val tagged = mutableMapOf<String, Set<String>>()
    val queue = mutableListOf<Operation>()
    val versions = mutableMapOf<String, Long>()
    private var next = 1L

    override fun body(path: String) = bodies[path]
    override fun saveBody(path: String, topics: Set<String>, stored: StoredBody) {
        bodies[path] = stored
        tagged[path] = topics
    }
    override fun confirmBody(path: String, fetchedAt: Long) {
        bodies[path]?.let { bodies[path] = StoredBody(it.body, it.etag, fetchedAt, false) }
    }
    override fun markStale(topic: String, itemId: String?) = bodies.keys.toList().filter { topic in tagged.getValue(it) && concerns(it, itemId) }.forEach { path -> bodies[path]!!.let { bodies[path] = StoredBody(it.body, it.etag, it.fetchedAt, true) } }
    override fun markAllStale() = tagged.values.flatten().toSet().forEach { markStale(it) }
    override fun forget(path: String) {
        bodies.remove(path)
    }
    override fun operations() = queue.toList()
    override fun addOperation(method: String, path: String, body: String?, key: String, localId: String?, label: String): Long = next++.also { queue += Operation(it, method, path, body, key, localId, label, 0) }
    override fun removeOperation(id: Long) {
        queue.removeAll { it.id == id }
    }
    override fun countAttempt(id: Long) = queue.replaceAll { if (it.id == id) Operation(it.id, it.method, it.path, it.body, it.key, it.localId, it.label, it.attempts + 1) else it }
    override fun replaceId(localId: String, realId: String) {
        queue.replaceAll { Operation(it.id, it.method, it.path.replace(localId, realId), it.body?.replace(localId, realId), it.key, it.localId, it.label, it.attempts) }
        bodies.keys.toList().forEach { path -> bodies.remove(path)!!.let { bodies[path.replace(localId, realId)] = StoredBody(it.body.replace(localId, realId), it.etag, it.fetchedAt, it.stale) } }
    }
    override fun topics() = versions.toMap()
    override fun saveTopics(versions: Map<String, Long>) = this.versions.putAll(versions)
    override fun dropUnusedSince(moment: Long) = Unit
    override fun clear() {
        bodies.clear()
        queue.clear()
        versions.clear()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StoreTest {
    private val storage = FakeStorage()
    private val server = FakeServer()
    private var now = 1_000_000L
    private val items = Resource("/items", ListSerializer(Item.serializer()), setOf("items"))

    private fun TestScope.store() = StandardTestDispatcher(testScheduler).let { Store(storage, server, this, it, { ZoneOffset.UTC }, it) { now } }

    private fun reads() = server.sent.filter { it.method == "GET" }

    private fun writes() = server.sent.filter { it.method != "GET" }

    @Test
    fun `shows what the phone kept before asking the server`() = runTest {
        storage.saveBody("/items", setOf("items"), StoredBody("""[{"id":"a","title":"Kept"}]""", "e0", now, stale = true))
        server.answer = { throw IOException() }
        val store = store()
        store.open(listOf(items))
        assertEquals(listOf(Item("a", "Kept")), store.peek(items))
        store.watch(items)
        advanceUntilIdle()
        assertEquals(View(listOf(Item("a", "Kept")), loading = false), store.view(items).value)
    }

    @Test
    fun `asks again only after the topic moved`() = runTest {
        val store = store()
        store.watch(items)
        advanceUntilIdle()
        store.refresh(items, force = false)
        assertEquals(1, reads().size)
        store.nudge("tasks")
        advanceUntilIdle()
        assertEquals(1, reads().size)
        store.nudge("items", version = 4)
        advanceUntilIdle()
        assertEquals(2, reads().size)
        assertEquals("e1", reads().last().etag)
        assertEquals(4L, storage.versions["items"])
    }

    @Test
    fun `reconciling refetches only the topics whose counters differ`() = runTest {
        val tasks = Resource("/tasks", ListSerializer(Item.serializer()), setOf("tasks"))
        storage.saveTopics(mapOf("items" to 3, "tasks" to 7))
        val store = store()
        store.watch(items)
        store.watch(tasks)
        advanceUntilIdle()
        server.sent.clear()
        store.reconcile(mapOf("items" to 3L, "tasks" to 8L))
        advanceUntilIdle()
        assertEquals(listOf("/tasks"), reads().map { it.path })
    }

    @Test
    fun `an unknown server state refetches everything on screen`() = runTest {
        val store = store()
        store.watch(items)
        advanceUntilIdle()
        store.reconcile(null)
        advanceUntilIdle()
        assertEquals(2, reads().size)
    }

    @Test
    fun `a not modified answer keeps the data`() = runTest {
        storage.saveBody("/items", setOf("items"), StoredBody("""[{"id":"a"}]""", "e0", now, stale = true))
        server.answer = { Reply(304, "", "e0") }
        val store = store()
        store.watch(items)
        advanceUntilIdle()
        assertEquals("e0", reads().single().etag)
        assertEquals(listOf(Item("a")), store.peek(items))
        assertFalse(storage.bodies.getValue("/items").stale)
    }

    @Test
    fun `a change shows at once and survives without a network`() = runTest {
        val store = store()
        var waited = 0
        store.onWaiting = { waited++ }
        store.put(items, listOf(Item("a", "Old")))
        server.answer = { throw IOException() }
        store.send("Item", "PATCH", "/items/a", fields("title" to "New")) { change(items) { list -> list.map { it.copy(title = "New") } } }
        assertEquals("New", store.peek(items)!!.single().title)
        assertEquals(1, store.pending.value)
        advanceUntilIdle()
        assertEquals("/items/a", storage.queue.single().path)
        assertEquals(1, waited)

        server.answer = { if (it.method == "GET") Reply(200, """[{"id":"a","title":"New"}]""", "e2") else Reply(200, """{"id":"a"}""", null) }
        assertTrue(store.flush())
        assertTrue(storage.queue.isEmpty())
        assertEquals(0, store.pending.value)
    }

    @Test
    fun `a retry repeats the same key and keeps the order`() = runTest {
        val store = store()
        server.answer = { throw ApiException(503, "Down", retryLater = true) }
        store.send("One", "POST", "/items", fields("title" to "One"))
        store.send("Two", "POST", "/items", fields("title" to "Two"))
        advanceUntilIdle()
        server.answer = { Reply(201, """{"id":"x"}""", null) }
        store.flush()
        val ones = writes().filter { "One" in it.body!! }
        assertEquals(1, ones.map { it.key }.toSet().size)
        assertEquals(listOf("One", "Two"), writes().takeLast(2).map { json.parseToJsonElement(it.body!!).text("title") })
    }

    @Test
    fun `later changes to a new item go to its real id`() = runTest {
        val store = store()
        val id = localId()
        server.answer = { throw IOException() }
        store.send("Item", "POST", "/items", fields("title" to "New"), localId = id)
        store.send("Item", "PATCH", "/items/$id", fields("parentId" to id))
        advanceUntilIdle()
        server.answer = { Reply(201, """{"id":"real"}""", null) }
        store.flush()
        advanceUntilIdle()
        assertEquals("/items/real", writes().last().path)
        assertEquals("""{"parentId":"real"}""", writes().last().body)
        assertEquals("real", store.resolve(id))
    }

    @Test
    fun `a refused change is dropped, said, and does not block the next one`() = runTest {
        val store = store()
        server.answer = { if (it.body != null && "Bad" in it.body) throw ApiException(400, "Too long.") else Reply(200, "{}", null) }
        val notice = CompletableDeferred<Notice>()
        backgroundScope.launch { notice.complete(store.notices.first()) }
        advanceUntilIdle()
        store.send("Bad", "POST", "/items", fields("title" to "Bad"))
        store.send("Good", "POST", "/items", fields("title" to "Good"))
        advanceUntilIdle()
        assertEquals("Bad was not saved. Too long.", notice.await().text)
        assertTrue(storage.queue.isEmpty())
        assertTrue("Good" in writes().last().body!!)
    }

    @Test
    fun `an answer that left before a change does not overwrite it`() = runTest {
        val store = store()
        val held = CompletableDeferred<Unit>()
        server.answer = {
            if (it.method == "GET" && !held.isCompleted) held.await()
            if (it.method == "GET" && writes().isEmpty()) Reply(200, """[{"id":"a","title":"Old"}]""", "e1") else Reply(200, """[{"id":"a","title":"New"}]""", "e2")
        }
        store.put(items, listOf(Item("a", "Old")))
        store.watch(items)
        testScheduler.runCurrent()
        store.send("Item", "PATCH", "/items/a", fields("title" to "New")) { change(items) { listOf(Item("a", "New")) } }
        held.complete(Unit)
        testScheduler.runCurrent()
        assertEquals("New", store.peek(items)!!.single().title)
        advanceUntilIdle()
        assertEquals("New", store.peek(items)!!.single().title)
    }

    @Test
    fun `a screen never opened before still loads while changes wait`() = runTest {
        val goals = Resource("/goals", ListSerializer(Item.serializer()), setOf("goals"))
        val store = store()
        server.answer = { throw IOException() }
        store.send("Item", "POST", "/items", fields("title" to "New"))
        store.watch(goals)
        advanceUntilIdle()
        assertFalse(store.view(goals).value.loading)
        assertTrue(store.view(goals).value.error!!.startsWith("You are offline"))

        server.answer = { if (it.method == "GET") Reply(200, """[{"id":"g"}]""", "e1") else throw ApiException(503, "Down", retryLater = true) }
        store.refresh(goals)
        assertEquals(listOf(Item("g")), store.peek(goals))
        assertTrue(storage.bodies.getValue("/goals").stale)
    }

    @Test
    fun `an answer that arrives after signing out is not kept`() = runTest {
        val store = store()
        val held = CompletableDeferred<Unit>()
        server.answer = {
            held.await()
            Reply(200, """[{"id":"a","title":"Someone else's"}]""", "e1")
        }
        store.watch(items)
        testScheduler.runCurrent()
        store.clear()
        held.complete(Unit)
        advanceUntilIdle()
        assertTrue(storage.bodies.isEmpty())
        assertNull(store.peek(items))
    }

    @Test
    fun `something deleted elsewhere is forgotten`() = runTest {
        storage.saveBody("/items", setOf("items"), StoredBody("""[{"id":"a"}]""", null, now, stale = true))
        server.answer = { throw ApiException(404, "Item not found") }
        val store = store()
        store.watch(items)
        advanceUntilIdle()
        assertNull(store.peek(items))
        assertEquals("Item not found", store.view(items).value.error)
        assertTrue(storage.bodies.isEmpty())
    }

    @Test
    fun `an answer this version cannot read leaves what is kept on screen`() = runTest {
        val goals = Resource("/goals", ListSerializer(Item.serializer()), setOf("goals"))
        storage.saveBody("/items", setOf("items"), StoredBody("""[{"id":"a"}]""", null, now, stale = true))
        server.answer = { Reply(200, """[{"id":{"value":"a"}}]""", "e1") }
        val store = store()
        store.watch(items)
        store.watch(goals)
        advanceUntilIdle()
        assertEquals(View(listOf(Item("a")), loading = false), store.view(items).value)
        assertTrue(store.view(goals).value.error!!.startsWith("This version of Strata"))
        assertFalse("/goals" in storage.bodies)
    }

    @Test
    fun `a change stays queued when the answer to it cannot be read`() = runTest {
        server.answer = { Reply(200, "<html>Sign in to this network</html>", null) }
        val store = store()
        store.send("The new item", "POST", "/items", localId = "local-1")
        advanceUntilIdle()
        assertEquals(1, store.pending.value)
        assertEquals(1, storage.queue.single().attempts)
    }

    @Test
    fun `a daily answer is stale the next day`() = runTest {
        val today = Resource("/today", ListSerializer(Item.serializer()), setOf("items"), daily = true)
        val store = store()
        store.refresh(today, force = false)
        store.refresh(today, force = false)
        assertEquals(1, reads().size)
        now += 24 * 3_600_000
        store.refresh(today, force = false)
        assertEquals(2, reads().size)
    }

    @Test
    fun `a conflict that can be mended does not lose the change`() = runTest {
        val mended = mutableListOf<String>()
        server.answer = { if (it.method == "PATCH") throw ApiException(409, "This page changed") else Reply(200, "[]", null) }
        val store = store()
        store.onConflict = { path, body -> mended += "$path $body"; true }
        store.send("The page", "PATCH", "/notes/a/document", fields("ops" to emptyList<String>()))
        advanceUntilIdle()
        assertEquals(listOf("""/notes/a/document {"ops":[]}"""), mended)
        assertEquals(1, writes().size)
        assertTrue(storage.queue.isEmpty())
        store.onConflict = { _, _ -> throw IOException() }
        store.send("The page", "PATCH", "/notes/a/document", fields("ops" to emptyList<String>()))
        advanceUntilIdle()
        assertEquals(1, storage.queue.size)
    }
}
