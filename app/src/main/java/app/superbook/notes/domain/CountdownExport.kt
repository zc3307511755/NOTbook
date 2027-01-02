package app.superbook.notes.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CountdownExportItem(
    val title: String,
    val eventAt: Long,
    val repeatYearly: Boolean,
    val pinned: Boolean,
)

object CountdownExport {
    const val ACTION = "导出倒数日"
    const val FILE_NAME = "superbook-countdown-days.md"
    const val MIME = "text/markdown"
    const val EMPTY = "还没有倒数日，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的名称和日期不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传倒数日。"
    const val LOCKED_APP = "请先解锁后再导出倒数日"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出倒数日。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY"

    fun confirmBody(count: Int): String = buildString {
        append("将导出 $count 个倒数日的名称、日期、每年重复和置顶状态。")
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
    }

    fun markdown(items: List<CountdownExportItem>, locale: Locale = Locale.CHINA): String {
        val dateFormat = SimpleDateFormat("yyyy年M月d日", locale)
        return buildString {
            appendLine("# Superbook 倒数日")
            appendLine()
            appendLine(NOT_BACKUP)
            appendLine(LOCAL_ONLY)
            appendLine()
            if (items.isEmpty()) {
                appendLine("还没有倒数日。")
            } else {
                items.forEach { item ->
                    val name = item.title.trim().ifBlank { "未命名日子" }
                    appendLine("- 名称：$name")
                    appendLine("  日期：${dateFormat.format(Date(item.eventAt))}")
                    appendLine("  每年重复：${if (item.repeatYearly) "是" else "否"}")
                    appendLine("  置顶：${if (item.pinned) "是" else "否"}")
                    appendLine()
                }
            }
        }
    }
}
