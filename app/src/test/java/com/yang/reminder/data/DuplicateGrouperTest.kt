package com.yang.reminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateGrouperTest {

    private fun record(
        id: Long,
        title: String = "快递已到站",
        text: String = "您的包裹已到菜鸟驿站",
        packageName: String = "com.example.shop",
        postedAt: Long = id * 1_000L,
        hitCount: Int = 1,
        importance: Int = 1
    ) = NotificationRecord(
        id = id,
        sbnKey = "key-$id",
        packageName = packageName,
        appName = "示例应用",
        title = title,
        text = text,
        category = "DELIVERY",
        postedAt = postedAt,
        capturedAt = postedAt,
        importance = importance,
        hitCount = hitCount
    )

    @Test
    fun `同内容的三条折叠成一条，展示最新`() {
        val groups = DuplicateGrouper.group(listOf(record(1), record(2), record(3)))
        assertEquals(1, groups.size)
        assertEquals(3L, groups.first().latest.id)
        assertTrue(groups.first().isCollapsed)
    }

    @Test
    fun `计数是组内 hitCount 之和`() {
        val groups = DuplicateGrouper.group(
            listOf(record(1, hitCount = 2), record(2, hitCount = 3))
        )
        assertEquals(5, groups.first().totalCount)
    }

    @Test
    fun `可清理 id 不包含最新一条`() {
        val groups = DuplicateGrouper.group(listOf(record(1), record(2), record(3)))
        assertEquals(listOf(2L, 1L), groups.first().redundantIds)
    }

    @Test
    fun `同一会话正文不同也折叠成一行`() {
        val groups = DuplicateGrouper.group(
            listOf(
                record(1, title = "张三", text = "在吗"),
                record(2, title = "张三", text = "明天几点"),
                record(3, title = "张三", text = "记得带作业")
            )
        )
        assertEquals(1, groups.size)
        assertEquals("记得带作业", groups.first().latest.displayText)
        assertEquals(3, groups.first().totalCount)
    }

    @Test
    fun `不同包名或不同标题不折叠`() {
        val groups = DuplicateGrouper.group(
            listOf(
                record(1, title = "张三"),
                record(2, title = "张三", packageName = "com.example.other"),
                record(3, title = "李四")
            )
        )
        assertEquals(3, groups.size)
    }

    @Test
    fun `标题为空时退化成正文分桶`() {
        val groups = DuplicateGrouper.group(
            listOf(
                record(1, title = "", text = "一条无标题通知"),
                record(2, title = "", text = "另一条无标题通知")
            )
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun `首尾空白与大小写不影响折叠`() {
        val groups = DuplicateGrouper.group(
            listOf(
                record(1, title = " Promo "),
                record(2, title = "promo")
            )
        )
        assertEquals(1, groups.size)
    }

    @Test
    fun `组按重要度优先、同重要度按时间排序`() {
        val groups = DuplicateGrouper.group(
            listOf(
                record(1, title = "低", importance = 0, postedAt = 9_000L),
                record(2, title = "高", importance = 2, postedAt = 1_000L),
                record(3, title = "中", importance = 1, postedAt = 5_000L)
            )
        )
        assertEquals(listOf("高", "中", "低"), groups.map { it.latest.title })
    }

    @Test
    fun `一键清理的 id 总数等于行数减去组数`() {
        val records = listOf(
            record(1, title = "张三"),
            record(2, title = "张三"),
            record(3, title = "张三"),
            record(4, title = "李四")
        )
        val groups = DuplicateGrouper.group(records)
        assertEquals(records.size - groups.size, DuplicateGrouper.redundantIds(groups).size)
    }

    @Test
    fun `多选一条等于选中整个折叠组`() {
        val records = listOf(
            record(1, title = "张三"),
            record(2, title = "张三"),
            record(3, title = "张三"),
            record(4, title = "李四")
        )
        val groups = DuplicateGrouper.group(records)
        val expanded = DuplicateGrouper.expandSelection(groups, setOf(3L))
        assertEquals(setOf(1L, 2L, 3L), expanded.toSet())
    }

    @Test
    fun `多选跨组时按组展开且不重复`() {
        val records = listOf(
            record(1, title = "张三"),
            record(2, title = "张三"),
            record(4, title = "李四")
        )
        val groups = DuplicateGrouper.group(records)
        val expanded = DuplicateGrouper.expandSelection(groups, setOf(2L, 4L))
        assertEquals(3, expanded.size)
        assertEquals(3, expanded.toSet().size)
    }

    @Test
    fun `空选择不展开出任何 id`() {
        val groups = DuplicateGrouper.group(listOf(record(1)))
        assertTrue(DuplicateGrouper.expandSelection(groups, emptySet()).isEmpty())
    }
}
