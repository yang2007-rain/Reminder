package com.yang.reminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.text.TaskSummary
import com.yang.reminder.time.DeadlineText
import com.yang.reminder.ui.theme.LocalTones
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val DAY = 86_400_000L

/**
 * 待办：按「今天 / 明天 / 更晚 / 今天完成」分组，
 * 每组一张卡。完成项不再用正文色，划线 + 灰字，一眼能跳过。
 */
@Composable
fun TaskTab(
    tasks: List<TaskEntity>,
    done: List<TaskEntity>,
    now: Long,
    onTaskDone: (TaskEntity) -> Unit,
    onTaskUndo: (TaskEntity) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    if (tasks.isEmpty() && done.isEmpty()) {
        EmptyState("暂时没有待办。通知里出现「截止 / 到期 / 提交」这类时间点时，会自动变到这里。")
        return
    }

    val today = remember(now) { startOfToday(now) }
    val buckets = remember(tasks, today) {
        listOf(
            "今天" to tasks.filter { it.dueAt < today + DAY },
            "明天" to tasks.filter { it.dueAt >= today + DAY && it.dueAt < today + 2 * DAY },
            "更晚" to tasks.filter { it.dueAt >= today + 2 * DAY }
        ).filter { it.second.isNotEmpty() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        buckets.forEach { (label, list) ->
            item(key = "h_$label") { SectionHeader(label, list.size) }
            itemsIndexed(items = list, key = { _, task -> task.id }) { index, task ->
                TaskRow(
                    task = task,
                    now = now,
                    index = index,
                    size = list.size,
                    onDone = { onTaskDone(task) },
                    onClick = { onTaskClick(task) },
                    modifier = Modifier.animateItem()
                )
            }
        }
        if (done.isNotEmpty()) {
            item(key = "h_done") { SectionHeader("今天完成", done.size) }
            itemsIndexed(items = done, key = { _, task -> "done_${task.id}" }) { index, task ->
                DoneRow(
                    task = task,
                    index = index,
                    size = done.size,
                    onUndo = { onTaskUndo(task) }
                )
            }
        }
    }
}

@Composable
private fun TaskRow(
    task: TaskEntity,
    now: Long,
    index: Int,
    size: Int,
    onDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tones = LocalTones.current
    val overdue = task.dueAt <= now
    val soon = !overdue && task.dueAt - now <= 2 * 60 * 60 * 1000L
    val urgent = overdue || soon
    val countdown = remember(task.dueAt, now) {
        val raw = DeadlineText.countdown(task.dueAt, now)
        if (raw.startsWith("剩")) "还$raw" else raw
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(groupShape(index, size))
            .background(tones.card)
    ) {
        if (index > 0) {
            RowDivider(startIndent = 16.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .background(tones.fill)
                )
            }
            Spacer(Modifier.width(2.dp))
            Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                Text(
                    remember(task.title, task.detail, task.sourceAppName) {
                        TaskSummary.headline(task.title, task.detail, task.sourceAppName)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        countdown,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (urgent) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val source = task.sourceAppName
                    if (!source.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text("·", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            source,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneRow(task: TaskEntity, index: Int, size: Int, onUndo: () -> Unit) {
    val tones = LocalTones.current
    val doneText = remember(task.doneAt) {
        task.doneAt?.let {
            "今天 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) + " 完成"
        } ?: "已完成"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(groupShape(index, size))
            .background(tones.card)
    ) {
        if (index > 0) {
            RowDivider(startIndent = 16.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(tones.fill),
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(Glyph.Check, MaterialTheme.colorScheme.onSurfaceVariant, 13.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    remember(task.title, task.detail, task.sourceAppName) {
                        TaskSummary.headline(task.title, task.detail, task.sourceAppName)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = TextDecoration.LineThrough
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    doneText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onUndo)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("撤销", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

private fun startOfToday(now: Long): Long {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = now
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    return calendar.timeInMillis
}
