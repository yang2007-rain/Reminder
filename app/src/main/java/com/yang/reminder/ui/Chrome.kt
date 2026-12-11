package com.yang.reminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yang.reminder.ui.theme.LocalTones

/* ---------------------------- 顶栏 ---------------------------- */

/** 顶栏「⋯」里的一项 */
data class HeaderAction(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * 大标题 + 一行上下文 + 右侧动作。
 * 普通态：管理 / ⋯；管理态：全选 / 完成。
 */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    managing: Boolean = false,
    selectedCount: Int = 0,
    allSelected: Boolean = false,
    canManage: Boolean = false,
    onManage: () -> Unit = {},
    onToggleAll: () -> Unit = {},
    onDone: () -> Unit = {},
    overflow: List<HeaderAction> = emptyList()
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (managing) "已选 $selectedCount 项" else title,
                style = if (managing) MaterialTheme.typography.headlineSmall
                else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (managing) "点按通知可继续加选" else subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (managing) {
            TextAction(if (allSelected) "取消全选" else "全选", onClick = onToggleAll)
            TextAction("完成", emphasized = true, onClick = onDone)
        } else {
            if (canManage) TextAction("管理", onClick = onManage)
            if (overflow.isNotEmpty()) {
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                        GlyphIcon(Glyph.More, MaterialTheme.colorScheme.onBackground, 24.dp)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = LocalTones.current.card
                    ) {
                        overflow.forEach { action ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        action.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (action.enabled) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                                },
                                enabled = action.enabled,
                                onClick = {
                                    menuOpen = false
                                    action.onClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 文字动作：视觉上只是一个词，命中区足 44dp（HIG 移动端默认值） */
@Composable
private fun TextAction(label: String, emphasized: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

/* ---------------------------- 底部标签栏 ---------------------------- */

data class TabSpec(val label: String, val glyph: Glyph, val badge: Int = 0)

@Composable
fun BottomTabBar(selected: Int, tabs: List<TabSpec>, onSelect: (Int) -> Unit) {
    val tones = LocalTones.current
    Column {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tones.card)
                .navigationBarsPadding()
                .height(56.dp)
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val tint = if (active) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        GlyphIcon(tab.glyph, tint, 24.dp)
                        if (tab.badge > 0) Badge(tab.badge, Modifier.offset(x = 13.dp, y = (-6).dp))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                        color = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun Badge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(16.dp)
            .widthIn(min = 16.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onBackground)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = LocalTones.current.card
        )
    }
}

/* ---------------------------- 搜索 ---------------------------- */

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, enabled: Boolean = true) {
    val tones = LocalTones.current
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp)
            .height(42.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tones.fill)
            .padding(start = 11.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlyphIcon(Glyph.Search, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha), 18.dp)
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    if (enabled) "搜索标题或正文" else "管理模式中不能搜索",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha * 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(Glyph.Close, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp)
            }
        }
    }
}

/* ---------------------------- 列表 ---------------------------- */

/** 分组小节标题：卡片外的一行「页边注」，字距拉开，计数靠右 */
@Composable
fun SectionHeader(label: String, count: Int? = null, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (count != null) {
            Spacer(Modifier.weight(1f))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 懒加载列表里还原「一张卡」：首行圆上角、末行圆下角、中间切平 */
fun groupShape(index: Int, count: Int, radius: Dp = 16.dp): Shape {
    if (count <= 1) return RoundedCornerShape(radius)
    return when (index) {
        0 -> RoundedCornerShape(topStart = radius, topEnd = radius)
        count - 1 -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        else -> RoundedCornerShape(0.dp)
    }
}

/** 行内分隔线：从文字起始处开始，和图标左边缘对齐 */
@Composable
fun RowDivider(startIndent: Dp = 78.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
fun ListCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LocalTones.current.card),
        content = content
    )
}

/** 多选勾选圈：未选是发丝环，选中是墨色实心 + 白勾 */
@Composable
fun SelectionCircle(selected: Boolean, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.onBackground)
                else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            GlyphIcon(Glyph.Check, LocalTones.current.card, 13.dp)
        }
    }
}

/* ---------------------------- 管理模式底部条 ---------------------------- */

@Composable
fun ManageBar(
    selectedCount: Int,
    archiveLabel: String,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val tones = LocalTones.current
    val enabled = selectedCount > 0
    val alpha = if (enabled) 1f else 0.35f
    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tones.card)
                .navigationBarsPadding()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarAction(archiveLabel, Glyph.Archive, MaterialTheme.colorScheme.onBackground.copy(alpha = alpha), enabled, onArchive)
            Spacer(Modifier.weight(1f))
            BarAction("删除 $selectedCount", Glyph.Trash, MaterialTheme.colorScheme.error.copy(alpha = alpha), enabled, onDelete)
        }
    }
}

@Composable
private fun BarAction(
    label: String,
    glyph: Glyph,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlyphIcon(glyph, color, 20.dp)
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/* ---------------------------- 撤销条 ---------------------------- */

/** 软删除后的反悔窗口：黑底胶囊浮在标签栏上方 */
@Composable
fun UndoBar(text: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onBackground)
            .padding(start = 16.dp, end = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTones.current.card,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                action,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LocalTones.current.card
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
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LocalTones.current.card)
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(3.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
        }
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
