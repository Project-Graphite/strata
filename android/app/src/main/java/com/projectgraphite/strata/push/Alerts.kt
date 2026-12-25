package com.projectgraphite.strata.push

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.projectgraphite.strata.R
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.system.Jobs
import com.projectgraphite.strata.ui.linkIntent
import kotlinx.coroutines.launch

class AlertGroup(val id: String, val label: String, val kinds: List<Pair<String, String>>)

val alertGroups = listOf(
    AlertGroup("tasks", "Tasks", listOf("task_due" to "Due", "task_assigned" to "Assigned to you")),
    AlertGroup("agenda", "Agenda", listOf("event_soon" to "Events starting soon", "event_response" to "RSVP and date-poll answers", "birthday" to "Birthdays")),
    AlertGroup("spending", "Spending", listOf("capture_review" to "Captured payments to check", "payment_due" to "Payments due", "subscription_due" to "Subscriptions due", "budget_alert" to "Budget alerts")),
    AlertGroup("collaboration", "Comments and changes", listOf("comment" to "Comments and mentions", "watching" to "Changes to things you watch")),
    AlertGroup("spaces", "Spaces", listOf("invitation" to "Invitations", "member_joined" to "Someone joined", "role_changed" to "Your role changed", "removed_from_space" to "You were removed from a space")),
    AlertGroup("journal", "Journal and summaries", listOf("journal_reminder" to "Daily journal reminder", "weekly_review" to "Weekly review", "tidy_summary" to "Tidy summaries")),
)

object Alerts {
    private const val UPDATES = "updates"
    private const val UPDATE_ID = 1
    private val taskLink = Regex("^/tasks\\?task=([0-9a-f-]{36})")

    fun prepare(context: Context) = manager(context).createNotificationChannels(
        alertGroups.map { NotificationChannel(it.id, it.label, NotificationManager.IMPORTANCE_DEFAULT) } + NotificationChannel(UPDATES, "App updates", NotificationManager.IMPORTANCE_LOW),
    )

    @SuppressLint("NotificationPermission")
    fun show(context: Context, message: PushMessage) {
        val id = message.link.hashCode() * 31 + message.title.hashCode()
        manager(context).notify(
            id,
            builder(context, (alertGroups.find { group -> group.kinds.any { it.first == message.kind } } ?: alertGroups.first()).id, message.title, message.body, message.link)
                .apply {
                    taskLink.find(message.link)?.groupValues?.get(1)?.takeIf { message.kind == "task_due" }?.let { task ->
                        addAction(0, "Complete", action(context, AlertReceiver.COMPLETE, task, id))
                        addAction(0, "Tomorrow", action(context, AlertReceiver.TOMORROW, task, id))
                    }
                }
                .build(),
        )
    }

    @SuppressLint("NotificationPermission")
    fun update(context: Context, title: String, text: String) = manager(context).notify(UPDATE_ID, builder(context, UPDATES, title, text, "/settings/about").build())

    fun clear(context: Context) = manager(context).cancelAll()

    fun allowed(context: Context): Boolean = manager(context).areNotificationsEnabled()

    private fun builder(context: Context, channel: String, title: String, text: String?, link: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_strata)
        .setContentTitle(title)
        .setContentText(text)
        .setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setContentIntent(PendingIntent.getActivity(context, link.hashCode(), linkIntent(context, link), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

    fun action(context: Context, action: String, task: String, alert: Int = 0): PendingIntent = PendingIntent.getBroadcast(
        context,
        alert,
        Intent(context, AlertReceiver::class.java).setAction(action).setData(Uri.fromParts("task", task, null)).putExtra(AlertReceiver.ALERT, alert),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val task = intent.data!!.schemeSpecificPart
        context.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra(ALERT, 0))
        val waiting = goAsync()
        core.scope.launch {
            try {
                core.ready()
                if (core.settings.signedIn) {
                    val known = core.store.cached(Resources.today)?.find { it.id == task } ?: core.store.cached(Resources.task(task)) ?: Task(task, title = "a task")
                    if (intent.action == TOMORROW) core.act.reschedule(known, Days.today().plusDays(1)) else if (!known.done) core.act.toggle(known)
                    Jobs.send(context)
                }
            } finally {
                waiting.finish()
            }
        }
    }

    companion object {
        const val COMPLETE = "com.projectgraphite.strata.COMPLETE"
        const val TOMORROW = "com.projectgraphite.strata.TOMORROW"
        const val ALERT = "alert"
    }
}
