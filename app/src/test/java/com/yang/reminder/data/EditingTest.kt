package com.yang.reminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditingTest {

    private fun record() = NotificationRecord(
        id = 7L,
        sbnKey = "0|com.example.app|1|null|11",
        packageName = "com.example.app",
        appName = "示例应用",
        title = "原始标题",
        text = "原始正文",
        bigText = "一段很长的大文本，默认优先展示",
        category = "OTHER",
        groupKey = "g1",
        postedAt = 1_000L,
        capturedAt = 2_000L,
        importance = 1,
        hitCount = 3
    )

    @Test
    fun `编辑会去掉标题和正文的首尾空白`() {
        val edited = Editing.applyRecordEdit(
            record = record(),
            title = "  改后的标题  ",
            body = "\n 改后的正文 \n",
            category = "TODO",
            importance = 2
        )
        assertEquals("改后的标题", edited.title)
        assertEquals("改后的正文", edited.text)
    }

    @Test
    fun `编辑清空大文本，列表立即显示新正文`() {
        val edited = Editing.applyRecordEdit(record(), "新标题", "新正文", "OTP", 2)
        assertNull(edited.bigText)
        assertEquals("新正文", edited.displayText)
    }

    @Test
    fun `编辑保留身份字段、时间戳与合并次数`() {
        val edited = Editing.applyRecordEdit(record(), "新标题", "新正文", "OTP", 2)
        assertEquals(7L, edited.id)
        assertEquals("0|com.example.app|1|null|11", edited.sbnKey)
        assertEquals("com.example.app", edited.packageName)
        assertEquals("示例应用", edited.appName)
        assertEquals("g1", edited.groupKey)
        assertEquals(1_000L, edited.postedAt)
        assertEquals(2_000L, edited.capturedAt)
        assertEquals(3, edited.hitCount)
    }

    @Test
    fun `分类与重要度按用户选择写入`() {
        val edited = Editing.applyRecordEdit(record(), "t", "b", "PROMO", 0)
        assertEquals("PROMO", edited.category)
        assertEquals(0, edited.importance)
    }

    @Test
    fun `待办编辑只改标题与截止时间`() {
        val task = TaskEntity(
            id = 11L,
            title = " 作业提醒 ",
            detail = "明天下午3点前提交",
            sourcePackage = "com.example.app",
            sourceAppName = "示例应用",
            dueAt = 5_000L,
            createdAt = 4_000L,
            leadMinutes = 30,
            status = 0,
            deadlineText = "明天 15:00"
        )
        val edited = Editing.applyTaskEdit(task, " 提交作业 ", 9_000L)
        assertEquals("提交作业", edited.title)
        assertEquals(9_000L, edited.dueAt)
        assertEquals(11L, edited.id)
        assertEquals(0, edited.status)
        assertEquals(30, edited.leadMinutes)
        assertEquals("明天下午3点前提交", edited.detail)
        assertEquals("明天 15:00", edited.deadlineText)
    }
}
