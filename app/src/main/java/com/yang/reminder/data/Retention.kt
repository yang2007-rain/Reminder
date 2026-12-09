package com.yang.reminder.data

/**
 * 保留策略：按分类差异化保留。
 *
 * 验证码最敏感也最短命（1 天）；营销推送量最大（3 天）；
 * 待办、账单、物流这类还要回看的留 30 天。
 */
object Retention {

    const val DAYS = 30L
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    private const val PROMO_DAYS = 3L
    private const val OTP_DAYS = 1L

    fun daysFor(category: String): Long = when (category) {
        "PROMO" -> PROMO_DAYS
        "OTP" -> OTP_DAYS
        else -> DAYS
    }

    /** 早于这个时间戳的数据应当被清理（按传入的分类算保留期） */
    fun cutoffFor(category: String, now: Long): Long = now - daysFor(category) * DAY_MILLIS

    /** 通用口径：30 天 */
    fun cutoff(now: Long): Long = now - DAYS * DAY_MILLIS
}
