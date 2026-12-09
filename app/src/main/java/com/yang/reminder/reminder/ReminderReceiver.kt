package com.yang.reminder.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.yang.reminder.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 闹钟到点后弹提醒通知 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).taskDao()
                val task = dao.byId(taskId) ?: return@launch
                if (task.status != 0) return@launch
                ReminderScheduler.notifyNow(context, task)
                dao.markReminded(task.id, System.currentTimeMillis(), task.leadMinutes)
            } catch (t: Throwable) {
                Log.w(TAG, "reminder failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "ReminderReceiver"
    }
}
