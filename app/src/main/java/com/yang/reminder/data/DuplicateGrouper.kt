package com.yang.reminder.data

import java.util.Locale

/**
 * 把同一会话 / 同一来源的通知折叠成一条。
 *
 * 折叠键改成「包名 + 标题」：聊天类 App 每条消息正文都不同，
 * 若把正文也算进键里几乎永远折不起来。正文只用于展示，
 * 组内保留最新一条，计数按 hitCount 累加。
 */
data class NotificationGroup(val records: List<NotificationRecord>) {

    /** 组内最新的一条，列表展示与编辑都以它为准 */
    val latest: NotificationRecord get() = records.first()

    /** 展示用的条数：包含采集服务合并过的次数 */
    val totalCount: Int get() = records.sumOf { it.hitCount }

    /** 除最新一条以外的记录 id，一键清理时删掉它们 */
    val redundantIds: List<Long> get() = records.drop(1).map { it.id }

    val isCollapsed: Boolean get() = records.size > 1
}

object DuplicateGrouper {

    fun group(records: List<NotificationRecord>): List<NotificationGroup> {
        if (records.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<String, MutableList<NotificationRecord>>()
        records.forEach { record ->
            buckets.getOrPut(keyOf(record)) { mutableListOf() }.add(record)
        }
        return buckets.values.map { rows ->
            NotificationGroup(rows.sortedByDescending { it.postedAt })
        }.sortedWith(
            compareByDescending<NotificationGroup> { it.latest.importance }
                .thenByDescending { it.latest.postedAt }
        )
    }

    /**
     * 折叠键：包名 + 标题，忽略大小写与首尾空白。
     * 标题为空时退化到正文，避免所有无标题通知挤成一坨。
     */
    fun keyOf(record: NotificationRecord): String {
        val label = record.title.trim().ifBlank { record.displayText.trim() }
        return (record.packageName.trim().lowercase(Locale.ROOT)) +
            "\u0000" + label.lowercase(Locale.ROOT)
    }

    /** 一键清理要删掉的全部 id（每组除最新一条） */
    fun redundantIds(groups: List<NotificationGroup>): List<Long> =
        groups.flatMap { it.redundantIds }

    /**
     * 多选时把折叠组整体展开：选中一条就等于选中它所在的整组，
     * 否则删掉组的首条后会留下同会话的残片。
     */
    fun expandSelection(
        groups: List<NotificationGroup>,
        selectedLatestIds: Set<Long>
    ): List<Long> = groups
        .filter { it.latest.id in selectedLatestIds }
        .flatMap { listOf(it.latest.id) + it.redundantIds }
}
