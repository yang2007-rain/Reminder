package com.yang.reminder.data

/**
 * 手动编辑的落库规则。抽成纯函数，界面只负责收集输入，
 * 这样“编辑后字段到底变成什么”可以被单测覆盖。
 */
object Editing {

    /**
     * 通知编辑：标题与正文去掉首尾空白；正文写回 text 并把 bigText 清空，
     * 否则列表会继续显示原始大文本，看起来像没改成功。
     */
    fun applyRecordEdit(
        record: NotificationRecord,
        title: String,
        body: String,
        category: String,
        importance: Int
    ): NotificationRecord = record.copy(
        title = title.trim(),
        text = body.trim(),
        bigText = null,
        category = category,
        importance = importance
    )

    /** 待办编辑：只允许改标题与截止时间，状态、提前量、来源都保持原样 */
    fun applyTaskEdit(task: TaskEntity, title: String, dueAt: Long): TaskEntity =
        task.copy(title = title.trim(), dueAt = dueAt)
}
