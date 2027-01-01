package app.superbook.notes.domain

data class SelectedNotesExportPlan(
    val exported: Int,
    val skippedLocked: Int,
)

object SelectedNotesMarkdownExport {
    const val ACTION = "导出"
    const val TITLE = "导出所选笔记为 Markdown"
    const val NOT_BACKUP = "这个压缩包不是加密备份，其中的文字不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传笔记。"
    const val EXISTING_STAY = "单条笔记、整个笔记本和全部笔记的 Markdown 导出仍然可用。"
    const val ONE_FILE = "每条未锁定的所选笔记会写成一个 Markdown 文件。"
    const val CONFIRM = "选择保存位置"
    const val ALL_LOCKED = "所选笔记都已锁定，没有写出压缩包。请先解锁后再导出。"
    const val EMPTY = "没有可导出的笔记。"

    fun confirmBody(exported: Int, skippedLocked: Int): String = buildString {
        append(ONE_FILE)
        append('\n')
        append("将导出 $exported 条笔记。")
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
        append('\n')
        append(EXISTING_STAY)
        if (skippedLocked > 0) {
            append('\n')
            append(skippedMessage(skippedLocked))
        }
    }

    fun skippedMessage(skippedLocked: Int): String =
        if (skippedLocked <= 0) {
            ""
        } else {
            "有 $skippedLocked 条锁定笔记已跳过。"
        }

    fun resultMessage(exported: Int, skippedLocked: Int): String {
        if (exported <= 0 && skippedLocked > 0) return ALL_LOCKED
        if (exported <= 0) return EMPTY
        val skipped = skippedMessage(skippedLocked)
        val exportedText = "已导出 $exported 条笔记的 Markdown。这不是加密备份。"
        return if (skipped.isBlank()) exportedText else "$exportedText $skipped"
    }

    fun fileName(title: String, used: MutableSet<String>): String =
        AllNotesMarkdownExport.fileName(title, used)
}
