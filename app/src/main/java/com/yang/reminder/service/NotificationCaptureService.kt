package com.yang.reminder.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.classify.NotificationScorer
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.Prefs
import com.yang.reminder.data.Retention
import com.yang.reminder.data.SourceConfig
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.reminder.ReminderScheduler
import com.yang.reminder.time.DeadlineParser
import com.yang.reminder.widget.TaskWidgetProvider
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
    private val taskDao by lazy { AppDatabase.get(this).taskDao() }
    private val ruleDao by lazy { AppDatabase.get(this).ruleDao() }
    private val sourceDao by lazy { AppDatabase.get(this).sourceDao() }

    override fun onListenerConnected() {
        super.onListenerConnected()
        current = this
        Log.i(TAG, "listener connected")
        // 每次连上都按分类清一遍旧的：营销 3 天、验证码 1 天、其余 30 天
        scope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                NotifCategory.entries.forEach { category ->
                    dao.pruneCategoryBefore(category.name, Retention.cutoffFor(category.name, now))
                }
                taskDao.pruneDoneBefore(Retention.cutoff(now))
            }.onFailure { Log.w(TAG, "prune failed", it) }
        }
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

            scope.launch {
                store(sbn, title, text, bigText)
            }
        }.onFailure { Log.w(TAG, "capture failed", it) }
    }

    /** 真正的落库逻辑，全部在串行 IO 上跑 */
    private suspend fun store(
        sbn: StatusBarNotification,
        title: String,
        text: String,
        bigText: String?
    ) {
        val pkg = sbn.packageName
        val mode = resolveMode(pkg)
        if (mode == SourceConfig.MODE_OFF) {
            Log.d(TAG, "skip $pkg (source off)")
            return
        }

        val body = listOfNotNull(text.ifEmpty { null }, bigText).joinToString(" ")
        val rules = ruleDao.forPackage(pkg)
        val category = NotificationScorer.categorize(pkg, title, body, rules)
        val importance = NotificationScorer.importanceOf(category, title, body)

        // 验证码落库前就打码，库里不留完整数字
        val storedText = if (category == NotifCategory.OTP) NotificationScorer.maskOtp(text) else text
        val storedBig = when {
            bigText.isNullOrEmpty() -> bigText
            category == NotifCategory.OTP -> NotificationScorer.maskOtp(bigText)
            else -> bigText
        }

        val record = NotificationRecord(
            sbnKey = sbn.key,
            packageName = pkg,
            appName = resolveAppLabel(pkg),
            title = if (category == NotifCategory.OTP) NotificationScorer.maskOtp(title) else title,
            text = storedText,
            bigText = storedBig,
            category = category.name,
            groupKey = sbn.groupKey,
            postedAt = sbn.postTime,
            capturedAt = System.currentTimeMillis(),
            importance = importance
        )

        val now = System.currentTimeMillis()

        // 聊天类来源：同一会话永远只留一条（正文不同也合并），避免收件箱被消息刷满
        if (mode == SourceConfig.MODE_FOLD) {
            val session = dao.findLatestBySession(pkg, record.title)
            if (session != null) {
                dao.mergeInto(
                    id = session.id,
                    postedAt = record.postedAt,
                    capturedAt = record.capturedAt,
                    importance = record.importance,
                    text = record.text,
                    bigText = record.bigText,
                    sbnKey = record.sbnKey
                )
                Log.d(TAG, "folded session ${record.packageName} [${category}] ${record.title}")
                extractTask(record, category, body)
                return
            }
        }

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

    /** 没有配置过的聊天类应用默认按会话折叠，其余默认全量 */
    private suspend fun resolveMode(pkg: String): Int {
        sourceDao.byPackage(pkg)?.let { return it.mode }
        return if (NotificationScorer.isChatty(pkg)) SourceConfig.MODE_FOLD else SourceConfig.MODE_ALL
    }

    /** 从通知正文里抽截止时间，命中就落一条待办并排上提醒 */
    private suspend fun extractTask(record: NotificationRecord, category: NotifCategory, body: String) {
        if (category != NotifCategory.TODO && category != NotifCategory.BILL) return
        val parsed = DeadlineParser.parse(body, LocalDateTime.now()) ?: return
        val dueAt = parsed.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (dueAt <= System.currentTimeMillis()) return

        val title = record.title.ifBlank { record.appName }
        if (taskDao.findDuplicate(title, dueAt) != null) return

        val lead = Prefs.leadFor(this, category.name)
        val task = TaskEntity(
            title = title,
            detail = body.take(300),
            sourcePackage = record.packageName,
            sourceAppName = record.appName,
            dueAt = dueAt,
            createdAt = System.currentTimeMillis(),
            leadMinutes = lead,
            deadlineText = parsed.matched,
            category = category.name
        )
        val id = taskDao.insert(task)
        ReminderScheduler.schedule(this, task.copy(id = id))
        TaskWidgetProvider.refresh(this)
        Log.i(TAG, "task created #$id '${task.title}' due=${parsed.at} lead=${lead}min from '${parsed.matched}'")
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

        /**
         * 打开来源 App。
         *
         * 平台差异（已在 Android 16 上验证）：
         * - Android 13 及以下：通知还活着时可以直接 send() 它的 contentIntent，落点就是会话页；
         * - Android 14 起（BAL 后台启动加固）：别人的 PendingIntent 默认不允许替它拉起 Activity，
         *   系统日志是 "Background activity launch blocked ... BAL_BLOCK"，send() 不抛异常但也不跳转。
         *   这时只能打开应用本身——我们正在前台，startActivity 不受这条限制。
         */
        fun openSource(context: Context, sbnKey: String?, pkg: String, appName: String? = null): OpenResult {
            // 1) 老系统上才值得试 contentIntent：新系统会静默丢掉，反而让用户以为成功了
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                current?.let { service ->
                    val alive = runCatching {
                        val list = service.activeNotifications.orEmpty()
                        list.firstOrNull { it.key == sbnKey }
                            ?: list.filter { it.packageName == pkg }
                                .takeIf { it.size == 1 }?.firstOrNull()
                    }.getOrNull()
                    val pending = alive?.notification?.contentIntent
                    if (pending != null) {
                        val sent = runCatching { pending.send() }
                        sent.exceptionOrNull()?.let { Log.w(TAG, "contentIntent send failed: $pkg", it) }
                        if (sent.isSuccess) {
                            Log.d(TAG, "openSource ok via contentIntent: $pkg")
                            return OpenResult.OPENED
                        }
                    }
                }
            }

            val pm = context.packageManager
            // 2) 常规启动入口（Android 11+ 必须有 <queries> 才看得到别的应用）
            val launch = pm.getLaunchIntentForPackage(pkg) ?: launcherIntentOf(pm, pkg)
            if (launch == null) {
                Log.w(TAG, "openSource failed: no launcher entry for $pkg (${appName ?: ""})")
                return OpenResult.NO_ENTRY
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            val started = runCatching { context.startActivity(launch) }
            started.exceptionOrNull()?.let { Log.w(TAG, "openSource startActivity failed: $pkg", it) }
            if (started.isSuccess) {
                Log.d(TAG, "openSource ok via launch intent: $pkg ${launch.component?.flattenToShortString()}")
                return OpenResult.OPENED
            }
            return OpenResult.NO_ENTRY
        }

        /** 直接按包名查 LAUNCHER Activity，用于 getLaunchIntentForPackage 返回空的怪包 */
        private fun launcherIntentOf(pm: PackageManager, pkg: String): Intent? {
            val probe = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(pkg)
            val best = runCatching { pm.queryIntentActivities(probe, 0) }
                .getOrNull()?.firstOrNull() ?: return null
            return Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(
                    android.content.ComponentName(best.activityInfo.packageName, best.activityInfo.name)
                )
        }
    }
}

/** 跳转来源应用的结果 */
enum class OpenResult { OPENED, NO_ENTRY }
