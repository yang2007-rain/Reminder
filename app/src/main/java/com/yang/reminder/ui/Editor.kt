package com.yang.reminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.data.Editing
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.ui.theme.LocalTones
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

/* ---------------------------- 共用小件 ---------------------------- */

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 2.dp)
    )
}

/** 无边框输入：只有一条底线，靠光标和文字本身提示可编辑 */
@Composable
private fun MinimalField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    singleLine: Boolean = false,
    minLines: Int = 1
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                singleLine = singleLine,
                minLines = if (singleLine) 1 else minLines,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
        }
        Hairline()
    }
}

@Composable
fun SelectChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .then(
                    if (isSelected) Modifier.background(MaterialTheme.colorScheme.onBackground)
                    else Modifier.background(LocalTones.current.card)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                )
                .padding(horizontal = 13.dp, vertical = 7.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) LocalTones.current.card
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 14.dp)
            .width(36.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun SheetActions(
    deleteLabel: String,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            deleteLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .clickable(onClick = onDelete)
                .padding(vertical = 10.dp, horizontal = 4.dp)
        )
        Spacer(Modifier.weight(1f))
        Text(
            "取消",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable(onClick = onCancel)
                .padding(vertical = 10.dp, horizontal = 8.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            "保存",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .clickable(onClick = onSave)
                .padding(vertical = 10.dp, horizontal = 4.dp)
        )
    }
}

/* ---------------------------- 通知编辑 ---------------------------- */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordSheet(
    record: NotificationRecord,
    duplicateIds: List<Long> = emptyList(),
    archived: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (NotificationRecord) -> Unit,
    onDelete: (List<Long>) -> Unit,
    onArchiveToggle: (Boolean) -> Unit = {},
    onOpenApp: (() -> Unit)? = null
) {
    val foldedCount = duplicateIds.size + 1
    var title by remember(record.id) { mutableStateOf(record.title) }
    var body by remember(record.id) { mutableStateOf(record.displayText) }
    var category by remember(record.id) { mutableStateOf(record.category) }
    var importance by remember(record.id) { mutableIntStateOf(record.importance) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeText = remember(record.postedAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(record.postedAt))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { SheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp)
                .navigationBarsPadding()
        ) {
            Text(
                record.appName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append(timeText)
                    append(" · ")
                    append(record.packageName)
                    if (foldedCount > 1) append(" · 折叠 $foldedCount 条重复")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))

            // 跳转：带着原通知的 PendingIntent 回去，落在用户点通知时本来会去的那个页面
            if (onOpenApp != null) {
                val tones = LocalTones.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.onBackground)
                        .clickable(onClick = onOpenApp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(pkg = record.packageName, fallback = record.appName, size = 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "在 ${record.appName} 中打开",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tones.card,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    GlyphIcon(Glyph.Chevron, tones.card, 16.dp)
                }
                Spacer(Modifier.height(18.dp))
            }

            FieldLabel("标题")
            MinimalField(value = title, onValueChange = { title = it }, singleLine = true)

            Spacer(Modifier.height(14.dp))
            FieldLabel("正文")
            MinimalField(value = body, onValueChange = { body = it }, minLines = 3)

            Spacer(Modifier.height(18.dp))
            FieldLabel("分类")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotifCategory.entries.forEach { c ->
                    SelectChip(c.label, category == c.name) { category = c.name }
                }
            }
            if (category != record.category) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "保存后会记住：${record.appName} 以后默认归到「${NotifCategory.valueOf(category).label}」，可在设置里清空",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))
            FieldLabel("重要度")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2 to "高", 1 to "中", 0 to "低").forEach { (value, label) ->
                    SelectChip(label, importance == value) { importance = value }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LocalTones.current.fill)
                    .clickable { onArchiveToggle(!archived) }
                    .padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlyphIcon(Glyph.Archive, MaterialTheme.colorScheme.onSurfaceVariant, 20.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (archived) "移出归档，放回收件箱" else "归档这条，之后还能翻回来",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                GlyphIcon(Glyph.Chevron, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp)
            }

            Spacer(Modifier.height(20.dp))
            SheetActions(
                deleteLabel = if (foldedCount > 1) "删除这 $foldedCount 条" else "删除这条",
                onDelete = { onDelete(listOf(record.id) + duplicateIds) },
                onCancel = onDismiss,
                onSave = {
                    onSave(
                        Editing.applyRecordEdit(
                            record = record,
                            title = title,
                            body = body,
                            category = category,
                            importance = importance
                        )
                    )
                }
            )
        }
    }
}

/* ---------------------------- 待办编辑 ---------------------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskSheet(
    task: TaskEntity,
    onDismiss: () -> Unit,
    onSave: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit
) {
    val zone = remember { ZoneId.systemDefault() }
    var title by remember(task.id) { mutableStateOf(task.title) }
    var dueAt by remember(task.id) { mutableLongStateOf(task.dueAt) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val dueText = remember(dueAt) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(dueAt))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { SheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp)
                .navigationBarsPadding()
        ) {
            Spacer(Modifier.height(8.dp))
            FieldLabel("标题")
            MinimalField(value = title, onValueChange = { title = it }, singleLine = true)

            Spacer(Modifier.height(18.dp))
            FieldLabel("截止时间")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDate = true }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    dueText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "修改",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Hairline()

            if (!task.deadlineText.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "识别自「${task.deadlineText}」",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "提醒：截止前 ${task.leadMinutes} 分钟，22:00–08:00 顺延到次日 08:00",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))
            SheetActions(
                deleteLabel = "删除待办",
                onDelete = { onDelete(task) },
                onCancel = onDismiss,
                onSave = { onSave(Editing.applyTaskEdit(task, title, dueAt)) }
            )
        }
    }

    if (showDate) {
        val initialUtc = remember(dueAt) {
            Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val dateState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked: LocalDate? = dateState.selectedDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    if (picked != null) {
                        val time = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalTime()
                        dueAt = LocalDateTime.of(picked, time).atZone(zone).toInstant().toEpochMilli()
                    }
                    showDate = false
                    showTime = true
                }) { Text("下一步") }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("取消") }
            }
        ) {
            DatePicker(
                state = dateState,
                title = {
                    Text(
                        "选择截止日期",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                    )
                }
            )
        }
    }

    if (showTime) {
        val currentTime = remember(dueAt) { Instant.ofEpochMilli(dueAt).atZone(zone).toLocalTime() }
        val timeState = rememberTimePickerState(
            initialHour = currentTime.hour,
            initialMinute = currentTime.minute,
            is24Hour = true
        )
        Dialog(onDismissRequest = { showTime = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    TimePicker(state = timeState)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showTime = false }) { Text("取消") }
                        TextButton(onClick = {
                            val date = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
                            dueAt = LocalDateTime.of(date, java.time.LocalTime.of(timeState.hour, timeState.minute))
                                .atZone(zone).toInstant().toEpochMilli()
                            showTime = false
                        }) { Text("确定") }
                    }
                }
            }
        }
    }
}
