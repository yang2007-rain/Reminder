package com.yang.reminder.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yang.reminder.MainActivity
import com.yang.reminder.R
import com.yang.reminder.data.Prefs
import com.yang.reminder.data.TaskEntity
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * 提醒排程：默认提前 30 分钟（可按分类配置），夜间 22:00–08:00 的触发点顺延到 08:00。
 * 另有一条独立的「每日汇总」通道，09:00 发一条当天到期的清单。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "reminder_alert"
    const val SUMMARY_CHANNEL_ID = "reminder_summary"

    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_SNOOZE_MIN = "snooze_min"

    const val ACTION_DONE = "com.yang.reminder.ACTION_DONE"
    const val ACTION_SNOOZE = "com.yang.reminder.ACTION_SNOOZE"
    const val ACTION_SUMMARY = "com.yang.reminder.ACTION_SUMMARY"

    private const val QUIET_START_HOUR = 22
    private const val QUIET_END_HOUR = 8

    const val SUMMARY_HOUR = 9
    private const val SUMMARY_REQUEST_CODE = 9001

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "到期提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "通知里识别出的截止时间，到点前提醒你"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
        if (nm.getNotificationChannel(SUMMARY_CHANNEL_ID) == null) {
            val summary = NotificationChannel(
                SUMMARY_CHANNEL_ID,
                "每日汇总",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "每天 09:00 一条，汇总今天要做的几件事"
            }
            nm.createNotificationChannel(summary)
        }
    }

    fun schedule(context: Context, task: TaskEntity) {
        ensureChannel(context)
        val triggerAt = triggerAtMillis(task.dueAt, task.leadMinutes)
        if (triggerAt < System.currentTimeMillis()) return
        setAlarm(context, triggerAt, pending(context, task.id, "ALARM"))
    }

    /** 贪睡：从现在起 N 分钟后再响一次，用独立的 requestCode 避免覆盖原闹钟 */
    fun snooze(context: Context, taskId: Long, minutes: Int) {
        verifyChannel(context)
        val at = System.currentTimeMillis() + minutes * 60_000L
        setAlarm(context, at, pending(context, taskId, "SNOOZE_$minutes"))
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        listOf("ALARM", "SNOOZE_10", "SNOOZE_60").forEach { kind ->
            am.cancel(pending(context, taskId, kind))
        }
    }

    private fun verifyChannel(context: Context) = ensureChannel(context)

    private fun setAlarm(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    fun triggerAtMillis(dueAt: Long, leadMinutes: Int): Long {
        val raw = dueAt - leadMinutes * 60_000L
        val zone = ZoneId.systemDefault()
        val time = Instant.ofEpochMilli(raw).atZone(zone).toLocalDateTime()
        return if (time.hour >= QUIET_START_HOUR || time.hour < QUIET_END_HOUR) {
            val date = if (time.hour >= QUIET_START_HOUR) time.toLocalDate().plusDays(1) else time.toLocalDate()
            date.atTime(LocalTime.of(QUIET_END_HOUR, 0)).atZone(zone).toInstant().toEpochMilli()
        } else {
            raw
        }
    }

    fun notifyNow(context: Context, task: TaskEntity) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)
        val whenText = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(task.dueAt))
        val content = PendingIntent.getActivity(
            context, task.id.toInt(), Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Reminder · 即将到期")
            .setContentText("${task.title} · 截止 $whenText")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${task.title}\n${task.detail}\n截止时间：$whenText"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(content)
            .addAction(0, "完成", actionPending(context, task.id, ACTION_DONE, 3000))
            .addAction(0, "10 分钟后", actionPending(context, task.id, ACTION_SNOOZE, 4000, 10))
            .addAction(0, "1 小时后", actionPending(context, task.id, ACTION_SNOOZE, 5000, 60))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(2000 + task.id.toInt(), notification)
        }
    }

    /** 每日汇总：09:00 一条，列出当天还没完成的待办 */
    fun notifySummary(context: Context, tasks: List<TaskEntity>) {
        if (tasks.isEmpty()) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)
        val hm = SimpleDateFormat("HH:mm", Locale.getDefault())
        val lines = tasks.take(4).joinToString("\n") { "· " + hm.format(Date(it.dueAt)) + "  " + it.title }
        val more = if (tasks.size > 4) "\n还有 ${tasks.size - 4} 件" else ""
        val content = PendingIntent.getActivity(
            context, 91, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SUMMARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("今天 ${tasks.size} 件事")
            .setContentText(lines.replace("\n", "；"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines + more))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(content)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(9100, notification) }
    }

    fun scheduleDailySummary(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        if (!Prefs.summaryEnabled(context)) {
            am.cancel(summaryPending(context))
            return
        }
        ensureChannel(context)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        var next = now.toLocalDate().atTime(LocalTime.of(SUMMARY_HOUR, 0))
        if (!next.isAfter(now)) next = next.plusDays(1)
        setAlarm(context, next.atZone(zone).toInstant().toEpochMilli(), summaryPending(context))
    }

    fun cancelDailySummary(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(summaryPending(context))
    }

    /** 当天 00:00–24:00 的时间窗，给汇总和界面复用 */
    fun todayRange(now: Long = System.currentTimeMillis()): LongRange {
        val zone = ZoneId.systemDefault()
        val date: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        return start until start + 24L * 60L * 60L * 1000L
    }

    private fun actionPending(
        context: Context,
        taskId: Long,
        action: String,
        requestBase: Int,
        snoozeMin: Int = -1
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = "$action.$taskId.$requestBase"
            putExtra(EXTRA_TASK_ID, taskId)
            if (snoozeMin > 0) putExtra(EXTRA_SNOOZE_MIN, snoozeMin)
        }
        return PendingIntent.getBroadcast(
            context, requestBase + taskId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun pending(context: Context, taskId: Long, kind: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = "com.yang.reminder.ACTION_REMIND_${kind}_$taskId"
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val request = taskId.toInt() + when (kind) {
            "SNOOZE_10" -> 100_000
            "SNOOZE_60" -> 200_000
            else -> 0
        }
        return PendingIntent.getBroadcast(
            context, request, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun summaryPending(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_SUMMARY
        }
        return PendingIntent.getBroadcast(
            context, SUMMARY_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
