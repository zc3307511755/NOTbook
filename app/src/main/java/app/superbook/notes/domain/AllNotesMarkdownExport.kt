package app.superbook.notes.domain

data class AllNotesExportPlan(
    val exported: Int,
    val skippedLocked: Int,
)

object AllNotesMarkdownExport {
    const val ACTION = "导出全部笔记为 Markdown"
    const val UNCATEGORIZED = "未分类"
    const val LIVE_ONLY = "只导出未归档、未删除的笔记。已归档和回收站里的笔记不会写入这个压缩包。"
    const val NOT_BACKUP = "这个压缩包不是加密备份，其中的文字不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传笔记。"
    const val EXISTING_STAY = "单条笔记和整个笔记本的 Markdown 导出仍然可用。"
    const val CONFIRM = "选择保存位置"
    const val EMPTY = "没有可导出的笔记。"

    fun confirmBody(skippedLocked: Int): String = buildString {
        append(LIVE_ONLY)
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
            "有 $skippedLocked 条笔记所在的锁定笔记本尚未解锁，已跳过。"
        }

    fun resultMessage(exported: Int, skippedLocked: Int): String {
        if (exported <= 0 && skippedLocked > 0) {
            return skippedMessage(skippedLocked)
        }
        if (exported <= 0) return EMPTY
        val skipped = skippedMessage(skippedLocked)
        val exportedText = "已导出 $exported 条笔记的 Markdown。这不是加密备份。"
        return if (skipped.isBlank()) exportedText else "$exportedText $skipped"
    }

    fun folderName(notebookName: String?): String {
        val raw = notebookName?.trim().orEmpty().ifBlank { UNCATEGORIZED }
        return sanitize(raw).ifBlank { UNCATEGORIZED }
    }

    fun fileName(title: String, used: MutableSet<String>): String {
        val base = sanitize(title.trim().ifBlank { "无标题笔记" }).ifBlank { "无标题笔记" }.take(60)
        var candidate = "$base.md"
        var index = 2
        while (!used.add(candidate.lowercase())) {
            candidate = "$base-$index.md"
            index++
        }
        return candidate
    }

    fun zipPath(folder: String, fileName: String): String = "$folder/$fileName"

    fun sanitize(raw: String): String {
        val cleaned = raw.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "_" }
    }
}
