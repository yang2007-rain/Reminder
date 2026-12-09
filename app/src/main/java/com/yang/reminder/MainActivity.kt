package com.yang.reminder

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.classify.NotificationScorer
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.CategoryRule
import com.yang.reminder.data.DuplicateGrouper
import com.yang.reminder.data.Export
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.Prefs
import com.yang.reminder.data.SourceConfig
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.reminder.ReminderScheduler
import com.yang.reminder.service.NotificationCaptureService
import com.yang.reminder.ui.Header
import com.yang.reminder.ui.InboxTab
import com.yang.reminder.ui.QuietBanner
import com.yang.reminder.ui.RecordSheet
import com.yang.reminder.ui.SearchRow
import com.yang.reminder.ui.SettingsSheet
import com.yang.reminder.ui.SourceEntry
import com.yang.reminder.ui.SourcesSheet
import com.yang.reminder.ui.TabBar
import com.yang.reminder.ui.TaskSheet
import com.yang.reminder.ui.TaskTab
import com.yang.reminder.ui.theme.ReminderTheme
import com.yang.reminder.widget.TaskWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainActivity : ComponentActivity() {

    private val listenerEnabled = mutableStateOf(false)
    private val exactAlarmAllowed = mutableStateOf(true)
    private val searchQuery = MutableStateFlow("")

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeExport(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.scheduleDailySummary(this)
        refreshPermissions()
        requestNotificationPermissionIfNeeded()

        // 供「预览提醒」入口与自动化验证使用：am start --ez preview true
        if (intent?.getBooleanExtra(EXTRA_PREVIEW_REMINDER, false) == true) {
            CoroutineScope(Dispatchers.IO).launch {
                previewReminder(this@MainActivity, AppDatabase.get(this@MainActivity).taskDao())
            }
        }

        setContent {
            ReminderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    val context = LocalContext.current
                    val db = remember { AppDatabase.get(context) }
                    val dao = remember { db.notificationDao() }
                    val taskDao = remember { db.taskDao() }
                    val ruleDao = remember { db.ruleDao() }
                    val sourceDao = remember { db.sourceDao() }

                    val query by searchQuery.collectAsStateWithLifecycle()
                    val records by remember {
                        searchQuery.flatMapLatest { q ->
                            if (q.isBlank()) dao.observeRecent() else dao.observeSearch(q)
                        }
                    }.collectAsStateWithLifecycle(initialValue = emptyList())
                    val tasks by taskDao.observeOpen()
                        .collectAsStateWithLifecycle(initialValue = emptyList())

                    val dayStart = remember { ReminderScheduler.todayRange().first }
                    val doneTasks by taskDao.observeDone(dayStart)
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val sourceConfigs by sourceDao.observeAll()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val sources = remember(records, sourceConfigs) {
                        buildSources(records, sourceConfigs)
                    }

                    val scope = rememberCoroutineScope()

                    HomeScreen(
                        records = records,
                        tasks = tasks,
                        doneTasks = doneTasks,
                        sources = sources,
                        query = query,
                        listenerEnabled = listenerEnabled.value,
                        exactAlarmAllowed = exactAlarmAllowed.value,
                        onQueryChange = { searchQuery.value = it },
                        onGrantClick = {
                            runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                        },
                        onExactAlarmClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                            }
                        },
                        onClearPromotions = {
                            scope.launch(Dispatchers.IO) {
                                val promos = dao.byCategory(NotifCategory.PROMO.name)
                                NotificationCaptureService.cancelByKeys(promos.mapNotNull { it.sbnKey })
                                dao.deleteByCategory(NotifCategory.PROMO.name)
                            }
                        },
                        onTaskDone = { task ->
                            scope.launch(Dispatchers.IO) {
                                ReminderScheduler.cancel(context, task.id)
                                taskDao.complete(task.id, System.currentTimeMillis())
                                TaskWidgetProvider.refresh(context)
                            }
                        },
                        onTaskUndo = { task ->
                            scope.launch(Dispatchers.IO) {
                                taskDao.reopen(task.id)
                                if (task.dueAt > System.currentTimeMillis()) {
                                    ReminderScheduler.schedule(context, task.copy(status = 0, doneAt = null))
                                }
                                TaskWidgetProvider.refresh(context)
                            }
                        },
                        onSaveRecord = { record, learnCategory ->
                            scope.launch(Dispatchers.IO) {
                                dao.update(record)
                                if (learnCategory) rememberCategory(ruleDao, record)
                            }
                        },
                        onDeleteRecords = { ids, sbnKey ->
                            scope.launch(Dispatchers.IO) {
                                sbnKey?.let { NotificationCaptureService.cancelByKeys(listOf(it)) }
                                dao.deleteByIds(ids)
                            }
                        },
                        onSaveTask = { task ->
                            scope.launch(Dispatchers.IO) {
                                ReminderScheduler.cancel(context, task.id)
                                taskDao.update(task)
                                if (task.dueAt > System.currentTimeMillis()) {
                                    ReminderScheduler.schedule(context, task)
                                }
                                TaskWidgetProvider.refresh(context)
                            }
                        },
                        onDeleteTask = { task ->
                            scope.launch(Dispatchers.IO) {
                                ReminderScheduler.cancel(context, task.id)
                                taskDao.deleteById(task.id)
                                TaskWidgetProvider.refresh(context)
                            }
                        },
                        onSourceMode = { entry, mode ->
                            scope.launch(Dispatchers.IO) {
                                sourceDao.upsert(
                                    SourceConfig(
                                        packageName = entry.packageName,
                                        appName = entry.appName,
                                        mode = mode,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onGlobalLead = { minutes ->
                            Prefs.setGlobalLead(context, minutes)
                            unitRefresh()
                        },
                        onTodoLead = { minutes ->
                            if (minutes < 0) Prefs.clearCategoryLead(context, NotifCategory.TODO.name)
                            else Prefs.setCategoryLead(context, NotifCategory.TODO.name, minutes)
                            unitRefresh()
                        },
                        onBillLead = { minutes ->
                            if (minutes < 0) Prefs.clearCategoryLead(context, NotifCategory.BILL.name)
                            else Prefs.setCategoryLead(context, NotifCategory.BILL.name, minutes)
                            unitRefresh()
                        },
                        onSummaryToggle = { enabled ->
                            Prefs.setSummaryEnabled(context, enabled)
                            if (enabled) ReminderScheduler.scheduleDailySummary(context)
                            else ReminderScheduler.cancelDailySummary(context)
                            unitRefresh()
                        },
                        onPreviewReminder = {
                            scope.launch(Dispatchers.IO) { previewReminder(context, taskDao) }
                        },
                        onExport = { exportLauncher.launch(Export.fileName(System.currentTimeMillis())) },
                        onOpenChannels = { openChannelSettings() },
                        onClearRules = {
                            scope.launch(Dispatchers.IO) {
                                ruleDao.clear()
                                toastOnUi("分类规则已清空")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        TaskWidgetProvider.refresh(this)
    }

    /** 手动改分类时顺手记住：这个 App 以后默认就是这一类 */
    private suspend fun rememberCategory(ruleDao: com.yang.reminder.data.RuleDao, record: NotificationRecord) {
        val existing = ruleDao.find(record.packageName, "")
        if (existing == null) {
            ruleDao.insert(
                CategoryRule(
                    packageName = record.packageName,
                    keyword = "",
                    category = record.category,
                    createdAt = System.currentTimeMillis()
                )
            )
        } else if (existing.category != record.category) {
            ruleDao.update(existing.id, record.category)
        }
    }

    /** 设置里的「预览提醒样式」：立刻发一条带三个动作的提醒，方便确认样式和权限 */
    private suspend fun previewReminder(context: android.content.Context, taskDao: com.yang.reminder.data.TaskDao) {
        val open = taskDao.all().filter { it.status == 0 }.minByOrNull { it.dueAt }
        val sample = open ?: TaskEntity(
            title = "这是一条示例待办",
            detail = "点通知上的「10 分钟后」可以试一下贪睡，点「完成」会把它标记为已完成",
            sourcePackage = null,
            sourceAppName = null,
            dueAt = System.currentTimeMillis() + 10 * 60_000L,
            createdAt = System.currentTimeMillis(),
            leadMinutes = Prefs.globalLead(context)
        )
        ReminderScheduler.notifyNow(context, sample)
        toastOnUi("已发送一条预览提醒")
    }

    private fun buildSources(
        records: List<NotificationRecord>,
        configs: List<SourceConfig>
    ): List<SourceEntry> {
        val counts = records.groupingBy { it.packageName }.eachCount()
        val names = records.associate { it.packageName to it.appName }
        val entries = LinkedHashMap<String, SourceEntry>()
        counts.keys.forEach { pkg ->
            val config = configs.firstOrNull { it.packageName == pkg }
            val mode = config?.mode
                ?: if (NotificationScorer.isChatty(pkg)) SourceConfig.MODE_FOLD else SourceConfig.MODE_ALL
            entries[pkg] = SourceEntry(
                packageName = pkg,
                appName = names[pkg] ?: config?.appName ?: pkg,
                count = counts[pkg] ?: 0,
                mode = mode
            )
        }
        configs.filter { it.packageName !in entries }.forEach { config ->
            entries[config.packageName] = SourceEntry(
                packageName = config.packageName,
                appName = config.appName,
                count = 0,
                mode = config.mode
            )
        }
        return entries.values.sortedByDescending { it.count }
    }

    private var lastUnitRefresh = 0L

    /** 提前量与日报开关存在 Activity 的状态里，改完重进界面即可生效；这里只提示一下 */
    private fun unitRefresh() {
        val now = System.currentTimeMillis()
        if (now - lastUnitRefresh > 800) {
            lastUnitRefresh = now
            Toast.makeText(this, "设置已保存，新的待办按新值提醒", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7) }
        }
    }

    private fun openChannelSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID)
            }
            startActivity(intent)
        }.onFailure { toastOnUi("打不开通知设置") }
    }

    private fun writeExport(uri: Uri) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val db = AppDatabase.get(this@MainActivity)
                val json = Export.toJson(
                    db.notificationDao().all(),
                    db.taskDao().all(),
                    System.currentTimeMillis()
                )
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入该位置")
            }.onSuccess {
                toastOnUi("已导出")
            }.onFailure {
                toastOnUi("导出失败：" + (it.message ?: "未知错误"))
            }
        }
    }

    private fun toastOnUi(text: String) {
        runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_SHORT).show() }
    }

    private fun refreshPermissions() {
        listenerEnabled.value = NotificationCaptureService.isEnabled(this)
        exactAlarmAllowed.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else true
    }

    companion object {
        const val EXTRA_PREVIEW_REMINDER = "preview"
    }
}

