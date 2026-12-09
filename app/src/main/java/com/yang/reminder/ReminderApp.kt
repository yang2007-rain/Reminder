package com.yang.reminder

import android.app.Application
import android.util.Log
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.Retention
import com.yang.reminder.reminder.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程启动时做一次过期数据清理（按分类差异化），并保证闹钟通道与每日汇总都在。
 * 放在 Application 里而不是某个界面，是为了让采集服务被系统拉起时也顺带清一次。
 */
class ReminderApp : Application() {

    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.ensureChannel(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val db = AppDatabase.get(this@ReminderApp)
                val now = System.currentTimeMillis()
                var pruned = 0
                NotifCategory.entries.forEach { category ->
                    pruned += db.notificationDao()
                        .pruneCategoryBefore(category.name, Retention.cutoffFor(category.name, now))
                }
                val tasks = db.taskDao().pruneDoneBefore(Retention.cutoff(now))
                Log.i(TAG, "pruned $pruned notifications / $tasks done tasks")
            }.onFailure { Log.w(TAG, "prune failed", it) }
            runCatching { ReminderScheduler.scheduleDailySummary(this@ReminderApp) }
        }
    }

    companion object {
        private const val TAG = "ReminderApp"
    }
}
