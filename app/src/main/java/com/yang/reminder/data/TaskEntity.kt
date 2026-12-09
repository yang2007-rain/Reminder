package com.yang.reminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 从通知里抽取出来的待办项 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val detail: String,
    val sourcePackage: String?,
    val sourceAppName: String?,
    val dueAt: Long,
    val createdAt: Long,
    val leadMinutes: Int = 30,
    /** 0 = 待办，1 = 已完成，2 = 已忽略 */
    val status: Int = 0,
    val remindedAt: Long? = null,
    val deadlineText: String? = null,
    /** 勾选完成的时刻，用于「最近完成」列表排序和撤销 */
    val doneAt: Long? = null,
    /** 提醒所依据的分类，用于按类调整提前量 */
    val category: String? = null
)
