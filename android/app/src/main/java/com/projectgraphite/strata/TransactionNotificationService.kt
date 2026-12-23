package com.projectgraphite.strata

import android.app.Notification
import android.os.Bundle
import android.os.SystemClock
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.projectgraphite.strata.capture.FinanceApps
import com.projectgraphite.strata.capture.RecentMessages
import com.projectgraphite.strata.capture.capturePayload
import java.lang.ref.WeakReference
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class TransactionNotificationService : NotificationListenerService() {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val recent = RecentMessages()

    @Volatile
    private var textApp: String? = null

    @Volatile
    private var textAppCheckedAt = 0L

    override fun onListenerConnected() {
        listening = WeakReference(this)
        executor.execute {
            val since = core.capture.page.seenUntil
            activeNotifications.orEmpty().filter { it.postTime > since && mayCapture(it.packageName) }.forEach(::capture)
        }
    }

    override fun onListenerDisconnected() {
        if (listening.get() == this) listening.clear()
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    override fun onNotificationPosted(posted: StatusBarNotification) {
        if (mayCapture(posted.packageName)) executor.execute { capture(posted) }
    }

    private fun mayCapture(packageName: String) = FinanceApps.find(packageName) != null || isTextApp(packageName)

    private fun isTextApp(packageName: String): Boolean {
        if (packageName in textApps) return true
        val now = SystemClock.elapsedRealtime()
        if (textAppCheckedAt == 0L || now - textAppCheckedAt > TEXT_APP_CHECK_MILLIS) {
            textApp = Telephony.Sms.getDefaultSmsPackage(this)
            textAppCheckedAt = now
        }
        return packageName == textApp
    }

    private fun capture(posted: StatusBarNotification): Boolean {
        val notification = posted.notification
        val book = core.capture.page
        if (posted.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 || !book.connected) return false
        val extras = notification.extras
        val title = extras.words(Notification.EXTRA_CONVERSATION_TITLE) ?: extras.words(Notification.EXTRA_TITLE).orEmpty()
        val body = extras.words(Notification.EXTRA_BIG_TEXT) ?: extras.words(Notification.EXTRA_TEXT) ?: lastMessage(extras) ?: return false
        val app = FinanceApps.find(posted.packageName)
        val payload = when {
            app != null && app.packageName in book.packages ->
                capturePayload(app.label, if (title.isEmpty() || title.equals(app.label, ignoreCase = true) || title in body) body else "$title: $body", app.packageName, title.ifEmpty { app.label }, posted.postTime)
            isTextApp(posted.packageName) && book.allows(title) -> capturePayload(title, body, "sms", title, posted.postTime)
            else -> return false
        }
        if (!recent.isNew("${posted.packageName}|${payload["from"]}|${payload["text"]}", System.currentTimeMillis())) return false
        core.capture.queue(listOf(payload), seenUntil = posted.postTime)
        return true
    }

    private fun Bundle.words(key: String): String? = getCharSequence(key)?.toString()?.trim()?.ifEmpty { null }

    @Suppress("DEPRECATION")
    private fun lastMessage(extras: Bundle): String? = (extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle)?.words("text")

    companion object {
        private const val TEXT_APP_CHECK_MILLIS = 60_000L
        private val textApps = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.miui.mms",
            "com.oneplus.mms",
        )
        private var listening = WeakReference<TransactionNotificationService>(null)

        fun readShown(): Pair<Int, Int>? = listening.get()?.run {
            val shown = activeNotifications.orEmpty()
            shown.size to shown.count { mayCapture(it.packageName) && capture(it) }
        }
    }
}
