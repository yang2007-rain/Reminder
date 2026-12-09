package com.yang.reminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionTest {

    private val now = 1_790_000_000_000L

    @Test
    fun `清理阈值正好是三十天前`() {
        assertEquals(now - 30L * Retention.DAY_MILLIS, Retention.cutoff(now))
    }

    @Test
    fun `三十一天前的数据算过期`() {
        val capturedAt = now - 31L * Retention.DAY_MILLIS
        assertTrue(capturedAt < Retention.cutoff(now))
    }

    @Test
    fun `二十九天前的数据仍保留`() {
        val capturedAt = now - 29L * Retention.DAY_MILLIS
        assertFalse(capturedAt < Retention.cutoff(now))
    }

    @Test
    fun `恰好卡在三十天边界的记录不会被删`() {
        val capturedAt = through(30)
        assertFalse(capturedAt < Retention.cutoff(now))
    }

    /** 用“当前时间往前推 n 天”构造，避免手算毫秒 */
    private fun through(days: Long): Long = now - days * Retention.DAY_MILLIS
}
