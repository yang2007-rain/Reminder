package com.yang.reminder.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导出为一份自包含的 JSON：通知台账 + 待办。
 * 纯函数拼字符串，方便单测；不依赖 Context，也就不怕在 IO 线程里跑。
 */
object Export {

    fun toJson(
        records: List<NotificationRecord>,
        tasks: List<TaskEntity>,
        exportAt: Long
    ): String {
        val sb = StringBuilder(64 * 1024)
        sb.append("{\n")
        sb.append("  \"app\": \"Reminder\",\n")
        sb.append("  \"version\": \"0.3.1\",\n")
        sb.append("  \"exportedAt\": ").append(exportAt).append(",\n")
        sb.append("  \"exportedAtText\": ").append(quote(text(exportAt))).append(",\n")

        sb.append("  \"notifications\": [")
        records.forEachIndexed { index, r ->
            if (index > 0) sb.append(',')
            sb.append("\n    {")
            sb.append("\"id\": ").append(r.id).append(", ")
            sb.append("\"package\": ").append(quote(r.packageName)).append(", ")
            sb.append("\"app\": ").append(quote(r.appName)).append(", ")
            sb.append("\"title\": ").append(quote(r.title)).append(", ")
            sb.append("\"text\": ").append(quote(r.displayText)).append(", ")
            sb.append("\"category\": ").append(quote(r.category)).append(", ")
            sb.append("\"importance\": ").append(r.importance).append(", ")
            sb.append("\"postedAt\": ").append(r.postedAt).append(", ")
            sb.append("\"postedAtText\": ").append(quote(text(r.postedAt))).append(", ")
            sb.append("\"hitCount\": ").append(r.hitCount).append(", ")
            sb.append("\"archived\": ").append(r.isArchived)
            sb.append('}')
        }
        if (records.isNotEmpty()) sb.append("\n  ")
        sb.append("],\n")

        sb.append("  \"tasks\": [")
        tasks.forEachIndexed { index, t ->
            if (index > 0) sb.append(',')
            sb.append("\n    {")
            sb.append("\"id\": ").append(t.id).append(", ")
            sb.append("\"title\": ").append(quote(t.title)).append(", ")
            sb.append("\"detail\": ").append(quote(t.detail)).append(", ")
            sb.append("\"dueAt\": ").append(t.dueAt).append(", ")
            sb.append("\"dueAtText\": ").append(quote(text(t.dueAt))).append(", ")
            sb.append("\"status\": ").append(t.status).append(", ")
            sb.append("\"leadMinutes\": ").append(t.leadMinutes).append(", ")
            sb.append("\"sourceApp\": ").append(quote(t.sourceAppName ?: "")).append(", ")
            sb.append("\"deadlineText\": ").append(quote(t.deadlineText ?: ""))
            sb.append('}')
        }
        if (tasks.isNotEmpty()) sb.append("\n  ")
        sb.append("]\n")
        sb.append("}\n")
        return sb.toString()
    }

    /** 文件名：Reminder-20261209-1830.json */
    fun fileName(at: Long): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
        return "Reminder-" + fmt.format(Date(at)) + ".json"
    }

    private fun text(at: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(at))

    fun quote(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        value.forEach { c ->
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append("\\u").append(String.format("%04x", c.code))
                else sb.append(c)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
