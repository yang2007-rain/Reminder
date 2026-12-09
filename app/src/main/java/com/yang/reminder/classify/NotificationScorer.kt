package com.yang.reminder.classify

import com.yang.reminder.data.CategoryRule

/** 分类：先关键词打分，再被用户手动纠正学到的规则覆盖 */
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
 * 启发式打分器。
 *
 * 旧版是「谁先命中谁赢」，于是正文里同时出现「还款」和「到期」时，
 * 账单会永远被归到待办里。现在改成每类算分再取最高：
 * 基础分 = 该类权重，命中第 n 个词再加 2(n-1) 分，平手按枚举顺序靠前者优先。
 *
 * 用户手动改过分类后，会写一条 CategoryRule；规则优先于打分。
 */
object NotificationScorer {

    const val IMPORTANCE_HIGH = 2
    const val IMPORTANCE_NORMAL = 1
    const val IMPORTANCE_LOW = 0

    private data class Bucket(
        val category: NotifCategory,
        val words: List<String>,
        val weight: Int
    )

    private val otpWords = listOf(
        "验证码", "校验码", "动态码", "动态密码", "口令", "安全码",
        "verification code", "security code", "one-time code", "otp"
    )

    /** 作业 / 报告 / 答辩这类学业词是上一版最大的缺口，这次补齐 */
    private val todoWords = listOf(
        "截止", "到期", "逾期", "预约", "会议", "面试", "考试", "签到", "打卡",
        "作业", "提交", "交作业", "报告", "答辩", "论文", "预习", "复习", "上课",
        "实验", "期中", "期末", "报名", "宣讲",
        "deadline", "due", "reminder", "appointment", "meeting",
        "assignment", "homework", "submit", "midterm", "final"
    )

    /** 「还款 / 缴费」只留在账单里，避免和待办互抢 */
    private val billWords = listOf(
        "账单", "扣款", "消费", "支出", "收入", "转账", "到账", "退款", "余额",
        "支付成功", "还款", "缴费", "欠费", "年费", "续费", "手续费"
    )

    private val deliveryWords = listOf(
        "快递", "包裹", "派送", "取件", "驿站", "物流", "已发货", "签收", "运单"
    )

    private val promoWords = listOf(
        "优惠", "促销", "折扣", "满减", "红包", "限时", "秒杀", "推荐", "上新",
        "会员日", "抽奖", "广告", "特价", "领券"
    )

    private val buckets = listOf(
        Bucket(NotifCategory.OTP, otpWords, 6),
        Bucket(NotifCategory.TODO, todoWords, 3),
        Bucket(NotifCategory.BILL, billWords, 3),
        Bucket(NotifCategory.DELIVERY, deliveryWords, 3),
        Bucket(NotifCategory.PROMO, promoWords, 2)
    )

    private val socialPackages = setOf(
        "com.tencent.mm", "com.tencent.mobileqq", "com.tencent.tim",
        "com.immomo.momo", "com.sina.weibo", "com.xingin.xhs", "com.zhihu.android",
        "com.ss.android.ugc.aweme", "org.telegram.messenger"
    )

    /**
     * 分类入口。rules 传该包名下的全部规则即可，这里会自己挑优先级。
     */
    fun categorize(
        packageName: String,
        title: String,
        text: String,
        rules: List<CategoryRule> = emptyList()
    ): NotifCategory {
        val body = "$title $text"
        ruleCategory(packageName, body, rules)?.let { return it }

        var best: NotifCategory? = null
        var bestScore = 0
        buckets.forEach { bucket ->
            val score = scoreOf(body, bucket)
            if (score > bestScore) {
                bestScore = score
                best = bucket.category
            }
        }
        val socialScore = if (packageName in socialPackages) 2 else 0
        if (socialScore > bestScore) {
            bestScore = socialScore
            best = NotifCategory.SOCIAL
        }
        return best ?: NotifCategory.OTHER
    }

    /** 规则优先：关键词规则（越长越优先）→ 该应用默认规则 */
    private fun ruleCategory(
        packageName: String,
        body: String,
        rules: List<CategoryRule>
    ): NotifCategory? {
        if (rules.isEmpty()) return null
        val keywordHit = rules
            .filter { it.packageName == packageName && it.keyword.isNotBlank() }
            .sortedByDescending { it.keyword.length }
            .firstOrNull { body.contains(it.keyword, ignoreCase = true) }
        val chosen = keywordHit
            ?: rules.firstOrNull { it.packageName == packageName && it.keyword.isBlank() }
            ?: return null
        return NotifCategory.entries.firstOrNull { it.name == chosen.category }
    }

    private fun scoreOf(body: String, bucket: Bucket): Int {
        val hits = bucket.words.count { body.contains(it, ignoreCase = true) }
        if (hits == 0) return 0
        return bucket.weight + 2 * (hits - 1)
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

    /** 聊天类应用：默认按会话折叠，不逐条入库 */
    fun isChatty(packageName: String): Boolean = packageName in socialPackages

    /**
     * 验证码打码：4–8 位连续数字只保留前两位。
     * 数据库不再存完整验证码，导出的 JSON 也就不会带着它。
     */
    private val codeRegex = Regex("""\d{4,8}""")

    fun maskOtp(text: String): String {
        if (text.isEmpty()) return text
        return codeRegex.replace(text) { m ->
            val raw = m.value
            raw.take(2) + "＊".repeat(raw.length - 2)
        }
    }

    private fun matches(body: String, keywords: List<String>): Boolean =
        keywords.any { body.contains(it, ignoreCase = true) }
}
