package app.superbook.notes.domain

data class UnfinishedTodoExportItem(
    val title: String,
    val notebookName: String,
    val todoText: String,
    val unchecked: Int,
)

data class UnfinishedTodoExportPlan(
    val items: List<UnfinishedTodoExportItem>,
    val skippedLocked: Int,
) {
    val exported: Int get() = items.size
}

object UnfinishedTodoExport {
    const val ACTION = "导出未完成待办"
    const val FILE_NAME = "superbook-unfinished-todos.md"
    const val MIME = "text/markdown"
    const val EMPTY = "还没有可见的未完成待办，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的标题、笔记本名称和待办文字不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传笔记。"
    const val LOCKED_APP = "请先解锁后再导出未完成待办"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出未完成待办。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val VISIBLE_ONLY = "只导出当前能看到的未完成待办笔记标题、笔记本名称和未完成待办文字。尚未解锁的锁定笔记本里的笔记不会写入。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY $VISIBLE_ONLY"

    fun skippedMessage(skippedLocked: Int): String =
        if (skippedLocked <= 0) {
            ""
        } else {
            "有 $skippedLocked 条笔记所在的锁定笔记本尚未解锁，已跳过。"
        }

    fun confirmBody(count: Int, skippedLocked: Int = 0): String = buildString {
        append("将导出 $count 条可见未完成待办笔记的标题、笔记本名称和未完成待办文字。")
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
        val exportedText = "已导出 $exported 条未完成待办。这不是加密备份。"
        return if (skipped.isBlank()) exportedText else "$exportedText $skipped"
    }

    fun markdown(items: List<UnfinishedTodoExportItem>): String = buildString {
        appendLine("# Superbook 未完成待办")
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine(VISIBLE_ONLY)
        appendLine()
        if (items.isEmpty()) {
            appendLine("还没有可见的未完成待办。")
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
                appendLine("笔记本：${item.notebookName.trim().ifBlank { "未分类" }}")
                appendLine(UnfinishedTodos.uncheckedLabel(item.unchecked))
                appendLine()
                val todos = item.todoText.trimEnd()
                if (todos.isNotBlank()) {
                    todos.lineSequence().forEach { line ->
                        val text = line.trim()
                        if (text.isNotEmpty()) appendLine("- [ ] $text")
                    }
                    appendLine()
                }
            }
        }
    }
}
