package com.yang.reminder.ui

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/* ---------------------------- 顶栏 / 标签栏 / 搜索 ---------------------------- */

@Composable
fun Header(
    notificationCount: Int,
    taskCount: Int,
    promoCount: Int,
    duplicateCount: Int,
    onClear: () -> Unit,
    onClearDuplicates: () -> Unit,
    managing: Boolean = false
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
            // 管理模式里这些一次性的清理动作让位给「全选 / 取消」
            if (!managing && duplicateCount > 0) {
                ActionLink(
                    text = "清理重复 $duplicateCount",
                    emphasized = true,
                    onClick = onClearDuplicates
                )
            }
            if (!managing && promoCount > 0) {
                Spacer(Modifier.height(6.dp))
                ActionLink(
                    text = "清除 $promoCount 条推送",
                    emphasized = false,
                    onClick = onClear
                )
            }
        }
    }
}

/** 固定 28dp 高度的文字动作，避免命中区被 padding 撑到邻行上 */
@Composable
private fun ActionLink(text: String, emphasized: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (emphasized) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun TabBar(
    selected: Int,
    notificationCount: Int,
    taskCount: Int,
    onSelect: (Int) -> Unit,
    onSources: () -> Unit,
    onSettings: () -> Unit,
    managing: Boolean = false,
    selectedCount: Int = 0,
    allSelected: Boolean = false,
    onManage: () -> Unit = {},
    onCancelManage: () -> Unit = {},
    onToggleAll: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        TabItem("收件箱", notificationCount, selected == 0) {
            if (!managing) onSelect(0)
        }
        Spacer(Modifier.width(24.dp))
        TabItem("待办", taskCount, selected == 1) {
            if (!managing) onSelect(1)
        }
        Spacer(Modifier.weight(1f))
        if (managing) {
            Text(
                if (selectedCount > 0) "已选 $selectedCount" else "选择要处理的项",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp, bottom = 6.dp)
            )
            TabAction(if (allSelected) "取消全选" else "全选", onToggleAll)
            Spacer(Modifier.width(4.dp))
            TabAction("完成", onCancelManage)
        } else {
            TabAction("管理", onManage)
            Spacer(Modifier.width(8.dp))
            TabAction("来源", onSources)
            Spacer(Modifier.width(8.dp))
            TabAction("设置", onSettings)
        }
    }
}

/** 标签栏右侧的文字动作：固定 28dp 高度，避免命中区侵入搜索行 */
@Composable
private fun TabAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 底部撤销条：软删除后的 5 秒内可反悔 */
@Composable
fun UndoBar(text: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.surface)
        }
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

/** 搜索框：极简做法，只有一条底线和一个收尾的清除按钮 */
@Composable
fun SearchRow(query: String, onQueryChange: (String) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    if (enabled) "搜索标题或正文" else "管理模式中不能搜索",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f)
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f)
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Text(
                "清除",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 10.dp, top = 4.dp, bottom = 4.dp)
                    .clickable { onQueryChange("") }
            )
        }
        Box(
            modifier = Modifier
                .padding(start = 12.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        )
    }
    Hairline(modifier = Modifier.padding(horizontal = 20.dp))
}

/** 管理模式的底部动作条：归档 / 删除，都按选中条数生效 */
@Composable
fun ManageBar(
    selectedCount: Int,
    archiveLabel: String,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val enabled = selectedCount > 0
    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                archiveLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 1f else 0.35f),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = enabled, onClick = onArchive)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "删除 $selectedCount",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error.copy(alpha = if (enabled) 1f else 0.35f),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = enabled, onClick = onDelete)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

/* ---------------------------- 提示条 / 空状态 ---------------------------- */

@Composable
fun QuietBanner(title: String, body: String, action: String, onAction: () -> Unit) {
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
            Text(
                body, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
fun EmptyState(text: String) {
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
