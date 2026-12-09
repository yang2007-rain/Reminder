package com.yang.reminder.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.widget.TaskWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 重启后闹钟会被系统清空，这里把所有未完成待办和每日汇总重新排上 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val tasks = AppDatabase.get(context).taskDao().openFrom(System.currentTimeMillis())
                tasks.forEach { ReminderScheduler.schedule(context, it) }
                ReminderScheduler.ensureChannel(context)
                ReminderScheduler.scheduleDailySummary(context)
                TaskWidgetProvider.refresh(context)
                Log.i(TAG, "rescheduled ${tasks.size} tasks after boot")
            } catch (t: Throwable) {
                Log.w(TAG, "boot reschedule failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
