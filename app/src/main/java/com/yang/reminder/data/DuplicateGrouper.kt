package com.yang.reminder.data

import java.util.Locale

/**
 * 把内容相同的通知折叠成一条。
 *
 * 库里仍然逐条保存（保留时间、来源、状态栏 key，便于追溯和反向清除），
 * 折叠只发生在展示层：同包名 + 同标题 + 同正文视为一组，组内展示最新一条，
 * 计数为组内所有记录的 hitCount 之和。
 */
data class NotificationGroup(val records: List<NotificationRecord>) {

    /** 组内最新的一条，列表展示与编辑都以它为准 */
    val latest: NotificationRecord get() = records.first()

    /** 展示用的条数：包含采集服务在 20 秒窗口内合并过的次数 */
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

    /** 折叠键：包名 + 标题 + 展示正文，忽略大小写与首尾空白 */
    fun keyOf(record: NotificationRecord): String = listOf(
        record.packageName,
        record.title,
        record.displayText
    ).joinToString("\u0000") { it.trim().lowercase(Locale.ROOT) }

    /** 一键清理要删掉的全部 id（每组除最新一条） */
    fun redundantIds(groups: List<NotificationGroup>): List<Long> =
        groups.flatMap { it.redundantIds }
}
