package app.superbook.notes.domain

data class TemplateExportItem(
    val name: String,
    val body: String,
    val builtIn: Boolean,
)

object TemplateExport {
    const val ACTION = "导出模板"
    const val FILE_NAME = "superbook-templates.md"
    const val MIME = "text/markdown"
    const val EMPTY = "还没有模板，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的名称和正文不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传模板。"
    const val LOCKED_APP = "请先解锁后再导出模板"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出模板。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val BUILT_IN = "内置模板"
    const val USER = "自定义模板"
    const val FENCE_START = ":::superbook-template"
    const val FENCE_END = ":::"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY"

    fun confirmBody(count: Int): String = buildString {
        append("将导出 $count 个模板的名称和正文。内置模板和自定义模板都会写入，并标明哪些是内置模板。")
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
    }

    fun kindLabel(builtIn: Boolean): String = if (builtIn) BUILT_IN else USER

    fun markdown(items: List<TemplateExportItem>): String = buildString {
        appendLine("# Superbook 模板")
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine()
        if (items.isEmpty()) {
            appendLine("还没有模板。")
        } else {
            items.forEach { item ->
                val name = item.name.trim().ifBlank { "未命名模板" }
                appendLine("- 名称：$name")
                appendLine("  类型：${kindLabel(item.builtIn)}")
                appendLine("  正文：")
                appendLine(FENCE_START)
                val body = item.body.trimEnd()
                if (body.isNotEmpty()) appendLine(body)
                appendLine(FENCE_END)
                appendLine()
            }
        }
    }
}
