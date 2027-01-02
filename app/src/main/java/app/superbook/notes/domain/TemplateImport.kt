package app.superbook.notes.domain

data class TemplateImportItem(
    val name: String,
    val body: String,
    val markedBuiltIn: Boolean,
)

data class TemplateImportParse(
    val items: List<TemplateImportItem>,
    val skipped: Int,
)

object TemplateImport {
    const val ACTION = "导入模板"
    const val NEVER_OVERWRITE = "每个可读的模板都会新建为自定义模板，不会覆盖、重命名或删除已有模板，包括内置模板。"
    const val LOCAL_ONLY = "导入只在本机进行，不会上传文件或模板。"
    const val LOCKED_APP = "请先解锁后再导入模板"
    const val EMPTY = "这个文件里没有可读的模板。现有模板没有改动。"
    const val UNREADABLE = "这个文件读不出来。现有模板没有改动。"
    const val TOO_LARGE = "文件过大，无法导入。现有模板没有改动。"
    const val NOTICE = "$NEVER_OVERWRITE $LOCAL_ONLY"
    val PICKER_TYPES = arrayOf("text/markdown", "text/plain", "text/*", "application/octet-stream")

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun skippedMessage(skipped: Int): String =
        if (skipped <= 0) "" else "跳过了 $skipped 个无法读取的模板。"

    fun resultMessage(imported: Int, skipped: Int): String {
        if (imported <= 0) return EMPTY
        val parts = mutableListOf("已导入 $imported 个新的自定义模板，没有覆盖、重命名或删除已有模板。")
        skippedMessage(skipped).takeIf { it.isNotBlank() }?.let { parts += it }
        parts += "导入只留在这台手机。"
        return parts.joinToString(" ")
    }

    fun parse(text: String): TemplateImportParse {
        val lines = text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val items = mutableListOf<TemplateImportItem>()
        var skipped = 0
        var current: MutableBlock? = null
        var inBody = false
        var inFence = false
        val fenceBody = StringBuilder()

        fun flush() {
            val block = current ?: return
            current = null
            inBody = false
            inFence = false
            fenceBody.clear()
            val item = block.toItem()
            if (item != null) items += item else skipped += 1
        }

        lines.forEach { raw ->
            if (inFence) {
                if (raw.trim() == TemplateExport.FENCE_END) {
                    inFence = false
                    inBody = false
                    current?.body = fenceBody.toString()
                    fenceBody.clear()
                } else {
                    if (fenceBody.isNotEmpty()) fenceBody.append('\n')
                    fenceBody.append(raw)
                }
                return@forEach
            }

            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                if (inBody) current?.appendBody("")
                return@forEach
            }

            val name = fieldValue(trimmed, "名称")
            if (name != null || looksLikeNameLine(trimmed)) {
                if (inFence) {
                    current?.body = fenceBody.toString()
                    fenceBody.clear()
                    inFence = false
                }
                flush()
                current = MutableBlock(name = name ?: "")
                inBody = false
                return@forEach
            }

            val kind = fieldValue(trimmed, "类型")
            if (kind != null) {
                val block = current
                if (block == null) {
                    skipped += 1
                } else {
                    block.markedBuiltIn = isBuiltInLabel(kind)
                }
                return@forEach
            }

            if (isBodyMarker(trimmed)) {
                if (current == null) {
                    skipped += 1
                } else {
                    inBody = true
                    val inline = fieldValue(trimmed, "正文")
                    if (!inline.isNullOrBlank()) current!!.appendBody(inline)
                }
                return@forEach
            }

            if (inBody && trimmed == TemplateExport.FENCE_START) {
                if (current == null) {
                    skipped += 1
                } else {
                    inFence = true
                    fenceBody.clear()
                }
                return@forEach
            }

            val heading = headingName(trimmed)
            if (heading != null) {
                flush()
                current = MutableBlock(name = heading)
                inBody = true
                return@forEach
            }

            if (inBody && current != null) {
                current!!.appendBody(raw)
                return@forEach
            }

            if (isIgnorable(trimmed)) return@forEach

            skipped += 1
        }

        if (inFence) {
            current?.body = fenceBody.toString()
        }
        flush()
        return TemplateImportParse(items, skipped)
    }

    private fun looksLikeNameLine(line: String): Boolean {
        val body = line.trimStart('-', '*', '•').trim()
        return body.startsWith("名称：") || body.startsWith("名称:")
    }

    private fun isBodyMarker(line: String): Boolean {
        val body = line.trimStart('-', '*', '•').trim()
        return body == "正文：" || body == "正文:" || body.startsWith("正文：") || body.startsWith("正文:")
    }

    private fun headingName(line: String): String? {
        if (!line.startsWith("## ")) return null
        val name = line.removePrefix("## ").trim()
        if (name.isEmpty() || name == "Superbook 模板") return null
        return name
    }

    private fun isIgnorable(line: String): Boolean {
        if (line.startsWith("#") && !line.startsWith("## ")) return true
        val compact = line.trimStart('-', '*', '•').trim()
        return compact.contains("不是加密备份") ||
            compact.contains("不会上传") ||
            compact.contains("还没有模板") ||
            compact == "Superbook 模板"
    }

    private fun isBuiltInLabel(raw: String): Boolean {
        val value = raw.trim()
        return value.contains("内置") || value.equals("built-in", ignoreCase = true) || value.equals("builtin", ignoreCase = true)
    }

    private fun fieldValue(line: String, key: String): String? {
        val body = line.trimStart('-', '*', '•').trim()
        val markers = listOf("$key：", "$key:")
        val start = markers.map { body.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: return null
        val marker = markers.first { body.indexOf(it) == start }
        return body.substring(start + marker.length).trim()
    }

    private class MutableBlock(
        var name: String?,
        var markedBuiltIn: Boolean = false,
        var body: String = "",
    ) {
        fun appendBody(line: String) {
            body = if (body.isEmpty()) line else body + "\n" + line
        }

        fun toItem(): TemplateImportItem? {
            val title = name?.trim().orEmpty()
            if (title.isEmpty()) return null
            return TemplateImportItem(
                name = title,
                body = body.trimEnd(),
                markedBuiltIn = markedBuiltIn,
            )
        }
    }
}
