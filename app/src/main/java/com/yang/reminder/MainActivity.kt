package com.yang.reminder

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.data.AppDatabase
import com.yang.reminder.data.DuplicateGrouper
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.reminder.ReminderScheduler
import com.yang.reminder.service.NotificationCaptureService
import com.yang.reminder.time.DeadlineText
import com.yang.reminder.ui.AppIcon
import com.yang.reminder.ui.Hairline
import com.yang.reminder.ui.RecordSheet
import com.yang.reminder.ui.TaskSheet
import com.yang.reminder.ui.theme.ReminderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val listenerEnabled = mutableStateOf(false)
    private val notifPermission = mutableStateOf(false)
    private val exactAlarmAllowed = mutableStateOf(true)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notifPermission.value = granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderScheduler.ensureChannel(this)
        refreshPermissions()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            ReminderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    val context = LocalContext.current
                    val dao = remember { AppDatabase.get(context).notificationDao() }
                    val taskDao = remember { AppDatabase.get(context).taskDao() }
                    val records by dao.observeRecent().collectAsStateWithLifecycle(initialValue = emptyList())
                    val tasks by taskDao.observeOpen().collectAsStateWithLifecycle(initialValue = emptyList())
                    val scope = rememberCoroutineScope()

                    HomeScreen(
                        records = records,
                        tasks = tasks,
                        listenerEnabled = listenerEnabled.value,
                        exactAlarmAllowed = exactAlarmAllowed.value,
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
                                taskDao.updateStatus(task.id, 1)
                            }
                        },
                        onSaveRecord = { record ->
                            scope.launch(Dispatchers.IO) { dao.update(record) }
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
                            }
                        },
                        onDeleteTask = { task ->
                            scope.launch(Dispatchers.IO) {
                                ReminderScheduler.cancel(context, task.id)
                                taskDao.deleteById(task.id)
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
    }

    private fun refreshPermissions() {
        listenerEnabled.value = NotificationCaptureService.isEnabled(this)
        notifPermission.value = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        exactAlarmAllowed.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else true
    }
}

