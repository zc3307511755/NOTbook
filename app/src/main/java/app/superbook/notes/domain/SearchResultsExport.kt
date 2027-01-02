package app.superbook.notes.domain

data class SearchResultsExportItem(
    val title: String,
    val body: String,
)

data class SearchResultsExportPlan(
    val items: List<SearchResultsExportItem>,
    val skippedLocked: Int,
    val query: String,
    val filteredOnly: Boolean,
) {
    val exported: Int get() = items.size
}

object SearchResultsExport {
    const val ACTION = "导出搜索结果"
    const val FILE_NAME = "superbook-search-results.md"
    const val MIME = "text/markdown"
    const val EMPTY = "当前没有可见的搜索结果，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的标题和正文不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传笔记。"
    const val LOCKED_APP = "请先解锁后再导出搜索结果"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出搜索结果。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val VISIBLE_ONLY = "只导出当前看得见的搜索结果标题和正文。尚未解锁的锁定笔记本里的笔记不会写入。"
    const val FILTERED_ONLY = "搜索框是空的，当前显示的是筛选后的笔记。将导出这些看得见的筛选结果。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY $VISIBLE_ONLY"

    fun skippedMessage(skippedLocked: Int): String =
        if (skippedLocked <= 0) {
            ""
        } else {
            "有 $skippedLocked 条笔记所在的锁定笔记本尚未解锁，已跳过。"
        }

    fun confirmBody(
        count: Int,
        query: String,
        filteredOnly: Boolean,
        skippedLocked: Int = 0,
    ): String = buildString {
        if (filteredOnly) {
            append(FILTERED_ONLY)
            append('\n')
            append("将导出 $count 条可见筛选结果的标题和正文。")
        } else {
            val shownQuery = query.trim().ifBlank { "当前搜索" }
            append("将导出搜索「$shownQuery」的 $count 条可见结果的标题和正文。")
        }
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

    fun resultMessage(exported: Int, skippedLocked: Int, filteredOnly: Boolean): String {
        if (exported <= 0 && skippedLocked > 0) {
            return skippedMessage(skippedLocked)
        }
        if (exported <= 0) return EMPTY
        val skipped = skippedMessage(skippedLocked)
        val exportedText = if (filteredOnly) {
            "已导出 $exported 条筛选结果。这不是加密备份。"
        } else {
            "已导出 $exported 条搜索结果。这不是加密备份。"
        }
        return if (skipped.isBlank()) exportedText else "$exportedText $skipped"
    }

    fun markdown(
        items: List<SearchResultsExportItem>,
        query: String,
        filteredOnly: Boolean,
    ): String = buildString {
        appendLine("# Superbook 搜索结果")
        appendLine()
        if (filteredOnly) {
            appendLine(FILTERED_ONLY)
        } else {
            appendLine("搜索词：${query.trim().ifBlank { "（无）" }}")
        }
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine(VISIBLE_ONLY)
        appendLine()
        if (items.isEmpty()) {
            appendLine("当前没有可见的搜索结果。")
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
