package app.superbook.notes.domain

data class CalendarDayExportItem(
    val title: String,
    val body: String,
)

data class CalendarDayExportPlan(
    val items: List<CalendarDayExportItem>,
    val skippedLocked: Int,
    val year: Int,
    val month: Int,
    val day: Int,
    val mode: CalendarTimeMode,
) {
    val exported: Int get() = items.size
}

object CalendarDayExport {
    const val ACTION = "导出这一天"
    const val FILE_NAME = "superbook-calendar-day.md"
    const val MIME = "text/markdown"
    const val EMPTY = "这一天没有可见的笔记，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的标题和正文不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传笔记。"
    const val LOCKED_APP = "请先解锁后再导出这一天"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出这一天的笔记。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val VISIBLE_ONLY = "只导出当前选中这一天、当前日历方式下能看到的笔记标题和正文。尚未解锁的锁定笔记本里的笔记不会写入。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY $VISIBLE_ONLY"

    fun modeLabel(mode: CalendarTimeMode): String =
        if (mode == CalendarTimeMode.CREATED) "创建时间" else "更新时间"

    fun dayLabel(year: Int, month: Int, day: Int): String = "${year}年${month}月${day}日"

    fun skippedMessage(skippedLocked: Int): String =
        if (skippedLocked <= 0) {
            ""
        } else {
            "有 $skippedLocked 条笔记所在的锁定笔记本尚未解锁，已跳过。"
        }

    fun confirmBody(
        count: Int,
        year: Int,
        month: Int,
        day: Int,
        mode: CalendarTimeMode,
        skippedLocked: Int = 0,
    ): String = buildString {
        append("将导出 ${dayLabel(year, month, day)}、按${modeLabel(mode)}列出的 $count 条可见笔记的标题和正文。")
        append('\n')
        append(VISIBLE_ONLY)
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
        val skipped = skippedMessage(skippedLocked)
        if (skipped.isNotBlank()) {
            append('\n')
            append(skipped)
        }
    }

    fun resultMessage(exported: Int, skippedLocked: Int): String {
        if (exported <= 0 && skippedLocked > 0) {
            return skippedMessage(skippedLocked)
        }
        if (exported <= 0) return EMPTY
        val skipped = skippedMessage(skippedLocked)
        val exportedText = "已导出 $exported 条这一天的笔记。这不是加密备份。"
        return if (skipped.isBlank()) exportedText else "$exportedText $skipped"
    }

    fun markdown(
        items: List<CalendarDayExportItem>,
        year: Int,
        month: Int,
        day: Int,
        mode: CalendarTimeMode,
    ): String = buildString {
        appendLine("# Superbook ${dayLabel(year, month, day)}")
        appendLine()
        appendLine("日历方式：${modeLabel(mode)}")
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine(VISIBLE_ONLY)
        appendLine()
        if (items.isEmpty()) {
            appendLine("这一天没有可见的笔记。")
        } else {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
                val title = item.title.trim().ifBlank { "无标题笔记" }
                appendLine("## $title")
                appendLine()
                val body = item.body.trimEnd()
                if (body.isNotBlank()) {
                    appendLine(body)
                    appendLine()
                }
            }
        }
    }
}
