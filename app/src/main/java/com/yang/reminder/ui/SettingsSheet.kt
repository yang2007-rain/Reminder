package com.yang.reminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yang.reminder.data.Prefs
import com.yang.reminder.ui.theme.LocalTones

/** 设置面板：提前量、日报、导出、渠道、规则重置 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    globalLead: Int,
    todoLead: Int,
    billLead: Int,
    summaryEnabled: Boolean,
    listenerEnabled: Boolean,
    onGlobalLead: (Int) -> Unit,
    onTodoLead: (Int) -> Unit,
    onBillLead: (Int) -> Unit,
    onSummaryToggle: (Boolean) -> Unit,
    onPreviewReminder: () -> Unit,
    onExport: () -> Unit,
    onOpenChannels: () -> Unit,
    onClearRules: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 14.dp)
                    .width(36.dp)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp)
                .navigationBarsPadding()
        ) {
            Text("设置", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(18.dp))

            Label("默认提醒提前量")
            LeadChips(globalLead, allowFollow = false, fallback = Prefs.GLOBAL_LEAD_DEFAULT) { onGlobalLead(it) }
            Caption("到点前多少分钟提醒。夜间 22:00–08:00 的提醒会顺延到次日 08:00。")

            Spacer(Modifier.height(20.dp))
            Label("待办 / 日程类")
            LeadChips(todoLead, allowFollow = true, fallback = globalLead) { onTodoLead(it) }
            Spacer(Modifier.height(14.dp))
            Label("账单 / 交易类")
            LeadChips(billLead, allowFollow = true, fallback = globalLead) { onBillLead(it) }
            Caption("「跟随默认」表示用上面的全局值。只有这两类会自动生成待办。")

            Spacer(Modifier.height(20.dp))
            Label("每日 09:00 汇总")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("开", summaryEnabled) { onSummaryToggle(true) }
                SelectChip("关", !summaryEnabled) { onSummaryToggle(false) }
            }
            Caption("一条通知列出当天要到期的几件事，只在有内容时才发。")

            Spacer(Modifier.height(22.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalTones.current.fill)
            ) {
                ActionRow("预览提醒样式", "立刻发一条带「完成 / 10 分钟后 / 1 小时后」的提醒", onPreviewReminder)
                RowDivider(startIndent = 16.dp)
                ActionRow("通知渠道设置", "决定这条通道是否响铃 / 震动", onOpenChannels)
                RowDivider(startIndent = 16.dp)
                ActionRow("导出 JSON", "把通知台账和待办存成一份文件", onExport)
                RowDivider(startIndent = 16.dp)
                ActionRow("清空学到的分类规则", "回到纯关键词判断", onClearRules)
            }

            Spacer(Modifier.height(18.dp))
            Caption(
                if (listenerEnabled) {
                    "保留策略：营销推送 3 天、验证码 1 天、其余 30 天。验证码入库前已打码，库里没有完整数字。"
                } else {
                    "还没拿到通知使用权，除设置外这里不会产生任何数据。"
                }
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadChips(
    value: Int,
    allowFollow: Boolean,
    fallback: Int,
    onPick: (Int) -> Unit
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (allowFollow) {
            // value <= 0 表示没单独设置
            SelectChip("跟随默认 $fallback", value <= 0) { onPick(-1) }
        }
        Prefs.LEAD_CHOICES.forEach { minutes ->
            SelectChip("$minutes 分钟", value == minutes) { onPick(minutes) }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Caption(text: String) {
    Spacer(Modifier.height(6.dp))
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        GlyphIcon(Glyph.Chevron, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp)
    }
}
