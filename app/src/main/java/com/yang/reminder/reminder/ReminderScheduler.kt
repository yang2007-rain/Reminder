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
import com.yang.reminder.data.TaskEntity
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** 提醒排程：默认提前 30 分钟，夜间 22:00–08:00 的触发点顺延到 08:00 */
object ReminderScheduler {

    const val CHANNEL_ID = "reminder_alert"
    const val EXTRA_TASK_ID = "task_id"

    private const val QUIET_START_HOUR = 22
    private const val QUIET_END_HOUR = 8

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reminder 到期提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "通知里识别出的截止时间，到点前提醒你"
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)
    }

    fun schedule(context: Context, task: TaskEntity) {
        ensureChannel(context)
        val triggerAt = triggerAtMillis(task.dueAt, task.leadMinutes)
        if (triggerAt < System.currentTimeMillis()) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, task.id)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(context, taskId))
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
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(2000 + task.id.toInt(), notification)
        }
    }

    private fun pending(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TASK_ID, taskId)
            action = "com.yang.reminder.ACTION_REMIND_$taskId"
        }
        return PendingIntent.getBroadcast(
            context, taskId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
