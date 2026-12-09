package com.yang.reminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 一条被捕获的通知。
 *
 * importance: 0 = 低，1 = 中，2 = 高（由启发式打分给出，后续替换为规则 + 行为学习）
 * hitCount: 同一内容在短时间内重复出现时累加，而不是重复插入
 * sbnKey: 系统通知的 key，用于从状态栏反向清除
 */
@Entity(tableName = "notifications")
data class NotificationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sbnKey: String? = null,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val bigText: String? = null,
    val category: String,
    val groupKey: String? = null,
    val postedAt: Long,
    val capturedAt: Long,
    val importance: Int,
    val hitCount: Int = 1,
    /** 移入归档的时刻；null 表示还在收件箱 */
    val archivedAt: Long? = null,
    /** 软删除时刻：先隐藏、可撤销，超时后真删；null 表示未删除 */
    val deletedAt: Long? = null
) {
    val isArchived: Boolean get() = archivedAt != null

    /** 列表展示用的正文：优先大文本 */
    val displayText: String get() = bigText?.takeIf { it.isNotBlank() } ?: text
}
