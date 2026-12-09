package com.yang.reminder

import com.yang.reminder.time.DeadlineParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class DeadlineParserTest {

    private val base = LocalDateTime.of(2026, 12, 9, 10, 0)

    @Test
    fun `absolute date already passed rolls to next year`() {
        val parsed = DeadlineParser.parse("8月12日 前提交实验报告，逾期不再接收", base)
        assertEquals(LocalDateTime.of(2027, 8, 12, 23, 59), parsed?.at)
    }

    @Test
    fun `relative day with afternoon time`() {
        val parsed = DeadlineParser.parse("明天下午3点前提交", base)
        assertEquals(LocalDateTime.of(2026, 12, 10, 15, 0), parsed?.at)
    }

    @Test
    fun `limited duration counts from now`() {
        val parsed = DeadlineParser.parse("限时3小时，全场5折", base)
        assertEquals(LocalDateTime.of(2026, 12, 9, 13, 0), parsed?.at)
    }

    @Test
    fun `weekday with clock time`() {
        val parsed = DeadlineParser.parse("本周五 18:00 截止", base)
        assertEquals(LocalDateTime.of(2026, 12, 11, 18, 0), parsed?.at)
    }

    @Test
    fun `bare time only counts when action word present`() {
        assertEquals(LocalDateTime.of(2026, 12, 9, 15, 0), DeadlineParser.parse("下午3点截止", base)?.at)
        assertNull(DeadlineParser.parse("限时满减，全场5折", base))
    }
}
