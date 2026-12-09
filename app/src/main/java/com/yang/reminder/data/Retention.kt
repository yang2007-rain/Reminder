package com.yang.reminder.data

/**
 * 保留策略：通知与已完成的待办默认只留 30 天。
 * 抽成纯函数，方便单测把「哪一刻算过期」钉死。
 */
object Retention {

    const val DAYS = 30L
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    /** 早于这个时间戳的数据应当被清理 */
    fun cutoff(now: Long): Long = now - DAYS * DAY_MILLIS
}
