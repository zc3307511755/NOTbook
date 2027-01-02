package app.superbook.notes.domain

data class TagExportItem(
    val name: String,
    val color: String?,
    val visibleCount: Int,
)

object TagExport {
    const val ACTION = "导出标签"
    const val FILE_NAME = "superbook-tags.md"
    const val MIME = "text/markdown"
    const val EMPTY = "还没有可见标签，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的标签名称和颜色不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传标签。"
    const val LOCKED_APP = "请先解锁后再导出标签"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出标签。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val NO_NOTE_CONTENT = "导出只包含可见标签的名称、颜色和当前能看到的笔记数量，不包含笔记标题或正文。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY $NO_NOTE_CONTENT"

    fun confirmBody(count: Int): String = buildString {
        append("将导出 $count 个可见标签的名称、颜色和当前能看到的笔记数量。")
        append('\n')
        append(NO_NOTE_CONTENT)
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
    }

    fun colorLabel(color: String?): String {
        val option = TagColors.option(color)
        return option?.label ?: TagColors.NONE_LABEL
    }

    fun markdown(items: List<TagExportItem>): String = buildString {
        appendLine("# Superbook 标签")
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine(NO_NOTE_CONTENT)
        appendLine()
        if (items.isEmpty()) {
            appendLine("还没有可见标签。")
        } else {
            items.forEach { item ->
                val name = item.name.trim()
                if (name.isEmpty()) return@forEach
                appendLine("- 名称：$name")
                appendLine("  颜色：${colorLabel(item.color)}")
                appendLine("  笔记数量：${item.visibleCount.coerceAtLeast(0)}")
                appendLine()
            }
        }
    }
}
