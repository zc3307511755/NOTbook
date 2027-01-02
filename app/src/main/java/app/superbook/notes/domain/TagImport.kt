package app.superbook.notes.domain

data class TagImportItem(
    val name: String,
    val color: String?,
)

data class TagImportParse(
    val items: List<TagImportItem>,
    val skipped: Int,
)

data class TagImportResult(
    val imported: Int,
    val skippedUnreadable: Int,
    val skippedExisting: Int,
)

object TagImport {
    const val ACTION = "导入标签"
    const val NEVER_CHANGE = "每个可读的新标签都会新建。已有同名标签会跳过，不会重命名、改颜色或删除已有标签。"
    const val NAMES_ONLY = "导入只新建标签名称和颜色，不会把标签挂到笔记上。"
    const val LOCAL_ONLY = "导入只在本机进行，不会上传文件或标签。"
    const val LOCKED_APP = "请先解锁后再导入标签"
    const val EMPTY = "这个文件里没有可读的新标签。现有标签没有改动。"
    const val UNREADABLE = "这个文件读不出来。现有标签没有改动。"
    const val TOO_LARGE = "文件过大，无法导入。现有标签没有改动。"
    const val NOTICE = "$NEVER_CHANGE $NAMES_ONLY $LOCAL_ONLY"
    val PICKER_TYPES = arrayOf("text/markdown", "text/plain", "text/*", "application/octet-stream")

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun skippedMessage(skipped: Int): String =
        if (skipped <= 0) "" else "跳过了 $skipped 行无法读取的标签。"

    fun skippedExistingMessage(skipped: Int): String =
        if (skipped <= 0) "" else "跳过了 $skipped 个已有同名标签。"

    fun resultMessage(imported: Int, skippedUnreadable: Int, skippedExisting: Int = 0): String {
        if (imported <= 0) return EMPTY
        val parts = mutableListOf("已导入 $imported 个新标签，没有重命名、改颜色或删除已有标签。")
        skippedMessage(skippedUnreadable).takeIf { it.isNotBlank() }?.let { parts += it }
        skippedExistingMessage(skippedExisting).takeIf { it.isNotBlank() }?.let { parts += it }
        parts += NAMES_ONLY
        parts += "导入只留在这台手机。"
        return parts.joinToString(" ")
    }

    fun restoreColor(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == TagColors.NONE_LABEL || value.equals("none", ignoreCase = true)) {
            return null
        }
        TagColors.normalize(value)?.let { return it }
        return TagColors.palette.firstOrNull { it.label == value }?.id
    }

    fun parse(text: String): TagImportParse {
        val lines = text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val items = mutableListOf<TagImportItem>()
        var skipped = 0
        var current: MutableBlock? = null

        fun flush() {
            val block = current ?: return
            current = null
            val item = block.toItem()
            if (item != null) items += item else skipped += 1
        }

        lines.forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || isIgnorable(line)) return@forEach
            val fields = extractFields(line)
            if (fields.name != null || looksLikeNameLine(line)) {
                flush()
                current = MutableBlock(name = fields.name, color = fields.color)
                return@forEach
            }
            if (fields.color != null || fields.count != null) {
                val block = current
                if (block == null) {
                    skipped += 1
                } else if (fields.color != null) {
                    block.color = fields.color
                }
                return@forEach
            }
            val loose = parseLooseLine(line)
            if (loose != null) {
                flush()
                items += loose
            } else {
                skipped += 1
            }
        }
        flush()
        return TagImportParse(items, skipped)
    }

    private fun looksLikeNameLine(line: String): Boolean {
        val body = line.trimStart('-', '*', '•').trim()
        return body.startsWith("名称：") || body.startsWith("名称:")
    }

    private fun isIgnorable(line: String): Boolean {
        if (line.startsWith("#")) return true
        val compact = line.trimStart('-', '*', '•').trim()
        return compact.contains("不是加密备份") ||
            compact.contains("不会上传") ||
            compact.contains("还没有可见标签") ||
            compact.contains("还没有标签") ||
            compact.contains("不包含笔记标题") ||
            compact == "Superbook 标签"
    }

    private data class LineFields(
        val name: String? = null,
        val color: String? = null,
        val count: String? = null,
    )

    private class MutableBlock(
        var name: String?,
        var color: String?,
    ) {
        fun toItem(): TagImportItem? {
            val title = name?.trim().orEmpty()
            if (!TagNames.isValid(title)) return null
            return TagImportItem(
                name = TagNames.normalize(title),
                color = restoreColor(color),
            )
        }
    }

    private fun extractFields(line: String): LineFields {
        val body = line.trimStart('-', '*', '•').trim()
        return LineFields(
            name = fieldValue(body, "名称"),
            color = fieldValue(body, "颜色"),
            count = fieldValue(body, "笔记数量"),
        )
    }

    private fun fieldValue(body: String, key: String): String? {
        val markers = listOf("$key：", "$key:")
        val start = markers.map { body.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: return null
        val marker = markers.first { body.indexOf(it) == start }
        val from = start + marker.length
        val nextKeys = listOf("名称", "颜色", "笔记数量").filter { it != key }
        val end = nextKeys.mapNotNull { next ->
            listOf(" $next：", " $next:", "\t$next：", "\t$next:").map { body.indexOf(it, from) }.filter { it >= 0 }.minOrNull()
        }.minOrNull() ?: body.length
        return body.substring(from, end).trim().ifBlank { null }
    }

    private fun parseLooseLine(line: String): TagImportItem? {
        val parts = line.split(',', '\t', '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val listed = line.startsWith("-") || line.startsWith("*") || line.startsWith("•")
        val name = parts[0].trimStart('-', '*', '•').trim()
        if (name.startsWith("名称") || name.startsWith("颜色") || name.startsWith("笔记数量")) return null
        if (!TagNames.isValid(name)) return null
        if (parts.size == 1) {
            if (!listed) return null
            return TagImportItem(TagNames.normalize(name), null)
        }
        return TagImportItem(
            name = TagNames.normalize(name),
            color = restoreColor(parts[1]),
        )
    }
}
