package com.projectgraphite.strata.core

import android.net.Uri
import android.os.Build
import android.util.Base64
import com.projectgraphite.strata.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

const val DEFAULT_SERVER = BuildConfig.SERVER

class ApiException(val status: Int, message: String, val retryLater: Boolean = false) : Exception(message)

class Reply(val status: Int, val body: String, val etag: String?) {
    fun <T> read(serializer: KSerializer<T>): T = try {
        json.decodeFromString(serializer, body)
    } catch (_: SerializationException) {
        throw ApiException(status, "This version of Strata cannot read the server's answer. Update the app and try again.", retryLater = true)
    }
}

@Serializable
private class Granted(val accessToken: String)

interface Transport {
    suspend fun send(method: String, path: String, body: String? = null, etag: String? = null, key: String? = null): Reply
}

class Api(private val vault: Vault, private val settings: Settings, private val onSessionEnded: () -> Unit) : Transport {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val refreshing = Mutex()

    @Volatile
    private var access: Access? = null

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 12 })
            .cookieJar(Cookies())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build()) }
            .build()
    }

    override suspend fun send(method: String, path: String, body: String?, etag: String?, key: String?): Reply = withContext(Dispatchers.IO) {
        authorised { token ->
            request(path).method(method, (body ?: "".takeIf { method in bodyMethods })?.toRequestBody(jsonType))
                .header("Authorization", "Bearer $token")
                .apply { if (etag != null) header("If-None-Match", etag) }
                .apply { if (key != null) header("Idempotency-Key", key) }
                .build()
        }.use { it.reply() }
    }

    suspend fun upload(path: String, name: String, body: RequestBody): Reply = withContext(Dispatchers.IO) {
        authorised { token -> request(path).post(body).header("X-File-Name", Uri.encode(name)).header("Authorization", "Bearer $token").build() }.use { it.reply() }
    }

    suspend fun download(path: String): Response = withContext(Dispatchers.IO) {
        authorised { token -> request(path).header("Authorization", "Bearer $token").build() }.also { response -> if (!response.isSuccessful) response.use { it.reply() } }
    }

    suspend fun public(method: String, path: String, body: JsonElement? = null): Reply = client.newCall(
        request(path)
            .method(method, (body?.toString() ?: "".takeIf { method in bodyMethods })?.toRequestBody(jsonType))
            .header("Origin", settings.server)
            .build(),
    ).reply()

    fun events(path: String): Flow<String> = flow {
        val streaming = client.newBuilder().readTimeout(70, TimeUnit.SECONDS).build()
        authorised(streaming) { token -> request(path).header("Authorization", "Bearer $token").header("Accept", "text/event-stream").build() }.use { response ->
            if (!response.isSuccessful) response.reply()
            val source = response.body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("data: ")) emit(line.removePrefix("data: "))
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun startSession(reply: Reply) = withContext(Dispatchers.IO) {
        keep(reply.read(Granted.serializer()).accessToken)
    }

    suspend fun adoptCookie(value: String) = withContext(Dispatchers.IO) {
        vault[COOKIES] = "$REFRESH_COOKIE=$value; path=$AUTH_PATH"
        refresh(null)
    }

    suspend fun endSession() {
        runCatching { public("POST", "/auth/logout") }
        forgetSession()
    }

    fun forgetSession() {
        access = null
        vault[ACCESS] = null
        vault[COOKIES] = null
    }

    private suspend fun authorised(client: OkHttpClient = this.client, build: (String) -> Request): Response {
        val token = token()
        val response = client.newCall(build(token)).await()
        if (response.code != 401) return response
        response.close()
        return client.newCall(build(refresh(token))).await()
    }

    private suspend fun token(): String {
        val held = access ?: vault[ACCESS]?.let(::Access)?.also { access = it }
        return if (held != null && held.expiresAt > System.currentTimeMillis() + 20_000) held.token else refresh(held?.token)
    }

    private suspend fun refresh(rejected: String?): String = refreshing.withLock {
        access?.token?.takeIf { it != rejected && access!!.expiresAt > System.currentTimeMillis() }?.let { return it }
        val reply = try {
            public("POST", "/auth/refresh")
        } catch (error: ApiException) {
            if (error.status == 401) onSessionEnded()
            throw error
        }
        keep(reply.read(Granted.serializer()).accessToken)
    }

    private fun keep(token: String): String {
        access = Access(token)
        vault[ACCESS] = token
        return token
    }

    private fun request(path: String) = Request.Builder().url("${settings.server}/api/v1$path")

    private inner class Cookies : CookieJar {
        override fun loadForRequest(url: HttpUrl): List<Cookie> = if (url.encodedPath.startsWith(AUTH_PATH)) saved(url) else emptyList()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (!url.encodedPath.startsWith(AUTH_PATH) || cookies.isEmpty()) return
            val names = cookies.map { it.name }
            vault[COOKIES] = (saved(url).filter { it.name !in names } + cookies).filter { it.expiresAt > System.currentTimeMillis() }.joinToString("\n")
        }

        private fun saved(url: HttpUrl) = vault[COOKIES]?.lines()?.mapNotNull { Cookie.parse(url, it) }.orEmpty()
    }

    private class Access(val token: String) {
        val expiresAt: Long = (json.parseToJsonElement(Base64.decode(token.split('.')[1], Base64.URL_SAFE).decodeToString()) as JsonObject).getValue("exp").jsonPrimitive.long * 1_000
    }

    companion object {
        const val REFRESH_COOKIE = "strata_refresh"
        private const val AUTH_PATH = "/api/v1/auth"
        private const val ACCESS = "access"
        private const val COOKIES = "cookies"
        private val bodyMethods = setOf("POST", "PUT", "PATCH")
        val userAgent = "Strata/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE}; ${if (Build.MODEL.startsWith(Build.MANUFACTURER, true)) Build.MODEL else "${Build.MANUFACTURER.replaceFirstChar(Char::uppercase)} ${Build.MODEL}"})"

        fun serverAddress(typed: String): String? = runCatching {
            val url = (if ("://" in typed) typed.trim() else "https://${typed.trim()}").toHttpUrl()
            "${url.scheme}://${url.host}${if (url.port == HttpUrl.defaultPort(url.scheme)) "" else ":${url.port}"}"
        }.getOrNull()
    }
}

fun Response.reply(): Reply {
    val text = body.string()
    if (isSuccessful || code == 304) return Reply(code, text, header("ETag"))
    val message = runCatching {
        when (val message = (json.parseToJsonElement(text) as JsonObject)["message"]) {
            is JsonArray -> message.joinToString(" ") { it.jsonPrimitive.content }
            else -> message?.jsonPrimitive?.contentOrNull
        }
    }.getOrNull()
    throw ApiException(code, message ?: if (code >= 500) "Strata is having trouble. Try again in a moment." else "Request failed (error $code). Try again.", code >= 500 || code == 408 || header("Retry-After") != null)
}

suspend fun Call.reply(): Reply = withContext(Dispatchers.IO) { await().use { it.reply() } }

suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting: CancellableContinuation<Response> ->
    waiting.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (waiting.isActive) waiting.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, unused, _ -> unused.close() }
    })
}