@Composable
private fun HomeScreen(
    records: List<NotificationRecord>,
    tasks: List<TaskEntity>,
    listenerEnabled: Boolean,
    exactAlarmAllowed: Boolean,
    onGrantClick: () -> Unit,
    onExactAlarmClick: () -> Unit,
    onClearPromotions: () -> Unit,
    onTaskDone: (TaskEntity) -> Unit,
    onSaveRecord: (NotificationRecord) -> Unit,
    onDeleteRecords: (List<Long>, String?) -> Unit,
    onSaveTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editingRecord by remember { mutableStateOf<NotificationRecord?>(null) }
    var editingDuplicateIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }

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
            onSelect = { tab = it }
        )
        Hairline()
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
                    onRecordClick = { record, ids ->
                        editingRecord = record
                        editingDuplicateIds = ids
                    },
                    onTaskClick = { editingTask = it }
                )
            } else {
                TaskTab(
                    tasks = tasks,
                    now = now,
                    onTaskDone = onTaskDone,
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
                onSaveRecord(it)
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
}

@Composable
private fun Header(
    notificationCount: Int,
    taskCount: Int,
    promoCount: Int,
    duplicateCount: Int,
    onClear: () -> Unit,
    onClearDuplicates: () -> Unit
) {
    val animatedNotifications by animateIntAsState(notificationCount, label = "notifications")
    val animatedTasks by animateIntAsState(taskCount, label = "tasks")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Reminder", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "$animatedNotifications 条通知 · $animatedTasks 项待办",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            if (duplicateCount > 0) {
                Text(
                    "清理重复 $duplicateCount",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clickable(onClick = onClearDuplicates)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
            if (promoCount > 0) {
                Text(
                    "清除 $promoCount 条推送",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(onClick = onClear)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun TabBar(
    selected: Int,
    notificationCount: Int,
    taskCount: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
    ) {
        TabItem("收件箱", notificationCount, selected == 0) { onSelect(0) }
        Spacer(Modifier.width(24.dp))
        TabItem("待办", taskCount, selected == 1) { onSelect(1) }
    }
}

@Composable
private fun TabItem(label: String, count: Int, isSelected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .clickable(onClick = onClick)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(5.dp))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .height(1.5.dp)
                .fillMaxWidth()
                .background(
                    if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent
                )
        )
    }
}

@Composable
private fun InboxTab(
    records: List<NotificationRecord>,
    filter: String?,
    onFilter: (String?) -> Unit,
    nextTask: TaskEntity?,
    now: Long,
    listenerEnabled: Boolean,
    onRecordClick: (NotificationRecord, List<Long>) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    if (records.isEmpty()) {
        EmptyState(
            if (listenerEnabled) "已就绪，等一条通知进来" else "授权之后，这里会出现捕获到的通知"
        )
        return
    }

    // 内容相同的通知在展示层折叠成一条，库里仍逐条保留
    val groups = remember(records) { DuplicateGrouper.group(records) }
    val counts = remember(groups) { groups.groupingBy { it.latest.category }.eachCount() }
    val categories = remember(groups) {
        NotifCategory.entries.filter { counts[it.name] != null }
    }
    val sections = remember(groups, filter) {
        val base = if (filter == null) groups else groups.filter { it.latest.category == filter }
        if (filter == null) {
            NotifCategory.entries
                .map { c -> c to base.filter { it.latest.category == c.name } }
                .filter { it.second.isNotEmpty() }
        } else {
            listOf(NotifCategory.valueOf(filter) to base)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (nextTask != null) {
            item(key = "focus") {
                FocusBlock(nextTask, now, modifier = Modifier.animateItem()) {
                    onTaskClick(nextTask)
                }
            }
        }
        item(key = "chips") {
            ChipRow(categories, counts, groups.size, filter, onFilter)
        }
        sections.forEach { (category, list) ->
            if (filter == null) {
                item(key = "h_${category.name}") { SectionLabel(category.label, list.size) }
            }
            items(items = list, key = { it.latest.id }) { group ->
                NotificationRow(
                    record = group.latest,
                    count = group.totalCount,
                    onClick = { onRecordClick(group.latest, group.redundantIds) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun FocusBlock(
    task: TaskEntity,
    now: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val urgent = task.dueAt <= now || task.dueAt - now <= 2 * 60 * 60 * 1000L
    val accent = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    val countdown = remember(task.dueAt, now) { DeadlineText.countdown(task.dueAt, now) }
    val dueText = remember(task.dueAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(task.dueAt))
    }
    val fraction = remember(task.createdAt, task.dueAt, now) {
        val span = task.dueAt - task.createdAt
        if (span <= 0L) 1f
        else ((now - task.createdAt).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "接下来",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                "截止 $dueText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(text = countdown, style = MaterialTheme.typography.displayLarge, color = accent)
        Spacer(Modifier.height(5.dp))
        Text(
            task.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(accent)
            )
        }
        if (!task.deadlineText.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "识别自「${task.deadlineText}」",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChipRow(
    categories: List<NotifCategory>,
    counts: Map<String, Int>,
    total: Int,
    filter: String?,
    onFilter: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Chip("全部", total, filter == null) { onFilter(null) }
        categories.forEach { category ->
            Chip(category.label, counts[category.name] ?: 0, filter == category.name) {
                onFilter(category.name)
            }
        }
    }
}

@Composable
private fun Chip(label: String, count: Int, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .then(
                if (isSelected) Modifier.background(MaterialTheme.colorScheme.onBackground)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(5.dp))
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionLabel(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NotificationRow(
    record: NotificationRecord,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = remember(record.postedAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(record.postedAt))
    }
    val dotColor = when (record.importance) {
        2 -> MaterialTheme.colorScheme.error
        1 -> MaterialTheme.colorScheme.onBackground
        else -> MaterialTheme.colorScheme.outline
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)
        ) {
            AppIcon(pkg = record.packageName, fallback = record.appName, size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        record.appName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (count > 1) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "×$count",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (record.title.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        record.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val body = record.displayText
                if (body.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 66.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun TaskTab(
    tasks: List<TaskEntity>,
    now: Long,
    onTaskDone: (TaskEntity) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    if (tasks.isEmpty()) {
        EmptyState("暂时没有待办。通知里出现「截止 / 到期 / 提交」这类时间点时，会自动变到这里。")
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
    ) {
        items(items = tasks, key = { it.id }) { task ->
            TaskRow(
                task = task,
                now = now,
                onDone = onTaskDone,
                onClick = { onTaskClick(task) },
                modifier = Modifier.animateItem()
            )
        }
    }
}

@Composable
private fun TaskRow(
    task: TaskEntity,
    now: Long,
    onDone: (TaskEntity) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val overdue = task.dueAt <= now
    val soon = !overdue && task.dueAt - now <= 2 * 60 * 60 * 1000L
    val accent = if (overdue || soon) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onBackground
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val countdown = remember(task.dueAt, now) { DeadlineText.countdown(task.dueAt, now) }
    val dueText = remember(task.dueAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(task.dueAt))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val x = 24.dp.toPx()
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawCircle(accent, 3.dp.toPx(), Offset(x, 20.dp.toPx()))
            }
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp)
    ) {
        Spacer(Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(countdown, style = MaterialTheme.typography.labelLarge, color = accent)
                Spacer(Modifier.weight(1f))
                Text(
                    "完成",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { onDone(task) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(5.dp))
            Text(
                buildString {
                    append("截止 ")
                    append(dueText)
                    task.deadlineText?.takeIf { it.isNotBlank() }?.let { append(" · 识别自「$it」") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (task.detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    task.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuietBanner(title: String, body: String, action: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(3.dp))
            Text(body, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "$action ›",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .clickable(onClick = onAction)
                .padding(horizontal = 2.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun EmptyState(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(88.dp)) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.Center)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground)
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .align(Alignment.TopCenter)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
