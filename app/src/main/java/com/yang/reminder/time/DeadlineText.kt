package com.yang.reminder.time

/** 待办的倒计时文案 */
object DeadlineText {

    fun countdown(dueAt: Long, now: Long = System.currentTimeMillis()): String {
        val diff = dueAt - now
        val abs = kotlin.math.abs(diff)
        val minutes = abs / 60_000L
        val text = when {
            minutes < 1L -> "不到 1 分钟"
            minutes < 60L -> "$minutes 分钟"
            minutes < 60L * 24 -> "${minutes / 60} 小时 ${minutes % 60} 分"
            else -> "${minutes / (60 * 24)} 天 ${(minutes % (60 * 24)) / 60} 小时"
        }
        return if (diff >= 0) "剩 $text" else "已逾期 $text"
    }
}
