package com.yang.reminder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.time.DeadlineText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 待办：进行中的时间轴 + 今天已完成（可撤销） */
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
        if (done.isNotEmpty()) {
            item(key = "done_label") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "今天完成",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        done.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(items = done, key = { "done_${it.id}" }) { task ->
                DoneRow(task = task, onUndo = { onTaskUndo(task) })
            }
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
                    append(" · 提前 ${task.leadMinutes} 分钟")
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
private fun DoneRow(task: TaskEntity, onUndo: () -> Unit) {
    val doneText = remember(task.doneAt) {
        task.doneAt?.let {
            "完成于 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))
        } ?: "已完成"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = TextDecoration.LineThrough
            )
            Spacer(Modifier.height(3.dp))
            Text(
                doneText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "撤销",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .clickable(onClick = onUndo)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}
