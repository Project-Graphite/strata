package com.projectgraphite.strata.core

import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement

class Resource<T>(val path: String, val serializer: KSerializer<T>, val topics: Set<String>, val daily: Boolean = false, val maxAgeMillis: Long = HALF_DAY)

data class View<out T>(val data: T? = null, val loading: Boolean = true, val error: String? = null)

class Notice(val text: String, val action: String? = null, val onAction: () -> Unit = {})

const val LOCAL_ID = "local-"
const val HALF_DAY = 43_200_000L

fun localId() = "$LOCAL_ID${UUID.randomUUID()}"

class Store(
    private val storage: Storage,
    private val transport: Transport,
    private val scope: CoroutineScope,
    private val disk: CoroutineDispatcher,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val work: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val entries = ConcurrentHashMap<String, Entry<*>>()
    private val realIds = ConcurrentHashMap<String, String>()
    private val flushing = Mutex()
    private val writes = AtomicLong()
    private val waiting = MutableStateFlow(0)
    private val told = MutableSharedFlow<Notice>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val pending: StateFlow<Int> = waiting.asStateFlow()
    val notices = told.asSharedFlow()

    var onWaiting: () -> Unit = {}
    var onConflict: suspend (path: String, body: String) -> Boolean = { _, _ -> false }

    suspend fun open(first: List<Resource<*>>) {
        waiting.value = withContext(disk) { storage.operations().size }
        first.forEach { entry(it).load() }
    }

    fun <T> view(resource: Resource<T>): StateFlow<View<T>> = entry(resource).view.asStateFlow()

    fun <T> peek(resource: Resource<T>): T? = entry(resource).view.value.data

    suspend fun <T> cached(resource: Resource<T>): T? = entry(resource).run {
        load()
        view.value.data
    }

    fun watch(resource: Resource<*>): AutoCloseable {
        val entry = entry(resource)
        entry.watchers.incrementAndGet()
        scope.launch { entry.fetch() }
        return AutoCloseable { entry.watchers.decrementAndGet() }
    }

    suspend fun refresh(resource: Resource<*>, force: Boolean = true) = entry(resource).fetch(force)

    suspend fun refreshWatched() = entries.values.filter { it.watchers.get() > 0 }.forEach { it.fetch(force = true) }

    fun <T> put(resource: Resource<T>, value: T) = entry(resource).keep(value)

    fun <T> change(resource: Resource<T>, transform: (T) -> T) {
        val entry = entry(resource)
        if (entry.loaded) entry.view.value.data?.let { entry.keep(transform(it)) } else scope.launch { entry.run { load(); view.value.data?.let { keep(transform(it)) } } }
    }

    fun resolve(id: String): String = realIds[id] ?: id

    fun say(text: String, action: String? = null, onAction: () -> Unit = {}) {
        told.tryEmit(Notice(text, action, onAction))
    }

    fun send(label: String, method: String, path: String, body: JsonElement? = null, localId: String? = null, apply: Store.() -> Unit = {}) {
        writes.incrementAndGet()
        waiting.update { it + 1 }
        apply()
        scope.launch(disk) {
            storage.addOperation(method, path, body?.toString(), UUID.randomUUID().toString(), localId, label)
            if (!flush()) onWaiting()
        }
    }

    suspend fun flush(): Boolean = flushing.withLock {
        while (true) {
            val operation = withContext(disk) { storage.operations().firstOrNull() } ?: break
            try {
                deliver(operation)
            } catch (_: IOException) {
                return false
            } catch (error: ApiException) {
                if (error.status == 401) return false
                if (error.retryLater && operation.attempts < MAX_ATTEMPTS) {
                    withContext(disk) { storage.countAttempt(operation.id) }
                    return false
                }
                say("${operation.label} was not saved. ${error.message}")
            }
            withContext(disk) { storage.removeOperation(operation.id) }
            waiting.update { (it - 1).coerceAtLeast(0) }
        }
        entries.values.filter { it.watchers.get() > 0 }.forEach { scope.launch { it.fetch() } }
        true
    }

    private suspend fun deliver(operation: Operation) {
        val path = resolved(operation.path)
        val body = operation.body?.let(::resolved)
        try {
            val reply = transport.send(operation.method, path, body, key = operation.key)
            if (operation.localId != null) adopt(operation.localId, reply)
        } catch (error: ApiException) {
            if (error.status != 409 || body == null || !onConflict(path, body)) throw error
        }
    }

    fun nudge(topic: String, itemId: String? = null, version: Long? = null) {
        scope.launch(disk) {
            storage.markStale(topic, itemId)
            if (version != null) storage.saveTopics(mapOf(topic to version))
        }
        entries.values.filter { topic in it.resource.topics && concerns(it.resource.path, itemId) }.forEach { entry ->
            entry.stale = true
            if (entry.watchers.get() > 0) {
                scope.launch {
                    delay(NUDGE_DELAY)
                    entry.fetch()
                }
            }
        }
    }

    suspend fun reconcile(state: Map<String, Long>?) {
        if (state == null) {
            withContext(disk) { storage.markAllStale() }
            entries.values.forEach { it.stale = true }
        } else {
            val known = withContext(disk) { storage.topics() }
            (state.keys + known.keys).filter { state[it] != known[it] }.forEach { nudge(it) }
            withContext(disk) { storage.saveTopics(state) }
        }
        entries.values.filter { it.watchers.get() > 0 }.forEach { scope.launch { it.fetch() } }
    }

    suspend fun clear() {
        writes.incrementAndGet()
        withContext(disk) { storage.clear() }
        entries.clear()
        realIds.clear()
        waiting.value = 0
    }

    private fun adopt(localId: String, reply: Reply) {
        val realId = json.parseToJsonElement(reply.body).run { text("id") ?: text("noteId") } ?: return
        realIds[localId] = realId
        scope.launch(disk) { storage.replaceId(localId, realId) }
    }

    fun resolved(text: String): String = if (LOCAL_ID in text) realIds.entries.fold(text) { result, (local, real) -> result.replace(local, real) } else text

    @Suppress("UNCHECKED_CAST")
    private fun <T> entry(resource: Resource<T>): Entry<T> = entries.getOrPut(resource.path) { Entry(resource) } as Entry<T>

    private inner class Entry<T>(val resource: Resource<T>) {
        val view = MutableStateFlow(View<T>())
        val watchers = AtomicInteger()
        private val loading = Mutex()
        private val fetching = Mutex()
        private var etag: String? = null
        private var fetchedAt = 0L

        @Volatile
        var loaded = false

        @Volatile
        var stale = true

        suspend fun load(): Unit = loading.withLock {
            if (loaded) return
            withContext(disk) { storage.body(resource.path) }?.let { stored ->
                withContext(work) { runCatching { json.decodeFromString(resource.serializer, stored.body) }.getOrNull() }?.let { data ->
                    if (view.value.data == null) view.value = View(data, loading = false)
                    etag = stored.etag
                    fetchedAt = stored.fetchedAt
                    stale = stored.stale
                }
            }
            loaded = true
        }

        suspend fun fetch(force: Boolean = false): Unit = fetching.withLock {
            load()
            if (!force && fresh() || waiting.value > 0 && view.value.data != null) return
            val path = resolved(resource.path)
            if (LOCAL_ID in path) return
            if (view.value.data == null) view.update { it.copy(loading = true, error = null) }
            val before = writes.get()
            stale = waiting.value > 0
            try {
                val reply = transport.send("GET", path, etag = etag)
                val data = if (reply.status == 304) null else withContext(work) { json.decodeFromString(resource.serializer, reply.body) }
                if (writes.get() != before) {
                    stale = true
                    return
                }
                fetchedAt = clock()
                if (data == null) {
                    view.update { it.copy(loading = false, error = null) }
                    withContext(disk) { storage.confirmBody(resource.path, fetchedAt) }
                } else {
                    etag = reply.etag
                    view.value = View(data, loading = false)
                    withContext(disk) { storage.saveBody(resource.path, resource.topics, StoredBody(reply.body, etag, fetchedAt, stale)) }
                }
            } catch (_: IOException) {
                stale = true
                view.update { it.copy(loading = false, error = "You are offline, and this has not been opened on this phone yet.".takeIf { _ -> it.data == null }) }
            } catch (error: ApiException) {
                stale = true
                if (error.status == 404 || error.status == 403) {
                    view.value = View(loading = false, error = error.message)
                    withContext(disk) { storage.forget(resource.path) }
                } else {
                    view.update { it.copy(loading = false, error = error.message.takeIf { _ -> it.data == null }) }
                }
            }
        }

        fun keep(value: T) {
            loaded = true
            etag = null
            stale = true
            view.value = View(value, loading = false)
            scope.launch(disk) { storage.saveBody(resource.path, resource.topics, StoredBody(json.encodeToString(resource.serializer, value), null, fetchedAt, stale = true)) }
        }

        private fun fresh() = !stale && clock() - fetchedAt < resource.maxAgeMillis && (!resource.daily || day(fetchedAt) == day(clock()))

        private fun day(moment: Long) = Instant.ofEpochMilli(moment).atZone(zone()).toLocalDate()
    }

    private companion object {
        const val MAX_ATTEMPTS = 8
        const val NUDGE_DELAY = 120L
    }
}
