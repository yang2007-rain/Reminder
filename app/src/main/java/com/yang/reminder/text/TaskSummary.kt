package com.yang.reminder.text

/**
 * 把「通知标题 + 正文」压成一句能当主角的摘要。
 *
 * 起因：很多 App 把发送方放在标题位（中国移动 / 招商银行 / 教务系统），
 * 真正要做的事在正文里。直接拿 title 当标题，读起来就像在强调来源。
 *
 * 规则（纯本地，不联网）：
 * 1. 清掉客套前缀与括号包裹的渠道标签；
 * 2. 标题若是来源名（等于应用名、或很短又不带动作词），整条丢掉，不占主线；
 * 3. 标题自带信息量但正文已经覆盖它的关键片段时，也只留正文，避免重复；
 * 4. 正文按句切，优先挑带截止/动作信息的那一句；
 * 5. 超过上限就截断加省略号。
 */
object TaskSummary {

    /** 摘要上限：17sp 中文在 360dp 宽下两行约 36–40 字，留一点余量 */
    const val MAX_CHARS = 42

    private val FILLER_PREFIXES = listOf(
        "尊敬的客户", "亲爱的用户", "尊敬的用户", "亲爱的客户",
        "尊敬的", "亲爱的", "温馨提醒", "温馨提示", "友情提醒", "友情提示",
        "您好", "你好", "提醒您", "通知您", "您的", "你的", "您", "你"
    )

    private val TRAILING_NOISE = listOf(
        "敬请谅解", "敬请周知", "谢谢", "感谢您的支持", "如有疑问请联系客服", "详情请点击"
    )

    /** 带这些词说明这句在讲「要做什么 / 什么时候」 */
    private val ACTION_HINTS = listOf(
        "截止", "提交", "上交", "取件", "领取", "到期", "过期", "失效", "缴费", "还款",
        "充值", "欠费", "余额", "支付", "支付成功", "确认", "回复", "打卡", "签到",
        "开会", "组会", "面试", "考试", "上课", "报名", "预约", "续费", "提醒", "验证码"
    )

    /** 这些词说明这句有时间点，最该留下 */
    private val TIME_HINTS = listOf(
        "今天", "明天", "后天", "今晚", "上午", "下午", "晚上", "点", "分钟", "小时",
        "截止", "到期", "前完成", "日前", "月"
    )

    private val POLITE_ONLY = listOf("您好", "谢谢", "感谢您的支持", "祝您生活愉快", "请知悉")

    /**
     * @param title 通知标题（很多 App 放的是发送方）
     * @param detail 通知正文，通常才是内容
     * @param appName 来源应用名，用来判断标题是不是就是它自己
     */
    fun headline(title: String, detail: String, appName: String? = null): String {
        val t = clear(title)
        val d = clear(detail)

        if (d.isBlank()) return clip(t)
        if (t.isBlank()) return clip(pickSentence(d, ""))

        val titleIsSource = isSourceLike(t, appName.orEmpty())
        val titleUseful = !titleIsSource && !coveredBy(t, d)

        val bodySentence = pickSentence(d, t)
        val head = when {
            bodySentence.isBlank() -> if (titleUseful) t else ""
            !titleUseful -> bodySentence
            bodySentence.contains(t) || t.contains(bodySentence) -> longerOf(t, bodySentence)
            else -> "$t，$bodySentence"
        }
        return clip(head)
    }

    /* ---------------------------- 内部规则 ---------------------------- */

    private fun clear(raw: String): String {
        var s = raw.replace('\u3000', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (s.isBlank()) return ""

        // 去掉开头「【中国移动】」这类渠道标签
        s = s.replace(Regex("^[【\\[][^】\\]]{1,12}[】\\]]\\s*"), "")

        var changed = true
        while (changed) {
            changed = false
            for (p in FILLER_PREFIXES) {
                if (s.startsWith(p) && s.length > p.length + 2) {
                    s = s.removePrefix(p)
                        .trimStart(':', '：', ',', '，', '、', '。', ' ')
                    changed = true
                    break
                }
            }
        }

        for (n in TRAILING_NOISE) {
            if (s.endsWith(n) && s.length > n.length + 4) {
                s = s.removeSuffix(n).trimEnd(':', '：', ',', '，', '、', '。', ' ')
            }
        }
        return s.trim()
    }

    /** 标题是不是「就是来源」：等于应用名，或很短且没有任何动作/时间信息 */
    private fun isSourceLike(title: String, appName: String): Boolean {
        val t = title.trim()
        if (t.isEmpty()) return false
        if (appName.isNotBlank()) {
            val a = appName.trim()
            if (t == a) return true
            if (a.contains(t) && t.length >= 2 && t.length < a.length) return true
            if (t.contains(a) && a.length >= 2 && a.length >= t.length - 2) return true
        }
        val hasAction = ACTION_HINTS.any { t.contains(it) } || TIME_HINTS.any { t.contains(it) }
        val hasDigit = t.any { it.isDigit() }
        return t.length <= 8 && !hasAction && !hasDigit
    }

    /** 正文是否已经覆盖了标题的关键片段（按二字组算，避免「作业截止」+「今天截止提交作业」重复） */
    private fun coveredBy(title: String, body: String): Boolean {
        if (title.length < 2) return false
        var hit = 0
        var total = 0
        var i = 0
        while (i + 1 < title.length) {
            val gram = title.substring(i, i + 2)
            total++
            if (body.contains(gram)) hit++
            i += 2
        }
        return total > 0 && hit * 2 >= total
    }

    /** 挑正文里最值得当主角的一句：有时间的优先，其次有动作的，都没有就第一句 */
    private fun pickSentence(body: String, avoid: String): String {
        val parts = body.split(Regex("[。！？；!?;\\n]"))
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length > 1 }
            .filter { cand -> POLITE_ONLY.none { cand == it } }
        if (parts.isEmpty()) return body

        var best = ""
        var bestScore = -1
        for (p in parts) {
            if (avoid.isNotBlank() && (p == avoid || p.contains(avoid))) continue
            var score = 0
            if (TIME_HINTS.any { p.contains(it) }) score += 3
            score += ACTION_HINTS.count { p.contains(it) }
            if (p.any { it.isDigit() }) score += 1
            if (score > bestScore) {
                best = p
                bestScore = score
            }
        }
        return if (best.isBlank()) parts.first() else best
    }

    private fun longerOf(a: String, b: String): String = if (a.length >= b.length) a else b

    private fun clip(text: String): String {
        val s = text.trim()
        return if (s.length <= MAX_CHARS) s else s.take(MAX_CHARS - 1).trimEnd('，', '、', ',', ' ') + "…"
    }
}