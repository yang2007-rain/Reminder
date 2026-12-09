package com.yang.reminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.data.DuplicateGrouper
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.time.DeadlineText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 收件箱：今日焦点 → 分类胶囊 → 按重要度排序的通知行；管理模式下行首多一个勾选框 */
@Composable
fun InboxTab(
    records: List<NotificationRecord>,
    inboxCount: Int,
    archivedCount: Int,
    archiveView: Boolean,
    filter: String?,
    onFilter: (String?) -> Unit,
    onArchiveView: (Boolean) -> Unit,
    nextTask: TaskEntity?,
    now: Long,
    listenerEnabled: Boolean,
    searching: Boolean,
    managing: Boolean,
    selectedIds: Set<Long>,
    onRecordClick: (NotificationRecord, List<Long>) -> Unit,
    onToggleSelect: (NotificationRecord) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    if (records.isEmpty()) {
        // 列表为空时也保留胶囊行，否则在空的归档视图里没有出口
        Column(modifier = Modifier.fillMaxSize()) {
            ChipRow(
                categories = emptyList(),
                counts = emptyMap(),
                total = 0,
                inboxCount = inboxCount,
                archivedCount = archivedCount,
                filter = filter,
                archiveView = archiveView,
                enabled = !managing,
                onFilter = onFilter,
                onArchiveView = onArchiveView
            )
            Column(modifier = Modifier.weight(1f)) {
                EmptyState(
                    when {
                        archiveView -> "归档里还没有内容。收件箱里把处理完的通知归档，就会收在这里。"
                        searching -> "没有匹配的通知。换个词试试。"
                        listenerEnabled -> "已就绪，等一条通知进来"
                        else -> "授权之后，这里会出现捕获到的通知"
                    }
                )
            }
        }
        return
    }

    val groups = remember(records) { DuplicateGrouper.group(records) }
    val counts = remember(groups) { groups.groupingBy { it.latest.category }.eachCount() }
    val categories = remember(groups) {
        NotifCategory.entries.filter { counts[it.name] != null }
    }
    val sections = remember(groups, filter, archiveView) {
        when {
            archiveView -> if (filter == null) listOf(null to groups)
            else listOf(NotifCategory.valueOf(filter) to groups.filter { it.latest.category == filter })
            filter == null -> NotifCategory.entries
                .map { c -> c to groups.filter { it.latest.category == c.name } }
                .filter { it.second.isNotEmpty() }
            else -> listOf(NotifCategory.valueOf(filter) to groups)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (nextTask != null && filter == null && !archiveView && !managing) {
            item(key = "focus") {
                FocusBlock(nextTask, now, modifier = Modifier.animateItem()) {
                    onTaskClick(nextTask)
                }
            }
        }
        item(key = "chips") {
            ChipRow(
                categories = categories,
                counts = counts,
                total = groups.size,
                inboxCount = inboxCount,
                archivedCount = archivedCount,
                filter = filter,
                archiveView = archiveView,
                enabled = !managing,
                onFilter = onFilter,
                onArchiveView = onArchiveView
            )
        }
        sections.forEach { (category, list) ->
            if (category != null) {
                item(key = "h_${category.name}") { SectionLabel(category.label, list.size) }
            }
            items(items = list, key = { it.latest.id }) { group ->
                NotificationRow(
                    record = group.latest,
                    count = group.totalCount,
                    selecting = managing,
                    selected = group.latest.id in selectedIds,
                    onClick = {
                        if (managing) onToggleSelect(group.latest)
                        else onRecordClick(group.latest, group.redundantIds)
                    },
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
    inboxCount: Int,
    archivedCount: Int,
    filter: String?,
    archiveView: Boolean,
    enabled: Boolean,
    onFilter: (String?) -> Unit,
    onArchiveView: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Chip(
            label = if (archiveView) "收件箱" else "全部",
            count = if (archiveView) inboxCount else total,
            isSelected = filter == null && !archiveView,
            enabled = enabled
        ) { onFilter(null) }
        // 归档紧跟在「全部」后面，否则会滚到分类胶囊之外，用户找不到
        if (archivedCount > 0 || archiveView) {
            Chip("归档", archivedCount, archiveView, enabled) { onArchiveView(true) }
        }
        categories.forEach { category ->
            Chip(category.label, counts[category.name] ?: 0, filter == category.name && !archiveView, enabled) {
                onFilter(category.name)
            }
        }
    }
}

@Composable
private fun Chip(
    label: String,
    count: Int,
    isSelected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .clip(shape)
            .then(
                if (isSelected) Modifier.background(MaterialTheme.colorScheme.onBackground.copy(alpha = alpha))
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha), shape)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = (if (isSelected) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = (if (isSelected) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha)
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
    selecting: Boolean = false,
    selected: Boolean = false,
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f)
                else androidx.compose.ui.graphics.Color.Transparent
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (selecting) {
                SelectionMark(selected)
                Spacer(Modifier.width(12.dp))
            }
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

/** 多选勾选框：未选是发丝方框，选中是实心墨块加一道白勾 */
@Composable
private fun SelectionMark(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.onBackground)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Canvas(modifier = Modifier.size(12.dp)) {
                val w = size.width
                val h = size.height
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.12f, h * 0.52f),
                    end = Offset(w * 0.42f, h * 0.82f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.42f, h * 0.82f),
                    end = Offset(w * 0.88f, h * 0.2f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
