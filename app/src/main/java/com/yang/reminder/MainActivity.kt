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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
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
import com.yang.reminder.service.OpenResult
import com.yang.reminder.ui.BottomTabBar
import com.yang.reminder.ui.Glyph
import com.yang.reminder.ui.HeaderAction
import com.yang.reminder.ui.InboxTab
import com.yang.reminder.ui.ManageBar
import com.yang.reminder.ui.QuietBanner
import com.yang.reminder.ui.RecordSheet
import com.yang.reminder.ui.ScreenHeader
import com.yang.reminder.ui.SearchField
import com.yang.reminder.ui.SettingsSheet
import com.yang.reminder.ui.SourceEntry
import com.yang.reminder.ui.SourcesSheet
import com.yang.reminder.ui.TabSpec
import com.yang.reminder.ui.TaskSheet
import com.yang.reminder.ui.TaskTab
import com.yang.reminder.ui.UndoBar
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
                    val archived by dao.observeArchived()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val archivedCount by dao.observeArchivedCount()
                        .collectAsStateWithLifecycle(initialValue = 0)
                    val sourceConfigs by sourceDao.observeAll()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val sources = remember(records, sourceConfigs) {
                        buildSources(records, sourceConfigs)
                    }

                    val scope = rememberCoroutineScope()

                    HomeScreen(
                        records = records,
                        archived = archived,
                        archivedCount = archivedCount,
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
                        onSoftDeleteRecords = { ids, keys, at ->
                            scope.launch(Dispatchers.IO) {
                                NotificationCaptureService.cancelByKeys(keys)
                                dao.softDelete(ids, at)
                            }
                        },
                        onRestoreRecords = { ids ->
                            scope.launch(Dispatchers.IO) { dao.undelete(ids) }
                        },
                        onPurgeDeleted = { at ->
                            scope.launch(Dispatchers.IO) { dao.purgeDeleted(at) }
                        },
                        onArchiveRecords = { ids, archive ->
                            scope.launch(Dispatchers.IO) {
                                if (archive) dao.archive(ids, System.currentTimeMillis())
                                else dao.unarchive(ids)
                            }
                            toastOnUi(if (archive) "已归档 ${ids.size} 条" else "已移出归档 ${ids.size} 条")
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

private data class UndoState(val ids: List<Long>, val at: Long)


@Composable
private fun HomeScreen(
    records: List<NotificationRecord>,
    archived: List<NotificationRecord>,
    archivedCount: Int,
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
    onSoftDeleteRecords: (List<Long>, List<String>, Long) -> Unit,
    onRestoreRecords: (List<Long>) -> Unit,
    onPurgeDeleted: (Long) -> Unit,
    onArchiveRecords: (List<Long>, Boolean) -> Unit,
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
    // 0 收件箱 / 1 待办 / 2 归档
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editingRecord by remember { mutableStateOf<NotificationRecord?>(null) }
    var editingDuplicateIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }

    var managing by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var undo by remember { mutableStateOf<UndoState?>(null) }
    val scope = rememberCoroutineScope()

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

    // 主页焦点块：按截止时间从近到远，逾期自然排最前；最多 6 条，其余去待办页看
    val focusTasks = remember(tasks) { tasks.sortedBy { it.dueAt }.take(6) }
    val showArchive = tab == 2 && query.isBlank()
    val visible = if (showArchive) archived else records
    val inboxGroups = remember(records) { DuplicateGrouper.group(records) }
    val groups = remember(visible) { DuplicateGrouper.group(visible) }
    val duplicatedRows = records.size - inboxGroups.size
    val promoCount = records.count { it.category == NotifCategory.PROMO.name }

    fun exitManage() {
        managing = false
        selectedIds = emptySet()
    }

    fun switchTab(target: Int) {
        tab = target
        exitManage()
        filter = null
        if (target != 0) onQueryChange("")
    }

    fun deleteSelected() {
        val ids = DuplicateGrouper.expandSelection(groups, selectedIds)
        if (ids.isEmpty()) return
        val keys = groups
            .filter { it.latest.id in selectedIds }
            .flatMap { group -> group.records.mapNotNull { it.sbnKey } }
        val at = System.currentTimeMillis()
        onSoftDeleteRecords(ids, keys, at)
        undo = UndoState(ids = ids, at = at)
        exitManage()
        scope.launch {
            delay(5_000)
            onPurgeDeleted(at)
            if (undo?.at == at) undo = null
        }
    }

    fun archiveSelected() {
        val ids = DuplicateGrouper.expandSelection(groups, selectedIds)
        if (ids.isEmpty()) return
        onArchiveRecords(ids, !showArchive)
        exitManage()
    }

    val title = when (tab) {
        1 -> "待办"
        2 -> "归档"
        else -> "Reminder"
    }
    val subtitle = when (tab) {
        1 -> "${tasks.size} 项进行中 · ${doneTasks.size} 项今天完成"
        2 -> "${archivedCount} 条已归档"
        else -> buildString {
            append("收件箱 · ${inboxGroups.size} 条通知 · ${tasks.size} 项待办")
            if (duplicatedRows > 0) append(" · $duplicatedRows 条重复")
        }
    }

    // 一次性的清理动作全部退到「⋯」里，标题右侧只留「管理」和菜单
    val menu = buildList {
        add(HeaderAction("来源 · ${sources.size} 个应用") { showSources = true })
        add(HeaderAction("设置") { showSettings = true })
        if (tab == 0 && !showArchive) {
            if (duplicatedRows > 0) {
                add(
                    HeaderAction("清理重复 $duplicatedRows") {
                        val ids = DuplicateGrouper.redundantIds(inboxGroups)
                        if (ids.isNotEmpty()) onDeleteRecords(ids, null)
                    }
                )
            }
            if (promoCount > 0) {
                add(HeaderAction("清除 $promoCount 条推送") { onClearPromotions() })
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            ScreenHeader(
                title = title,
                subtitle = subtitle,
                managing = managing,
                selectedCount = selectedIds.size,
                allSelected = groups.isNotEmpty() && selectedIds.size >= groups.size,
                canManage = tab != 1 && groups.isNotEmpty(),
                onManage = { managing = true },
                onToggleAll = {
                    selectedIds =
                        if (selectedIds.size >= groups.size) emptySet()
                        else groups.map { it.latest.id }.toSet()
                },
                onDone = { exitManage() },
                overflow = if (managing) emptyList() else menu
            )
            if (tab != 1) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    enabled = !managing
                )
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
                when (tab) {
                    1 -> TaskTab(
                        tasks = tasks,
                        done = doneTasks,
                        now = now,
                        onTaskDone = onTaskDone,
                        onTaskUndo = onTaskUndo,
                        onTaskClick = { editingTask = it }
                    )

                    else -> InboxTab(
                        records = visible,
                        filter = filter,
                        onFilter = { filter = it },
                        showArchive = showArchive,
                        focusTasks = focusTasks,
                        now = now,
                        listenerEnabled = listenerEnabled,
                        searching = query.isNotBlank(),
                        managing = managing,
                        selectedIds = selectedIds,
                        onRecordClick = { record, ids ->
                            editingRecord = record
                            editingDuplicateIds = ids
                        },
                        onToggleSelect = { record ->
                            selectedIds =
                                if (record.id in selectedIds) selectedIds - record.id
                                else selectedIds + record.id
                        },
                        onTaskClick = { editingTask = it }
                    )
                }
            }
            if (managing) {
                ManageBar(
                    selectedCount = selectedIds.size,
                    archiveLabel = if (showArchive) "移出归档" else "归档",
                    onArchive = { archiveSelected() },
                    onDelete = { deleteSelected() }
                )
            } else {
                BottomTabBar(
                    selected = tab,
                    tabs = listOf(
                        TabSpec("收件箱", Glyph.Inbox, inboxGroups.size),
                        TabSpec("待办", Glyph.Checklist, tasks.size),
                        TabSpec("归档", Glyph.Archive, archivedCount)
                    ),
                    onSelect = { switchTab(it) }
                )
            }
        }

        val pendingUndo = undo
        if (pendingUndo != null && !managing) {
            UndoBar(
                text = "已删除 ${pendingUndo.ids.size} 条通知",
                action = "撤销",
                onAction = {
                    onRestoreRecords(pendingUndo.ids)
                    undo = null
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 58.dp)
            )
        }
    }

    val record = editingRecord
    if (record != null) {
        RecordSheet(
            record = record,
            duplicateIds = editingDuplicateIds,
            archived = record.isArchived,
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
            },
            onArchiveToggle = { archive ->
                onArchiveRecords(listOf(record.id) + editingDuplicateIds, archive)
                editingRecord = null
                editingDuplicateIds = emptyList()
            },
            onOpenApp = {
                val result = NotificationCaptureService.openSource(
                    context = context,
                    sbnKey = record.sbnKey,
                    pkg = record.packageName,
                    appName = record.appName
                )
                if (result == OpenResult.OPENED) {
                    editingRecord = null
                    editingDuplicateIds = emptyList()
                } else {
                    // 兜底：直接把这个应用的信息页打开，用户在那里点「打开」一样能进去
                    val info = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${record.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val ok = runCatching { context.startActivity(info) }.isSuccess
                    Toast.makeText(
                        context,
                        if (ok) "已打开 ${record.appName} 的应用信息，点「打开」即可"
                        else "打不开 ${record.appName}",
                        Toast.LENGTH_LONG
                    ).show()
                    if (ok) {
                        editingRecord = null
                        editingDuplicateIds = emptyList()
                    }
                }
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
