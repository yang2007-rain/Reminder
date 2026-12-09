package com.yang.reminder

import android.app.Application
import android.util.Log
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.Retention
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程启动时做一次过期数据清理：通知与「已完成」待办只保留 30 天。
 * 放在 Application 里而不是某个界面，是为了让采集服务被系统拉起时也顺带清一次。
 */
class ReminderApp : Application() {

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val db = AppDatabase.get(this@ReminderApp)
                val cutoff = Retention.cutoff(System.currentTimeMillis())
                val notifications = db.notificationDao().pruneBefore(cutoff)
                val tasks = db.taskDao().pruneDoneBefore(cutoff)
                Log.i(TAG, "pruned $notifications notifications / $tasks done tasks (older than ${Retention.DAYS}d)")
            }.onFailure { Log.w(TAG, "prune failed", it) }
        }
    }

    companion object {
        private const val TAG = "ReminderApp"
    }
}
