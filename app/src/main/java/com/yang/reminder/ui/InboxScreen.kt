package com.yang.reminder.ui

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

/** 收件箱：今日焦点 → 分类胶囊 → 按重要度排序的通知行 */
@Composable
fun InboxTab(
    records: List<NotificationRecord>,
    filter: String?,
    onFilter: (String?) -> Unit,
    nextTask: TaskEntity?,
    now: Long,
    listenerEnabled: Boolean,
    searching: Boolean,
    onRecordClick: (NotificationRecord, List<Long>) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    if (records.isEmpty()) {
        EmptyState(
            when {
                searching -> "没有匹配的通知。换个词试试。"
                listenerEnabled -> "已就绪，等一条通知进来"
                else -> "授权之后，这里会出现捕获到的通知"
            }
        )
        return
    }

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
        if (nextTask != null && filter == null) {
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
