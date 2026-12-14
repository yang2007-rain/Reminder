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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yang.reminder.classify.NotifCategory
import com.yang.reminder.classify.NotificationScorer
import com.yang.reminder.data.DuplicateGrouper
import com.yang.reminder.data.NotificationGroup
import com.yang.reminder.data.NotificationRecord
import com.yang.reminder.data.TaskEntity
import com.yang.reminder.text.TaskSummary
import com.yang.reminder.ui.theme.LocalTones
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 收件箱：账本式倒计时 → 分类胶囊 → 分组卡片列表。
 * 归档不再是一枚胶囊，它是底部第三个标签页。
 */
@Composable
fun InboxTab(
    records: List<NotificationRecord>,
    filter: String?,
    onFilter: (String?) -> Unit,
    showArchive: Boolean,
    focusTasks: List<TaskEntity>,
    now: Long,
    listenerEnabled: Boolean,
    searching: Boolean,
    managing: Boolean,
    selectedIds: Set<Long>,
    onRecordClick: (NotificationRecord, List<Long>) -> Unit,
    onToggleSelect: (NotificationRecord) -> Unit,
    onTaskClick: (TaskEntity) -> Unit
) {
    val groups = remember(records) { DuplicateGrouper.group(records) }
    val counts = remember(groups) { groups.groupingBy { it.latest.category }.eachCount() }
    val categories = remember(counts) { NotifCategory.entries.filter { counts[it.name] != null } }
    val sections: List<Pair<NotifCategory?, List<NotificationGroup>>> = remember(groups, filter) {
        if (filter == null) {
            NotifCategory.entries
                .map { category ->
                    category to groups.filter { it.latest.category == category.name }
                }
                .filter { it.second.isNotEmpty() }
                .map { (category, list) -> category as NotifCategory? to list }
        } else {
            val category = runCatching { NotifCategory.valueOf(filter) }.getOrNull()
            listOf(category to groups.filter { it.latest.category == filter })
        }
    }

    if (groups.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ChipRow(
                categories = emptyList(),
                counts = emptyMap(),
                selected = filter,
                enabled = false,
                onFilter = onFilter
            )
            Column(modifier = Modifier.weight(1f)) {
                EmptyState(
                    when {
                        showArchive -> "归档里还没有内容。收件箱里处理完的通知归档后会收在这里。"
                        searching -> "没有匹配的通知。换个词试试。"
                        listenerEnabled -> "已就绪，等一条通知进来"
                        else -> "授权之后，这里会出现捕获到的通知"
                    }
                )
            }
        }
        return
    }

    // 每次切换分类 / 进入归档页都从顶部开始，避免「倒计时块被滚走」的错觉
    val listState = remember(showArchive, filter) { LazyListState() }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (focusTasks.isNotEmpty() && filter == null && !showArchive && !managing) {
            item(key = "focus") {
                FocusCarousel(
                    tasks = focusTasks,
                    now = now,
                    onTaskClick = onTaskClick,
                    modifier = Modifier.animateItem()
                )
            }
        }
        item(key = "chips") {
            ChipRow(
                categories = categories,
                counts = counts,
                selected = filter,
                enabled = !managing,
                onFilter = onFilter
            )
        }
        sections.forEach { (category, list) ->
            item(key = "h_${category?.name ?: "all"}") {
                SectionHeader(category?.label ?: "全部", list.size)
            }
            itemsIndexed(items = list, key = { _, group -> group.latest.id }) { index, group ->
                NotificationRow(
                    record = group.latest,
                    count = group.totalCount,
                    now = now,
                    index = index,
                    size = list.size,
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

/**
 * 主页最醒目的那块。多条待办时横向分页，一次一屏，底部一排小指示点。
 *
 * 不做「露出下一张边缘」的卡片栈：大数字是这一屏唯一的视觉锚点，
 * 一旦被缩窄就散了，所以每页都满宽。
 */
@Composable
private fun FocusCarousel(
    tasks: List<TaskEntity>,
    now: Long,
    onTaskClick: (TaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { tasks.size })

    // 待办被完成 / 删除后页码可能越界，拉回最后一页
    LaunchedEffect(tasks.size) {
        if (pagerState.currentPage > tasks.lastIndex && tasks.isNotEmpty()) {
            pagerState.scrollToPage(tasks.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val task = tasks[page]
            FocusCard(task = task, now = now, onClick = { onTaskClick(task) })
        }
        if (tasks.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .semantics {
                        contentDescription = "共 ${tasks.size} 条待办，当前第 ${pagerState.currentPage + 1} 条，左右滑动切换"
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(tasks.size) { index ->
                    val active = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(5.dp)
                            .width(if (active) 16.dp else 5.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
        }
    }
}

/**
 * 账本式倒计时：一行里「还剩 2 小时 14 分」，数字大、单位小，
 * 下面一条会随进度缩短的走时线；再下面才是「要做的事」，来源退到最后一行。
 */
@Composable
private fun FocusCard(
    task: TaskEntity,
    now: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val diff = task.dueAt - now
    val overdue = diff < 0
    val urgent = overdue || diff <= 2 * 60 * 60 * 1000L
    val accent = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    val minutes = kotlin.math.abs(diff) / 60_000L
    val parts: List<Pair<String, Boolean>> = when {
        minutes < 1L -> listOf("不到" to false, "1" to true, "分钟" to false)
        minutes < 60L -> listOf(minutes.toString() to true, "分钟" to false)
        minutes < 60L * 24 -> listOf(
            (minutes / 60).toString() to true, "小时" to false,
            (minutes % 60).toString() to true, "分" to false
        )
        else -> listOf(
            (minutes / (60 * 24)).toString() to true, "天" to false,
            ((minutes % (60 * 24)) / 60).toString() to true, "小时" to false
        )
    }
    val dueText = remember(task.dueAt, now) { dueLabel(task.dueAt, now) }
    val fraction = remember(task.createdAt, task.dueAt, now) {
        val span = task.dueAt - task.createdAt
        if (span <= 0L) 1f else ((now - task.createdAt).toFloat() / span.toFloat()).coerceIn(0.04f, 1f)
    }
    // 主角是「要做的事」，不是发通知的那个 App
    val headline = remember(task.title, task.detail, task.sourceAppName) {
        TaskSummary.headline(task.title, task.detail, task.sourceAppName)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                if (overdue) "已 逾 期" else "接 下 来",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                "截止 $dueText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Text(
                if (overdue) "超过" else "还剩",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline()
            )
            Spacer(Modifier.width(6.dp))
            parts.forEach { (text, isNumber) ->
                Text(
                    text,
                    style = if (isNumber) MaterialTheme.typography.displayLarge
                    else MaterialTheme.typography.bodyLarge,
                    color = if (isNumber) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline()
                )
                Spacer(Modifier.width(if (isNumber) 5.dp else 4.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            headline,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 44.dp)
        )
        Spacer(Modifier.height(3.dp))
        val meta = buildString {
            val source = task.sourceAppName
            if (!source.isNullOrBlank()) append(source)
            if (!task.deadlineText.isNullOrBlank()) {
                if (isNotEmpty()) append(" · ")
                append("识别自「${task.deadlineText}」")
            }
        }
        if (meta.isNotBlank()) {
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 分类胶囊：视觉 32dp 高，外层 44dp 命中区 */
@Composable
private fun ChipRow(
    categories: List<NotifCategory>,
    counts: Map<String, Int>,
    selected: String?,
    enabled: Boolean,
    onFilter: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Chip("全部", counts.values.sum(), selected == null, enabled) { onFilter(null) }
        categories.forEach { category ->
            Chip(category.label, counts[category.name] ?: 0, selected == category.name, enabled) {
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
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tones = LocalTones.current
    val alpha = if (enabled) 1f else 0.4f
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (isSelected) Modifier.background(MaterialTheme.colorScheme.onBackground.copy(alpha = alpha))
                    else Modifier
                        .background(tones.card.copy(alpha = alpha))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha), RoundedCornerShape(16.dp))
                )
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) tones.card.copy(alpha = alpha)
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = (if (isSelected) tones.card else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha * 0.75f)
            )
        }
    }
}

/**
 * 通知行：塞进「一张卡」里的一行。
 * 重要度不再只靠一个彩色圆点——紧急项多一个「紧急」文字标，红色只留给时间紧。
 */
@Composable
private fun NotificationRow(
    record: NotificationRecord,
    count: Int,
    now: Long,
    index: Int,
    size: Int,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tones = LocalTones.current
    val urgent = record.importance == NotificationScorer.IMPORTANCE_HIGH
    val low = record.importance == NotificationScorer.IMPORTANCE_LOW
    val timeText = remember(record.postedAt, now) { timeLabel(record.postedAt, now) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(groupShape(index, size))
            .background(if (selected) tones.fill else tones.card)
    ) {
        if (index > 0) {
            RowDivider(startIndent = if (selecting) 112.dp else 78.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 13.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (selecting) {
                SelectionCircle(selected, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.width(12.dp))
            }
            AppIcon(pkg = record.packageName, fallback = record.appName, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        record.appName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (urgent) {
                        Spacer(Modifier.width(6.dp))
                        UrgentTag()
                    }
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
                    Spacer(Modifier.height(3.dp))
                    Text(
                        record.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val body = record.displayText
                if (body.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (low) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 紧急标：文字 + 描边，颜色只是辅助，读屏也能读到「紧急」 */
@Composable
private fun UrgentTag() {
    Box(
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            "紧急",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.6.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.error
        )
    }
}

/* ---------------------------- 时间文案 ---------------------------- */

private fun startOfDay(at: Long): Long {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = at
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    return calendar.timeInMillis
}

/** 今天 / 昨天 / 08-21，比裸时间戳好扫 */
internal fun timeLabel(at: Long, now: Long): String {
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
    val today = startOfDay(now)
    return when {
        at >= today -> "今天 $clock"
        at >= today - 86_400_000L -> "昨天 $clock"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(at))
    }
}

/** 截止文案：今天 18:00 / 明天 09:00 / 12-14 18:00 */
internal fun dueLabel(dueAt: Long, now: Long): String {
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(dueAt))
    val today = startOfDay(now)
    return when {
        dueAt in today until today + 86_400_000L -> "今天 $clock"
        dueAt in (today + 86_400_000L) until (today + 2 * 86_400_000L) -> "明天 $clock"
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(dueAt))
    }
}
