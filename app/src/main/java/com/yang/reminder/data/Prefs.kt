package com.yang.reminder.data

import android.content.Context

/**
 * 轻量配置：提前量、日报开关。
 * 用 SharedPreferences 而不是数据库，是因为这几项要在采集服务里同步读到，
 * 不该为了一个整数去等 Room 的协程调度。
 */
object Prefs {

    const val GLOBAL_LEAD_DEFAULT = 30
    val LEAD_CHOICES = listOf(5, 10, 15, 30, 60)

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences("reminder_prefs", Context.MODE_PRIVATE)

    /** 全局提前量，分钟 */
    fun globalLead(context: Context): Int =
        sp(context).getInt("lead_global", GLOBAL_LEAD_DEFAULT)

    fun setGlobalLead(context: Context, minutes: Int) {
        sp(context).edit().putInt("lead_global", minutes).apply()
    }

    /** 某一类（TODO / BILL）的提前量覆盖；返回 -1 表示没设置，用全局 */
    fun categoryLead(context: Context, category: String): Int =
        sp(context).getInt("lead_$category", -1)

    fun setCategoryLead(context: Context, category: String, minutes: Int) {
        sp(context).edit().putInt("lead_$category", minutes).apply()
    }

    fun clearCategoryLead(context: Context, category: String) {
        sp(context).edit().remove("lead_$category").apply()
    }

    /** 实际生效的提前量：分类覆盖优先，否则全局 */
    fun leadFor(context: Context, category: String?): Int {
        if (category != null) {
            val custom = categoryLead(context, category)
            if (custom > 0) return custom
        }
        return globalLead(context)
    }

    /** 每日 09:00 汇总，默认开 */
    fun summaryEnabled(context: Context): Boolean =
        sp(context).getBoolean("summary_enabled", true)

    fun setSummaryEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean("summary_enabled", enabled).apply()
    }
}
