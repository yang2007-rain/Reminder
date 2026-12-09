package com.yang.reminder.service

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.classify.NotificationScorer
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.reminder.ReminderScheduler
import com.yang.reminder.time.DeadlineParser
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 通知采集服务：系统在用户授予「通知使用权」后自动绑定本服务。
 * 只做“抓取 + 归一化 + 合并 + 落库”，不做任何对外网络请求。
 */
class NotificationCaptureService : NotificationListenerService() {

    // 串行化：保证「查重 + 入库」之间不会并发穿插，否则同一秒内的重复通知会漏判
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dao by lazy { AppDatabase.get(this).notificationDao() }

    override fun onListenerConnected() {
        super.onListenerConnected()
        current = this
        Log.i(TAG, "listener connected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching {
            if (sbn.packageName == packageName) return           // 忽略自己的通知
            if (sbn.isOngoing) return                             // 忽略常驻通知（音乐、下载进度、导航）
            val n = sbn.notification ?: return
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return   // 群组摘要没有正文，跳过

            val extras = n.extras ?: return
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()

            if (title.isEmpty() && text.isEmpty() && bigText.isNullOrEmpty()) return

            val body = listOfNotNull(text.ifEmpty { null }, bigText).joinToString(" ")
            val category = NotificationScorer.categorize(sbn.packageName, title, body)
            val importance = NotificationScorer.importanceOf(category, title, body)

            val record = NotificationRecord(
                sbnKey = sbn.key,
                packageName = sbn.packageName,
                appName = resolveAppLabel(sbn.packageName),
                title = title,
                text = text,
                bigText = bigText,
                category = category.name,
                groupKey = sbn.groupKey,
                postedAt = sbn.postTime,
                capturedAt = System.currentTimeMillis(),
                importance = importance
            )

            scope.launch {
                val now = System.currentTimeMillis()
                val dup = dao.findSimilar(record.packageName, record.title, record.text, now - 20_000)
                if (dup != null) {
                    dao.bump(dup.id, record.postedAt, record.capturedAt, record.importance)
                    Log.d(TAG, "merged ${record.packageName} [$category] ${record.title} -> #${dup.id}")
                } else {
                    dao.insert(record)
                    Log.d(TAG, "stored ${record.packageName} [$category] ${record.title}")
                }
                extractTask(record, category, body)
            }
        }.onFailure { Log.w(TAG, "capture failed", it) }
    }

    /** 从通知正文里抽截止时间，命中就落一条待办并排上提醒 */
    private suspend fun extractTask(record: NotificationRecord, category: NotifCategory, body: String) {
        if (category != NotifCategory.TODO && category != NotifCategory.BILL) return
        val parsed = DeadlineParser.parse(body, LocalDateTime.now()) ?: return
        val dueAt = parsed.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (dueAt <= System.currentTimeMillis()) return

        val taskDao = AppDatabase.get(this).taskDao()
        val title = record.title.ifBlank { record.appName }
        if (taskDao.findDuplicate(title, dueAt) != null) return

        val task = TaskEntity(
            title = title,
            detail = body.take(300),
            sourcePackage = record.packageName,
            sourceAppName = record.appName,
            dueAt = dueAt,
            createdAt = System.currentTimeMillis(),
            deadlineText = parsed.matched
        )
        val id = taskDao.insert(task)
        ReminderScheduler.schedule(this, task.copy(id = id))
        Log.i(TAG, "task created #$id '${task.title}' due=${parsed.at} from '${parsed.matched}'")
    }

    private fun resolveAppLabel(pkg: String): String {
        val pm: PackageManager = packageManager
        return runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    override fun onDestroy() {
        if (current === this) current = null
        scope.coroutineContext.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "NotifCapture"

        /** 供界面调用，把噪音通知从状态栏直接清掉 */
        @Volatile
        private var current: NotificationCaptureService? = null

        fun cancelByKeys(keys: Collection<String>) {
            val service = current ?: return
            keys.forEach { key -> runCatching { service.cancelNotification(key) } }
        }

        /** 判断本应用是否已拿到通知使用权 */
        fun isEnabled(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver, "enabled_notification_listeners"
            ) ?: return false
            return flat.split(':').any { it.contains(context.packageName, ignoreCase = true) }
        }
    }
}
