package com.yang.reminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.yang.reminder.MainActivity
import com.yang.reminder.R
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.reminder.ReminderScheduler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 2×2 桌面小组件：今天要做的三件事。
 * 用 RemoteViews 而不是 Glance，是为了不额外引入依赖、也不影响 release 稳定性。
 */
class TaskWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refresh(context)
    }

    companion object {
        private const val TAG = "TaskWidget"

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TaskWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { render(context, manager, ids) }
                    .onFailure { Log.w(TAG, "render failed", it) }
            }
        }

        private suspend fun render(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray
        ) {
            val range = ReminderScheduler.todayRange()
            val tasks = AppDatabase.get(context).taskDao()
                .openFrom(range.first)
                .filter { it.dueAt < range.last }
                .sortedBy { it.dueAt }

            val views = RemoteViews(context.packageName, R.layout.widget_tasks)
            val hm = SimpleDateFormat("HH:mm", Locale.getDefault())

            views.setTextViewText(
                R.id.widget_title,
                if (tasks.isEmpty()) "Reminder · 今天" else "Reminder · 今天 ${tasks.size} 件"
            )

            val rows = intArrayOf(R.id.widget_row1, R.id.widget_row2, R.id.widget_row3)
            rows.forEachIndexed { index, id ->
                val task = tasks.getOrNull(index)
                if (task == null) {
                    views.setViewVisibility(id, View.GONE)
                } else {
                    views.setViewVisibility(id, View.VISIBLE)
                    views.setTextViewText(id, hm.format(Date(task.dueAt)) + "  " + task.title)
                }
            }

            if (tasks.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                views.setViewVisibility(R.id.widget_row1, View.GONE)
                views.setViewVisibility(R.id.widget_row2, View.GONE)
                views.setViewVisibility(R.id.widget_row3, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
            }

            val open = PendingIntent.getActivity(
                context, 61, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)

            ids.forEach { manager.updateAppWidget(it, views) }
            Log.d(TAG, "widget rendered ${tasks.size} tasks")
        }
    }
}
