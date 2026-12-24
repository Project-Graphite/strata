package com.projectgraphite.strata

import android.content.Context
import android.net.ConnectivityManager
import android.webkit.CookieManager
import com.projectgraphite.strata.capture.PhoneCapture
import com.projectgraphite.strata.core.Api
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Database
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Reply
import com.projectgraphite.strata.core.Settings
import com.projectgraphite.strata.core.Store
import com.projectgraphite.strata.core.Sync
import com.projectgraphite.strata.core.Vault
import com.projectgraphite.strata.model.Actions
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.mendDocument
import com.projectgraphite.strata.push.Alerts
import com.projectgraphite.strata.push.Push
import com.projectgraphite.strata.system.Jobs
import com.projectgraphite.strata.system.TodayWidget
import com.projectgraphite.strata.updates.Updates
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

enum class Session { Opening, SignedOut, SignedIn }

class Core(val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = Settings(context)
    val vault = Vault(context)
    val api = Api(vault, settings) { scope.launch { leave("Your session ended. Sign in again; anything not yet saved on the server is gone from this phone.") } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val store = Store(Database(context), api, scope, Dispatchers.IO.limitedParallelism(1), { Days.zone })
    val sync = Sync(api, store, scope, context.getSystemService(ConnectivityManager::class.java)) { Resources.offline }

    val act = Actions(store)
    val capture = PhoneCapture(context, api, settings, scope)
    val push = Push(context, api, settings, vault)
    val updates = Updates(context, api, settings)
    val visible = MutableStateFlow(false)

    private val oldApp = File(context.dataDir, "app_webview")
    private val current = MutableStateFlow(if (settings.signedIn || oldApp.exists()) Session.Opening else Session.SignedOut)
    val session: StateFlow<Session> = current.asStateFlow()

    fun begin() {
        store.onWaiting = { Jobs.send(context) }
        store.onConflict = { path, body -> mendDocument(api, path, body) }
        scope.launch {
            if (settings.signedIn) open()
            if (oldApp.exists()) {
                while (!settings.signedIn && !adoptOldSession()) delay(ADOPT_AGAIN_DELAY)
                withContext(Dispatchers.IO) { oldApp.deleteRecursively() }
            }
        }
        scope.launch {
            session.collectLatest { if (it == Session.SignedIn) follow() }
        }
        scope.launch {
            ready()
            capture.begin()
            visible.filter { it }.collect { capture.check() }
        }
        scope.launch {
            ready()
            Alerts.prepare(context)
            Jobs.keepRunning(context)
            visible.filter { it }.collect { updates.checkOften() }
        }
    }

    suspend fun ready() = session.first { it != Session.Opening }

    private suspend fun follow() = supervisorScope {
        launch {
            store.view(Resources.me).map { it.data }.filterNotNull().collect {
                Days.apply(it.timeZone, it.timeFormat, it.weekStart, context)
                capture.belongsTo(it.id)
            }
        }
        launch {
            combine(store.view(Resources.today), store.view(Resources.home)) { today, home -> today.data to home.data }.distinctUntilChanged().collectLatest {
                delay(WIDGET_DELAY)
                TodayWidget.refresh(context)
            }
        }
        launch {
            try {
                push.begin()
            } catch (_: IOException) {
                Jobs.catchUp(context)
            } catch (_: ApiException) {
                Jobs.catchUp(context)
            }
        }
    }

    suspend fun enter(reply: Reply) {
        api.startSession(reply)
        settings.signedIn = true
        open()
        sync.start()
    }

    suspend fun signOut() {
        push.end()
        capture.disconnect()
        api.endSession()
        leave(null)
    }

    private suspend fun open() {
        try {
            store.open(Resources.startup)
            store.peek(Resources.me)?.let { Days.apply(it.timeZone, it.timeFormat, it.weekStart, context) }
        } finally {
            current.value = Session.SignedIn
        }
    }

    private suspend fun leave(reason: String?) {
        if (!settings.signedIn) return
        settings.signedIn = false
        sync.stop()
        api.forgetSession()
        push.forget()
        store.clear()
        current.value = Session.SignedOut
        TodayWidget.refresh(context)
        if (reason != null) store.say(reason)
    }

    private suspend fun adoptOldSession(): Boolean {
        val cookie = withContext(Dispatchers.Main) { CookieManager.getInstance().getCookie("${settings.server}/api/v1/auth/refresh") }?.split("; ")?.firstOrNull { it.startsWith("${Api.REFRESH_COOKIE}=") }
        val settled = try {
            if (cookie != null) {
                api.adoptCookie(cookie.substringAfter('='))
                settings.signedIn = true
                open()
                sync.start()
            }
            true
        } catch (_: IOException) {
            false
        } catch (refused: ApiException) {
            !refused.retryLater
        }
        if (!settings.signedIn) current.value = Session.SignedOut
        return settled
    }

    private companion object {
        const val WIDGET_DELAY = 400L
        const val ADOPT_AGAIN_DELAY = 5_000L
    }
}
