package com.yang.reminder.classify

import com.yang.reminder.data.CategoryRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationScorerTest {

    private fun rule(
        pkg: String,
        category: String,
        keyword: String = ""
    ) = CategoryRule(
        packageName = pkg,
        keyword = keyword,
        category = category,
        createdAt = 1L
    )

    @Test
    fun `账单不再被待办抢走`() {
        val body = "您的信用卡本期账单已出，请于12月20日前还款"
        assertEquals(
            NotifCategory.BILL,
            NotificationScorer.categorize("com.example.bank", "账单提醒", body)
        )
    }

    @Test
    fun `作业类词汇能升级成待办`() {
        assertEquals(
            NotifCategory.TODO,
            NotificationScorer.categorize("com.tencent.mm", "学习小组", "明天下午3点前提交作业")
        )
    }

    @Test
    fun `微信普通消息归社交`() {
        assertEquals(
            NotifCategory.SOCIAL,
            NotificationScorer.categorize("com.tencent.mm", "张三", "在吗")
        )
    }

    @Test
    fun `营销词命中归推送`() {
        assertEquals(
            NotifCategory.PROMO,
            NotificationScorer.categorize("com.example.shop", "限时优惠", "满100减30，领券下单")
        )
    }

    @Test
    fun `验证码优先级最高`() {
        assertEquals(
            NotifCategory.OTP,
            NotificationScorer.categorize("com.example.bank", "验证码", "验证码 483920，5分钟内有效，请勿泄露")
        )
    }

    @Test
    fun `缴费只在账单里，不进待办`() {
        assertEquals(
            NotifCategory.BILL,
            NotificationScorer.categorize("com.example.util", "缴费成功", "本月电费缴费成功，共 128.00 元")
        )
    }

    @Test
    fun `用户规则覆盖启发式`() {
        val rules = listOf(rule("com.tencent.mm", NotifCategory.PROMO.name))
        assertEquals(
            NotifCategory.PROMO,
            NotificationScorer.categorize("com.tencent.mm", "张三", "在吗", rules)
        )
    }

    @Test
    fun `关键词规则优先于应用默认规则`() {
        val rules = listOf(
            rule("com.example.app", NotifCategory.PROMO.name, keyword = "广告"),
            rule("com.example.app", NotifCategory.OTP.name)
        )
        assertEquals(
            NotifCategory.OTP,
            NotificationScorer.categorize("com.example.app", "标题", "普通内容", rules)
        )
        assertEquals(
            NotifCategory.PROMO,
            NotificationScorer.categorize("com.example.app", "标题", "这是一条广告", rules)
        )
    }

    @Test
    fun `其他 App 的规则不会串台`() {
        val rules = listOf(rule("com.other.app", NotifCategory.PROMO.name))
        assertEquals(
            NotifCategory.SOCIAL,
            NotificationScorer.categorize("com.tencent.mm", "李四", "晚上一起吃饭")
        )
        assertEquals(
            NotifCategory.SOCIAL,
            NotificationScorer.categorize("com.tencent.mm", "李四", "晚上一起吃饭", rules)
        )
    }

    @Test
    fun `验证码打码只留前两位`() {
        val masked = NotificationScorer.maskOtp("验证码 483920，5分钟内有效")
        assertTrue(masked.contains("48＊＊＊＊"))
        assertTrue(!masked.contains("483920"))
    }

    @Test
    fun `打码不影响没有数字的正文`() {
        assertEquals("请勿泄露给他人", NotificationScorer.maskOtp("请勿泄露给他人"))
    }

    @Test
    fun `重要度按分类给定`() {
        assertEquals(
            NotificationScorer.IMPORTANCE_HIGH,
            NotificationScorer.importanceOf(NotifCategory.OTP, "验证码", "")
        )
        assertEquals(
            NotificationScorer.IMPORTANCE_LOW,
            NotificationScorer.importanceOf(NotifCategory.PROMO, "优惠", "")
        )
        assertEquals(
            NotificationScorer.IMPORTANCE_HIGH,
            NotificationScorer.importanceOf(NotifCategory.TODO, "作业", "今天 18:00 截止")
        )
    }

    @Test
    fun `聊天类应用被识别为需要折叠`() {
        assertTrue(NotificationScorer.isChatty("com.tencent.mm"))
        assertTrue(!NotificationScorer.isChatty("com.example.bank"))
    }
}
