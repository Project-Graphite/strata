package com.projectgraphite.strata.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.projectgraphite.strata.R
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.AgendaEntry
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.Task
import com.projectgraphite.strata.push.AlertReceiver
import com.projectgraphite.strata.push.Alerts
import com.projectgraphite.strata.ui.linkIntent
import kotlinx.coroutines.launch

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context)

    private fun draw(context: Context) {
        val waiting = goAsync()
        core.scope.launch {
            try {
                core.ready()
                refresh(context)
            } finally {
                waiting.finish()
            }
        }
    }

    companion object {
        private const val TOP_HEIGHT = 58
        private const val EVENT_HEIGHT = 48
        private const val TASK_HEIGHT = 40

        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val open = core.settings.signedIn && !core.settings.locked
            val home = if (open) core.store.cached(Resources.home) else null
            val tasks = if (open) core.store.cached(Resources.today)?.filter { !it.done }.orEmpty() else emptyList()
            ids.forEach { id ->
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 180
                manager.updateAppWidget(id, views(context, open, home?.nextEvent, home?.safeToSpend?.let { Money.rounded(it.amountMinor, it.currency) }, tasks, height))
            }
        }

        private fun views(context: Context, open: Boolean, event: AgendaEntry?, safe: String?, tasks: List<Task>, height: Int) = RemoteViews(context.packageName, R.layout.widget_today).apply {
            setTextViewText(R.id.widget_day, Days.short(Days.today()))
            setTextViewText(R.id.widget_safe, safe?.let { "$it a day" })
            setViewVisibility(R.id.widget_safe, if (safe == null) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.widget_root, opening(context, "/"))
            setOnClickPendingIntent(R.id.widget_safe, opening(context, "/spending"))
            setOnClickPendingIntent(R.id.widget_add, opening(context, "/capture"))
            setViewVisibility(R.id.widget_event, if (event == null) View.GONE else View.VISIBLE)
            if (event != null) {
                val at = Days.local(event.start)
                setTextViewText(R.id.widget_event_title, event.title)
                setTextViewText(R.id.widget_event_time, if (event.allDay) Days.label(at.toLocalDate()) else "${Days.label(at.toLocalDate())} ${Days.clock(at.toLocalTime())}")
                setOnClickPendingIntent(R.id.widget_event, opening(context, if (event.kind == "event") "/events/${event.itemId}" else "/agenda/day"))
            }
            removeAllViews(R.id.widget_tasks)
            tasks.take(((height - TOP_HEIGHT - if (event == null) 0 else EVENT_HEIGHT) / TASK_HEIGHT).coerceAtLeast(1)).forEach { task ->
                addView(
                    R.id.widget_tasks,
                    RemoteViews(context.packageName, R.layout.widget_task).apply {
                        setTextViewText(R.id.widget_task_title, task.title)
                        setTextViewText(R.id.widget_task_due, task.dueDate?.takeIf { Days.day(it) != Days.today() || task.dueTime != null }?.let { Days.due(it, task.dueTime) })
                        setContentDescription(R.id.widget_task_check, "Complete ${task.title}")
                        setOnClickPendingIntent(R.id.widget_task_check, Alerts.action(context, AlertReceiver.COMPLETE, task.id))
                        setOnClickPendingIntent(R.id.widget_task, opening(context, "/tasks?task=${task.id}"))
                    },
                )
            }
            setViewVisibility(R.id.widget_empty, if (tasks.isEmpty()) View.VISIBLE else View.GONE)
            setTextViewText(R.id.widget_empty, if (open) "Nothing left for today" else "Open Strata to see your day")
        }

        private fun opening(context: Context, link: String) = PendingIntent.getActivity(context, link.hashCode(), linkIntent(context, link), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
