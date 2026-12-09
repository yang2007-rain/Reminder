package com.yang.reminder.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.widget.TaskWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 闹钟到点弹提醒；同时承担通知上的三个动作：
 * 完成、10 分钟后再提醒、1 小时后再提醒，以及每日汇总。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action.orEmpty()
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when {
                    action.startsWith(ReminderScheduler.ACTION_DONE) -> finishTask(context, taskId)
                    action.startsWith(ReminderScheduler.ACTION_SNOOZE) -> {
                        val minutes = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_MIN, 10)
                        ReminderScheduler.snooze(context, taskId, minutes)
                        NotificationManagerCompat.from(context).cancel(2000 + taskId.toInt())
                        Log.i(TAG, "snoozed #$taskId for ${minutes}min")
                    }
                    action == ReminderScheduler.ACTION_SUMMARY -> sendSummary(context)
                    else -> fireReminder(context, taskId)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "reminder failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun fireReminder(context: Context, taskId: Long) {
        if (taskId <= 0) return
        val dao = AppDatabase.get(context).taskDao()
        val task = dao.byId(taskId) ?: return
        if (task.status != 0) return
        ReminderScheduler.notifyNow(context, task)
        dao.markReminded(task.id, System.currentTimeMillis(), task.leadMinutes)
    }

    private suspend fun finishTask(context: Context, taskId: Long) {
        if (taskId <= 0) return
        val dao = AppDatabase.get(context).taskDao()
        dao.complete(taskId, System.currentTimeMillis())
        ReminderScheduler.cancel(context, taskId)
        NotificationManagerCompat.from(context).cancel(2000 + taskId.toInt())
        TaskWidgetProvider.refresh(context)
        Log.i(TAG, "completed #$taskId from notification")
    }

    private suspend fun sendSummary(context: Context) {
        val dao = AppDatabase.get(context).taskDao()
        val range = ReminderScheduler.todayRange()
        val tasks = dao.openFrom(range.first).filter { it.dueAt < range.last }
        ReminderScheduler.notifySummary(context, tasks)
        ReminderScheduler.scheduleDailySummary(context)
        Log.i(TAG, "summary sent for ${tasks.size} tasks")
    }

    companion object {
        private const val TAG = "ReminderReceiver"
    }
}
