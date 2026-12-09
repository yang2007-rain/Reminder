package com.yang.reminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTest {

    private fun record() = NotificationRecord(
        id = 1L,
        sbnKey = "key",
        packageName = "com.example.app",
        appName = "示例应用",
        title = "标题\"带引号\"",
        text = "多行\n正文\t与制表符",
        category = "TODO",
        postedAt = 1_700_000_000_000L,
        capturedAt = 1_700_000_000_000L,
        importance = 2,
        hitCount = 3
    )

    private fun task() = TaskEntity(
        id = 2L,
        title = "提交作业",
        detail = "明天 15:00 前",
        sourcePackage = "com.example.app",
        sourceAppName = "示例应用",
        dueAt = 1_700_100_000_000L,
        createdAt = 1_700_000_000_000L,
        leadMinutes = 30,
        deadlineText = "明天下午3点"
    )

    @Test
    fun `导出包含通知与待办两段`() {
        val json = Export.toJson(listOf(record()), listOf(task()), 1_700_000_000_000L)
        assertTrue(json.contains("\"notifications\": ["))
        assertTrue(json.contains("\"tasks\": ["))
        assertTrue(json.contains("\"title\": \"提交作业\""))
        assertTrue(json.contains("\"hitCount\": 3"))
    }

    @Test
    fun `引号与换行被正确转义`() {
        val json = Export.toJson(listOf(record()), emptyList(), 1_700_000_000_000L)
        assertTrue(json.contains("\\\"带引号\\\""))
        assertTrue(json.contains("\\n"))
        assertTrue(json.contains("\\t"))
    }

    @Test
    fun `运行时没有未转义的裸换行落进字符串`() {
        val value = Export.quote("a\nb")
        assertEquals("\"a\\nb\"", value)
    }

    @Test
    fun `空仓库也能导出合法结构`() {
        val json = Export.toJson(emptyList(), emptyList(), 1_700_000_000_000L)
        assertTrue(json.contains("\"notifications\": []"))
        assertTrue(json.contains("\"tasks\": []"))
        assertTrue(json.trimEnd().endsWith("}"))
    }

    @Test
    fun `文件名按时间戳生成`() {
        assertTrue(Export.fileName(1_700_000_000_000L).startsWith("Reminder-"))
        assertTrue(Export.fileName(1_700_000_000_000L).endsWith(".json"))
    }

    @Test
    fun `归档状态写进导出`() {
        val inbox = Export.toJson(listOf(record()), emptyList(), 1_700_000_000_000L)
        assertTrue(inbox.contains("\"archived\": false"))

        val archived = Export.toJson(
            listOf(record().copy(archivedAt = 1_700_000_500_000L)),
            emptyList(),
            1_700_000_000_000L
        )
        assertTrue(archived.contains("\"archived\": true"))
    }
}
