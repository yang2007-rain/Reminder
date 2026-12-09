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

    @Test
    fun `营销推送只留三天`() {
        assertEquals(3L, Retention.daysFor("PROMO"))
        val fourDaysOld = now - 4L * Retention.DAY_MILLIS
        assertTrue(fourDaysOld < Retention.cutoffFor("PROMO", now))
        assertFalse(now - 2L * Retention.DAY_MILLIS < Retention.cutoffFor("PROMO", now))
    }

    @Test
    fun `验证码只留一天`() {
        assertEquals(1L, Retention.daysFor("OTP"))
        assertTrue(now - 30L * 60L * 60L * 1000L < Retention.cutoffFor("OTP", now))
        assertFalse(now - 12L * 60L * 60L * 1000L < Retention.cutoffFor("OTP", now))
    }

    @Test
    fun `待办与账单仍是三十天`() {
        assertEquals(30L, Retention.daysFor("TODO"))
        assertEquals(30L, Retention.daysFor("BILL"))
        assertEquals(Retention.cutoff(now), Retention.cutoffFor("TODO", now))
    }

    /** 用“当前时间往前推 n 天”构造，避免手算毫秒 */
    private fun through(days: Long): Long = now - days * Retention.DAY_MILLIS
}
