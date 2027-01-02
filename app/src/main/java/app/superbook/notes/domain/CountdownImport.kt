package app.superbook.notes.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class CountdownImportItem(
    val title: String,
    val eventAt: Long,
    val repeatYearly: Boolean,
    val pinned: Boolean,
)

data class CountdownImportParse(
    val items: List<CountdownImportItem>,
    val skipped: Int,
)

object CountdownImport {
    const val ACTION = "导入倒数日"
    const val NEVER_OVERWRITE = "每个可读的倒数日都会新建，不会覆盖或删除已有倒数日。"
    const val LOCAL_ONLY = "导入只在本机进行，不会上传文件或倒数日。"
    const val LOCKED_APP = "请先解锁后再导入倒数日"
    const val EMPTY = "这个文件里没有可读的倒数日。现有倒数日没有改动。"
    const val UNREADABLE = "这个文件读不出来。现有倒数日没有改动。"
    const val TOO_LARGE = "文件过大，无法导入。现有倒数日没有改动。"
    const val NOTICE = "$NEVER_OVERWRITE $LOCAL_ONLY"
    val PICKER_TYPES = arrayOf("text/markdown", "text/plain", "text/*", "application/octet-stream")

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun skippedMessage(skipped: Int): String =
        if (skipped <= 0) "" else "跳过了 $skipped 行无法读取的倒数日。"

    fun resultMessage(imported: Int, skipped: Int): String {
        if (imported <= 0) return EMPTY
        val parts = mutableListOf("已导入 $imported 个新倒数日，没有覆盖或删除已有倒数日。")
        skippedMessage(skipped).takeIf { it.isNotBlank() }?.let { parts += it }
        parts += "导入只留在这台手机。"
        return parts.joinToString(" ")
    }

    fun parse(
        text: String,
        zone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.CHINA,
    ): CountdownImportParse {
        val lines = text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val items = mutableListOf<CountdownImportItem>()
        var skipped = 0
        var current: MutableBlock? = null

        fun flush() {
            val block = current ?: return
            current = null
            val item = block.toItem(zone, locale)
            if (item != null) items += item else skipped += 1
        }

        lines.forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || isIgnorable(line)) return@forEach
            val fields = extractFields(line)
            if (fields.name != null) {
                flush()
                current = MutableBlock(
                    name = fields.name,
                    date = fields.date,
                    yearly = fields.yearly,
                    pinned = fields.pinned,
                )
                if (fields.date != null && current?.toItem(zone, locale) != null && fields.yearly != null && fields.pinned != null) {
                    flush()
                }
                return@forEach
            }
            if (fields.date != null || fields.yearly != null || fields.pinned != null) {
                val block = current
                if (block == null) {
                    skipped += 1
                } else {
                    if (fields.date != null) block.date = fields.date
                    if (fields.yearly != null) block.yearly = fields.yearly
                    if (fields.pinned != null) block.pinned = fields.pinned
                }
                return@forEach
            }
            val loose = parseLooseLine(line, zone, locale)
            if (loose != null) {
                flush()
                items += loose
            } else {
                skipped += 1
            }
        }
        flush()
        return CountdownImportParse(items, skipped)
    }

    private fun isIgnorable(line: String): Boolean {
        if (line.startsWith("#")) return true
        val compact = line.trimStart('-', '*', '•').trim()
        return compact.contains("不是加密备份") ||
            compact.contains("不会上传") ||
            compact.contains("还没有倒数日") ||
            compact == "Superbook 倒数日"
    }

    private data class LineFields(
        val name: String? = null,
        val date: String? = null,
        val yearly: String? = null,
        val pinned: String? = null,
    )

    private class MutableBlock(
        var name: String?,
        var date: String?,
        var yearly: String?,
        var pinned: String?,
    ) {
        fun toItem(zone: TimeZone, locale: Locale): CountdownImportItem? {
            val title = name?.trim().orEmpty()
            if (title.isEmpty()) return null
            val eventAt = parseDate(date ?: return null, zone, locale) ?: return null
            return CountdownImportItem(
                title = title,
                eventAt = eventAt,
                repeatYearly = parseFlag(yearly),
                pinned = parseFlag(pinned),
            )
        }
    }

    private fun extractFields(line: String): LineFields {
        val body = line.trimStart('-', '*', '•').trim()
        return LineFields(
            name = fieldValue(body, "名称"),
            date = fieldValue(body, "日期"),
            yearly = fieldValue(body, "每年重复"),
            pinned = fieldValue(body, "置顶"),
        )
    }

    private fun fieldValue(body: String, key: String): String? {
        val markers = listOf("$key：", "$key:")
        val start = markers.map { body.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: return null
        val marker = markers.first { body.indexOf(it) == start }
        val from = start + marker.length
        val nextKeys = listOf("名称", "日期", "每年重复", "置顶").filter { it != key }
        val end = nextKeys.mapNotNull { next ->
            listOf(" $next：", " $next:", "\t$next：", "\t$next:").map { body.indexOf(it, from) }.filter { it >= 0 }.minOrNull()
        }.minOrNull() ?: body.length
        return body.substring(from, end).trim().ifBlank { null }
    }

    private fun parseLooseLine(line: String, zone: TimeZone, locale: Locale): CountdownImportItem? {
        val parts = line.split(',', '\t', '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val dateIndex = parts.indexOfFirst { parseDate(it, zone, locale) != null }
            if (dateIndex > 0) {
                val title = parts.take(dateIndex).joinToString(" ").trim()
                val eventAt = parseDate(parts[dateIndex], zone, locale) ?: return null
                if (title.isEmpty()) return null
                return CountdownImportItem(
                    title = title,
                    eventAt = eventAt,
                    repeatYearly = parseFlag(parts.getOrNull(dateIndex + 1)),
                    pinned = parseFlag(parts.getOrNull(dateIndex + 2)),
                )
            }
        }
        return null
    }

    fun parseDate(raw: String, zone: TimeZone, locale: Locale = Locale.CHINA): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val patterns = listOf("yyyy年M月d日", "yyyy-M-d", "yyyy/M/d", "yyyy.M.d")
        patterns.forEach { pattern ->
            val format = SimpleDateFormat(pattern, locale).apply {
                isLenient = false
                timeZone = zone
            }
            val parsed = runCatching { format.parse(trimmed) }.getOrNull() ?: return@forEach
            return Calendar.getInstance(zone).apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return null
    }

    fun parseFlag(raw: String?): Boolean {
        val value = raw?.trim()?.lowercase(Locale.ROOT) ?: return false
        return value == "是" || value == "true" || value == "yes" || value == "y" || value == "1" || value == "开"
    }
}