@Composable
private fun HomeScreen(
    records: List<NotificationRecord>,
    tasks: List<TaskEntity>,
    doneTasks: List<TaskEntity>,
    sources: List<SourceEntry>,
    query: String,
    listenerEnabled: Boolean,
    exactAlarmAllowed: Boolean,
    onQueryChange: (String) -> Unit,
    onGrantClick: () -> Unit,
    onExactAlarmClick: () -> Unit,
    onClearPromotions: () -> Unit,
    onTaskDone: (TaskEntity) -> Unit,
    onTaskUndo: (TaskEntity) -> Unit,
    onSaveRecord: (NotificationRecord, Boolean) -> Unit,
    onDeleteRecords: (List<Long>, String?) -> Unit,
    onSaveTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onSourceMode: (SourceEntry, Int) -> Unit,
    onGlobalLead: (Int) -> Unit,
    onTodoLead: (Int) -> Unit,
    onBillLead: (Int) -> Unit,
    onSummaryToggle: (Boolean) -> Unit,
    onPreviewReminder: () -> Unit,
    onExport: () -> Unit,
    onOpenChannels: () -> Unit,
    onClearRules: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editingRecord by remember { mutableStateOf<NotificationRecord?>(null) }
    var editingDuplicateIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }

    var globalLead by remember { mutableIntStateOf(Prefs.globalLead(context)) }
    var todoLead by remember { mutableIntStateOf(Prefs.categoryLead(context, NotifCategory.TODO.name)) }
    var billLead by remember { mutableIntStateOf(Prefs.categoryLead(context, NotifCategory.BILL.name)) }
    var summaryEnabled by remember { mutableStateOf(Prefs.summaryEnabled(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }

    val nextTask = remember(tasks) { tasks.minByOrNull { it.dueAt } }
    val groups = remember(records) { DuplicateGrouper.group(records) }
    val duplicatedRows = records.size - groups.size
    val promoCount = records.count { it.category == NotifCategory.PROMO.name }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Header(
            notificationCount = groups.size,
            taskCount = tasks.size,
            promoCount = if (tab == 0) promoCount else 0,
            duplicateCount = if (tab == 0) duplicatedRows else 0,
            onClear = onClearPromotions,
            onClearDuplicates = {
                val ids = DuplicateGrouper.redundantIds(groups)
                if (ids.isNotEmpty()) onDeleteRecords(ids, null)
            }
        )
        TabBar(
            selected = tab,
            notificationCount = groups.size,
            taskCount = tasks.size,
            onSelect = {
                tab = it
                // 切到待办时把搜索清掉，避免回来时列表还是过滤状态
                if (it != 0) onQueryChange("")
            },
            onSources = { showSources = true },
            onSettings = { showSettings = true }
        )
        if (tab == 0) {
            SearchRow(query = query, onQueryChange = onQueryChange)
        }
        Column(modifier = Modifier.weight(1f)) {
            if (!listenerEnabled) {
                QuietBanner(
                    title = "未开启通知使用权",
                    body = "授予后才能读取系统通知，只能在系统设置里手动打开。",
                    action = "去设置",
                    onAction = onGrantClick
                )
            }
            if (!exactAlarmAllowed) {
                QuietBanner(
                    title = "未开启精确闹钟",
                    body = "不开这个权限，提醒可能被系统延后几十分钟。",
                    action = "去开启",
                    onAction = onExactAlarmClick
                )
            }
            if (tab == 0) {
                InboxTab(
                    records = records,
                    filter = filter,
                    onFilter = { filter = it },
                    nextTask = nextTask,
                    now = now,
                    listenerEnabled = listenerEnabled,
                    searching = query.isNotBlank(),
                    onRecordClick = { record, ids ->
                        editingRecord = record
                        editingDuplicateIds = ids
                    },
                    onTaskClick = { editingTask = it }
                )
            } else {
                TaskTab(
                    tasks = tasks,
                    done = doneTasks,
                    now = now,
                    onTaskDone = onTaskDone,
                    onTaskUndo = onTaskUndo,
                    onTaskClick = { editingTask = it }
                )
            }
        }
    }

    val record = editingRecord
    if (record != null) {
        RecordSheet(
            record = record,
            duplicateIds = editingDuplicateIds,
            onDismiss = {
                editingRecord = null
                editingDuplicateIds = emptyList()
            },
            onSave = {
                onSaveRecord(it, it.category != record.category)
                editingRecord = null
                editingDuplicateIds = emptyList()
            },
            onDelete = { ids ->
                onDeleteRecords(ids, record.sbnKey)
                editingRecord = null
                editingDuplicateIds = emptyList()
            }
        )
    }

    val task = editingTask
    if (task != null) {
        TaskSheet(
            task = task,
            onDismiss = { editingTask = null },
            onSave = {
                onSaveTask(it)
                editingTask = null
            },
            onDelete = {
                onDeleteTask(it)
                editingTask = null
            }
        )
    }

    if (showSources) {
        SourcesSheet(
            sources = sources,
            onMode = { entry, mode -> onSourceMode(entry, mode) },
            onDismiss = { showSources = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            globalLead = globalLead,
            todoLead = todoLead,
            billLead = billLead,
            summaryEnabled = summaryEnabled,
            listenerEnabled = listenerEnabled,
            onGlobalLead = {
                globalLead = it
                onGlobalLead(it)
            },
            onTodoLead = {
                todoLead = it
                onTodoLead(it)
            },
            onBillLead = {
                billLead = it
                onBillLead(it)
            },
            onSummaryToggle = {
                summaryEnabled = it
                onSummaryToggle(it)
            },
            onPreviewReminder = onPreviewReminder,
            onExport = onExport,
            onOpenChannels = onOpenChannels,
            onClearRules = onClearRules,
            onDismiss = { showSettings = false }
        )
    }
}
