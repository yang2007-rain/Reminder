package com.yang.reminder.classify

/** 第一版分类：先用关键词与包名做规则，后续由用户反馈学习修正 */
enum class NotifCategory(val label: String) {
    OTP("验证码"),
    TODO("待办/日程"),
    BILL("账单/交易"),
    DELIVERY("物流/快递"),
    SOCIAL("社交通知"),
    PROMO("营销推送"),
    OTHER("其他")
}

/**
 * M0 阶段的启发式打分器：只做“分类 + 三档重要度”的粗判，
 * 目的是让列表能先按重要性排序，规则库后续再扩充。
 */
object NotificationScorer {

    const val IMPORTANCE_HIGH = 2
    const val IMPORTANCE_NORMAL = 1
    const val IMPORTANCE_LOW = 0

    private val otpPattern = listOf(
        "验证码", "校验码", "动态码", "动态密码", "口令", "verification code", "security code", "one-time code"
    )
    private val todoPattern = listOf(
        "截止", "到期", "逾期", "还款", "缴费", "预约", "会议", "面试", "考试", "签到", "打卡",
        "deadline", "due", "reminder", "appointment", "meeting"
    )
    private val billPattern = listOf(
        "账单", "扣款", "消费", "支出", "收入", "转账", "到账", "退款", "余额", "支付成功"
    )
    private val deliveryPattern = listOf(
        "快递", "包裹", "派送", "取件", "驿站", "物流", "已发货", "签收"
    )
    private val promoPattern = listOf(
        "优惠", "促销", "折扣", "满减", "红包", "限时", "秒杀", "推荐", "上新", "会员日", "抽奖", "广告"
    )

    private val socialPackages = setOf(
        "com.tencent.mm", "com.tencent.mobileqq", "com.tencent.tim",
        "com.immomo.momo", "com.sina.weibo", "com.xingin.xhs", "com.zhihu.android"
    )

    fun categorize(packageName: String, title: String, text: String): NotifCategory {
        val body = "$title $text"
        return when {
            matches(body, otpPattern) -> NotifCategory.OTP
            matches(body, todoPattern) -> NotifCategory.TODO
            matches(body, billPattern) -> NotifCategory.BILL
            matches(body, deliveryPattern) -> NotifCategory.DELIVERY
            matches(body, promoPattern) -> NotifCategory.PROMO
            packageName in socialPackages -> NotifCategory.SOCIAL
            else -> NotifCategory.OTHER
        }
    }

    fun importanceOf(category: NotifCategory, title: String, text: String): Int {
        val body = "$title $text"
        return when (category) {
            NotifCategory.OTP -> IMPORTANCE_HIGH
            NotifCategory.TODO -> if (matches(body, listOf("今天", "今晚", "小时", "分钟", "即将")))
                IMPORTANCE_HIGH else IMPORTANCE_NORMAL
            NotifCategory.BILL -> if (matches(body, listOf("逾期", "失败", "异常", "不足")))
                IMPORTANCE_HIGH else IMPORTANCE_NORMAL
            NotifCategory.DELIVERY -> IMPORTANCE_NORMAL
            NotifCategory.SOCIAL -> IMPORTANCE_NORMAL
            NotifCategory.PROMO -> IMPORTANCE_LOW
            NotifCategory.OTHER -> IMPORTANCE_NORMAL
        }
    }

    private fun matches(body: String, keywords: List<String>): Boolean =
        keywords.any { body.contains(it, ignoreCase = true) }
}
