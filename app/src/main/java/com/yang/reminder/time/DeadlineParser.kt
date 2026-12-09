package com.yang.reminder.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 中文截止时间抽取器（M2 第一版规则库）。
 * 只做“能定位到的绝对时间点”，抽不准就不抽，避免把营销文案里的假时间变成待办。
 */
object DeadlineParser {

    data class Parsed(val at: LocalDateTime, val matched: String)

    private val spanRegex = Regex(
        """(?:限时|仅剩|还有|剩余|有效期|有效)\s*[:：]?\s*(\d{1,3})\s*(分钟|小时|天|日)"""
    )
    private val absDateRegex = Regex(
        """(?:(\d{4})\s*[年./-]\s*)?(\d{1,2})\s*[月./-]\s*(\d{1,2})\s*[日号]"""
    )
    private val relDayRegex = Regex("""(今天|今日|明天|明日|后天|大后天)""")
    private val weekRegex = Regex("""(?:本|这|下)?周([一二三四五六日天])""")
    private val timeRegex = Regex(
        """(上午|下午|晚上|中午|凌晨|早上)?\s*(\d{1,2})\s*(?:[:：]\s*(\d{1,2})|点\s*(?:(\d{1,2})\s*分|半)?)"""
    )
    private val durationActionRegex = Regex("""(?:截止|到期|提交|还款|缴纳|报名|开始|结束|过期)""")

    fun parse(text: String, base: LocalDateTime = LocalDateTime.now()): Parsed? {
        if (text.isBlank()) return null
        val body = text.replace('\n', ' ').trim()

        // 1) “限时 3 小时 / 有效期 5 分钟” —— 相对当前时间
        spanRegex.find(body)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            val at = when (m.groupValues[2]) {
                "分钟" -> base.plusMinutes(n.toLong())
                "小时" -> base.plusHours(n.toLong())
                else -> base.plusDays(n.toLong()).withHour(23).withMinute(59)
            }
            return Parsed(at, m.value.trim())
        }

        // 2) 周几（本周/下周/周X）
        weekRegex.find(body)?.let { m ->
            val target = dayOfWeekOf(m.groupValues[1]) ?: return@let
            val time = extractTime(body) ?: LocalTime.of(23, 59)
            var date = base.toLocalDate()
            while (date.dayOfWeek != target) date = date.plusDays(1)
            if (body.contains("下周")) date = date.plusWeeks(1)
            val at = date.atTime(time)
            return Parsed(at, m.value.trim() + " " + time)
        }

        // 3) 绝对日期 8月12日 / 2026-08-12
        absDateRegex.find(body)?.let { m ->
            val year = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull() ?: return@let
            val day = m.groupValues[3].toIntOrNull() ?: return@let
            if (month !in 1..12 || day !in 1..31) return@let
            val time = extractTime(body) ?: LocalTime.of(23, 59)
            var date = LocalDate.of(year ?: base.year, month, day)
            if (year == null && date.isBefore(base.toLocalDate())) date = date.plusYears(1)
            return Parsed(date.atTime(time), m.value.trim() + " " + time)
        }

        // 4) 相对日 今天/明天/后天
        relDayRegex.find(body)?.let { m ->
            val offset = when (m.groupValues[1]) {
                "今天", "今日" -> 0L
                "明天", "明日" -> 1L
                "后天" -> 2L
                else -> 3L
            }
            val time = extractTime(body) ?: LocalTime.of(23, 59)
            return Parsed(base.toLocalDate().plusDays(offset).atTime(time), m.value.trim() + " " + time)
        }

        // 5) 只有时间点（下午3点），且必须带“截止/到期/提交”这类动作词，避免误判
        if (durationActionRegex.containsMatchIn(body)) {
            extractTime(body)?.let { time ->
                var date = base.toLocalDate()
                if (date.atTime(time).isBefore(base)) date = date.plusDays(1)
                return Parsed(date.atTime(time), time.toString())
            }
        }
        return null
    }

    private fun extractTime(body: String): LocalTime? {
        val m = timeRegex.find(body) ?: return null
        var hour = m.groupValues[2].toIntOrNull() ?: return null
        val minute = m.groupValues[3].toIntOrNull()
            ?: m.groupValues[4].toIntOrNull()
            ?: if (m.value.contains("半")) 30 else 0
        val meridiem = m.groupValues[1]
        when (meridiem) {
            "下午", "晚上" -> if (hour < 12) hour += 12
            "中午" -> if (hour < 11) hour += 12
            "凌晨" -> if (hour == 12) hour = 0
            "上午", "早上" -> if (hour == 12) hour = 0
            else -> Unit
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    private fun dayOfWeekOf(cn: String): DayOfWeek? = when (cn) {
        "一" -> DayOfWeek.MONDAY
        "二" -> DayOfWeek.TUESDAY
        "三" -> DayOfWeek.WEDNESDAY
        "四" -> DayOfWeek.THURSDAY
        "五" -> DayOfWeek.FRIDAY
        "六" -> DayOfWeek.SATURDAY
        "日", "天" -> DayOfWeek.SUNDAY
        else -> null
    }
}
