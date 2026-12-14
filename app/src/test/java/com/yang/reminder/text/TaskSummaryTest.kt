package com.yang.reminder.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskSummaryTest {

    @Test
    fun `标题就是应用名时整条丢掉`() {
        val s = TaskSummary.headline(
            title = "中国移动",
            detail = "您的流量套餐本月剩余2GB，将于12月15日到期",
            appName = "中国移动"
        )
        assertFalse(s.contains("中国移动"))
        assertTrue(s.startsWith("流量套餐"))
        assertTrue(s.contains("12月15日"))
    }

    @Test
    fun `短标题没有任何动作词时按来源处理`() {
        val s = TaskSummary.headline(
            title = "招商银行",
            detail = "您尾号8891的账户支出128.00元，余额5021.36元",
            appName = "招商银行"
        )
        assertFalse(s.contains("招商银行"))
        assertTrue(s.startsWith("尾号8891"))
    }

    @Test
    fun `教务系统这种来源标题也让位给正文`() {
        val s = TaskSummary.headline(
            title = "教务系统",
            detail = "《概率论》课程论文提交截止：12月12日 23点59分",
            appName = "教务系统"
        )
        assertTrue(s.contains("提交截止"))
        assertFalse(s.startsWith("教务系统"))
    }

    @Test
    fun `正文已经覆盖标题片段时不再拼接`() {
        val s = TaskSummary.headline(
            title = "作业截止",
            detail = "今天15点截止提交作业",
            appName = "Shell"
        )
        assertEquals("今天15点截止提交作业", s)
    }

    @Test
    fun `正文里的客套前缀被清掉`() {
        val s = TaskSummary.headline(
            title = "小米商城",
            detail = "尊敬的客户，您的快递已到菜鸟驿站，请于今天18点前取件",
            appName = "小米商城"
        )
        assertFalse(s.contains("尊敬的客户"))
        assertTrue(s.contains("菜鸟驿站"))
    }

    @Test
    fun `优先挑带时间点的那一句`() {
        val s = TaskSummary.headline(
            title = "群通知",
            detail = "如有疑问请联系客服。请于12月12日23点前提交论文。谢谢",
            appName = "微信"
        )
        assertTrue(s.contains("提交论文"))
        assertFalse(s.contains("联系客服"))
    }

    @Test
    fun `正文为空时退回标题`() {
        val s = TaskSummary.headline(title = "明天交实验报告", detail = "", appName = "微信")
        assertEquals("明天交实验报告", s)
    }

    @Test
    fun `过长内容被截断并加省略号`() {
        val s = TaskSummary.headline(
            title = "长通知",
            detail = "这是一段非常长的通知正文".repeat(10),
            appName = "某某应用"
        )
        assertTrue(s.length <= TaskSummary.MAX_CHARS)
        assertTrue(s.endsWith("…"))
    }

    @Test
    fun `方括号里的渠道标签被去掉`() {
        val s = TaskSummary.headline(
            title = "",
            detail = "【中国移动】您的话费余额不足10元，请及时充值",
            appName = "中国移动"
        )
        assertFalse(s.startsWith("【"))
        assertTrue(s.contains("充值"))
    }
}