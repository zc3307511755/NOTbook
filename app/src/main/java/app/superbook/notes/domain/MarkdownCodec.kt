package app.superbook.notes.domain

import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

/**
 * Converts Superbook block notes to Markdown and back.
 * Existing JSON notes stay unchanged; Markdown is an export/import format only.
 */
object MarkdownCodec {
    const val PRIVACY_NOTICE = "导出的 Markdown 不是加密备份，其中的文字不再受应用内加密保护。"
    const val IMPORT_NOTICE = "导入会新建一条笔记，不会覆盖已有笔记。"
    const val UNDERLINE_CONVENTION = "下划线没有通用 Markdown 写法，导出时使用 <u>文字</u>。删除线使用 ~~文字~~。导入会保留可见文字。"

    fun exportDocument(doc: NoteDocument): String {
        val lines = mutableListOf<String>()
        doc.blocks.forEach { block ->
            when (block) {
                is NoteBlock.Paragraph -> {
                    val styled = style(block.text, block.bold, block.italic, block.underline, block.strikethrough)
                    lines += if (block.heading) "# $styled" else styled
                }
                is NoteBlock.Todo -> {
                    val mark = if (block.checked) "x" else " "
                    lines += "- [$mark] ${style(block.text, block.bold, block.italic, block.underline, block.strikethrough)}"
                }
                is NoteBlock.Bullet -> lines += "- ${style(block.text, block.bold, block.italic, block.underline, block.strikethrough)}"
                is NoteBlock.Quote -> lines += "> ${style(block.text, block.bold, block.italic, block.underline, block.strikethrough)}"
                is NoteBlock.Code -> {
                    lines += "```"
                    lines += block.text
                    lines += "```"
                }
                is NoteBlock.Attachment -> lines += attachmentPlaceholder(block)
                is NoteBlock.Table -> lines += MarkdownTable.export(block.rows)
                is NoteBlock.Divider -> lines += "---"
            }
            lines += ""
        }
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    fun exportNotebook(name: String, notes: List<Pair<String, NoteDocument>>): String {
        val out = StringBuilder()
        out.append("# ").append(name.ifBlank { "笔记本" }).append("\n\n")
        notes.forEachIndexed { index, (title, doc) ->
            if (index > 0) out.append("\n---\n\n")
            out.append("## ").append(title.ifBlank { "无标题笔记" }).append("\n\n")
            out.append(exportDocument(doc))
        }
        return out.toString()
    }

    fun importAsNewDocument(markdown: String): NoteDocument {
        val blocks = parseBlocks(markdown)
        return if (blocks.isEmpty()) NoteDocument.empty() else NoteDocument(blocks)
    }

    fun parseBlocks(markdown: String): List<NoteBlock> {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<NoteBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (isHorizontalRule(line)) {
                blocks += NoteBlock.Divider()
                i++
                continue
            }
            if (line.startsWith("```")) {
                val body = StringBuilder()
                i++
                while (i < lines.size && !lines[i].startsWith("```")) {
                    if (body.isNotEmpty()) body.append('\n')
                    body.append(lines[i])
                    i++
                }
                if (i < lines.size && lines[i].startsWith("```")) i++
                blocks += NoteBlock.Code(text = body.toString())
                continue
            }
            val trimmed = line.trimEnd()
            if (trimmed.isBlank()) {
                i++
                continue
            }
            if (MarkdownTable.isRow(trimmed) && i + 1 < lines.size && MarkdownTable.isSeparator(lines[i + 1])) {
                val rows = mutableListOf(MarkdownTable.splitRow(trimmed))
                i += 2
                while (i < lines.size && MarkdownTable.isRow(lines[i]) && !MarkdownTable.isSeparator(lines[i])) {
                    rows += MarkdownTable.splitRow(lines[i])
                    i++
                }
                blocks += NoteBlock.Table(rows = MarkdownTable.normalize(rows))
                continue
            }
            when {
                trimmed.startsWith("# ") -> {
                    val parsed = parseStyle(trimmed.removePrefix("# ").trim())
                    blocks += NoteBlock.Paragraph(
                        text = parsed.text,
                        heading = true,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                trimmed.startsWith("## ") -> {
                    val parsed = parseStyle(trimmed.removePrefix("## ").trim())
                    blocks += NoteBlock.Paragraph(
                        text = parsed.text,
                        heading = true,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                TODO_UNCHECKED.matches(trimmed) -> {
                    val parsed = parseStyle(TODO_UNCHECKED.matchEntire(trimmed)!!.groupValues[1])
                    blocks += NoteBlock.Todo(
                        text = parsed.text,
                        checked = false,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                TODO_CHECKED.matches(trimmed) -> {
                    val parsed = parseStyle(TODO_CHECKED.matchEntire(trimmed)!!.groupValues[1])
                    blocks += NoteBlock.Todo(
                        text = parsed.text,
                        checked = true,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                trimmed.startsWith("> ") || trimmed == ">" -> {
                    val parsed = parseStyle(trimmed.removePrefix(">").trim())
                    blocks += NoteBlock.Quote(
                        text = parsed.text,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val parsed = parseStyle(trimmed.drop(2))
                    blocks += NoteBlock.Bullet(
                        text = parsed.text,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
                else -> {
                    val parsed = parseStyle(trimmed)
                    blocks += NoteBlock.Paragraph(
                        text = parsed.text,
                        bold = parsed.bold,
                        italic = parsed.italic,
                        underline = parsed.underline,
                        strikethrough = parsed.strikethrough,
                    )
                }
            }
            i++
        }
        return blocks
    }

    private fun attachmentPlaceholder(block: NoteBlock.Attachment): String {
        val label = when (block.kind) {
            AttachmentKind.IMAGE -> "[图片]"
            AttachmentKind.VIDEO -> "[视频]"
            AttachmentKind.AUDIO -> "[录音]"
            AttachmentKind.SIGNATURE -> "[签名]"
        }
        return if (block.caption.isBlank()) label else "$label ${block.caption}"
    }

    private fun style(
        text: String,
        bold: Boolean,
        italic: Boolean,
        underline: Boolean,
        strikethrough: Boolean,
    ): String {
        var out = text
        if (underline) out = "<u>$out</u>"
        if (strikethrough) out = "~~$out~~"
        if (italic) out = "*$out*"
        if (bold) out = "**$out**"
        return out
    }

    private data class Styled(
        val text: String,
        val bold: Boolean,
        val italic: Boolean,
        val underline: Boolean,
        val strikethrough: Boolean,
    )

    private fun parseStyle(raw: String): Styled {
        var text = raw
        var bold = false
        var italic = false
        var underline = false
        var strikethrough = false
        var changed = true
        while (changed) {
            changed = false
            if (text.startsWith("**") && text.endsWith("**") && text.length >= 4) {
                bold = true
                text = text.substring(2, text.length - 2)
                changed = true
            }
            if (text.startsWith("*") && text.endsWith("*") && text.length >= 2 && !text.startsWith("**")) {
                italic = true
                text = text.substring(1, text.length - 1)
                changed = true
            }
            if (text.startsWith("~~") && text.endsWith("~~") && text.length >= 4) {
                strikethrough = true
                text = text.substring(2, text.length - 2)
                changed = true
            }
            if (text.startsWith("<u>") && text.endsWith("</u>") && text.length >= 7) {
                underline = true
                text = text.substring(3, text.length - 4)
                changed = true
            }
        }
        if (text.contains("<u>") || text.contains("</u>")) {
            underline = true
            text = text.replace("<u>", "").replace("</u>", "")
        }
        return Styled(text, bold, italic, underline, strikethrough)
    }

    private val TODO_UNCHECKED = Regex("""^[-*]\s+\[ \]\s+(.*)$""")
    private val TODO_CHECKED = Regex("""^[-*]\s+\[[xX]\]\s+(.*)$""")
    private val HORIZONTAL_RULE = Regex("""^\s{0,3}((-\s*){3,}|(\*\s*){3,}|(_\s*){3,})$""")

    fun isHorizontalRule(line: String): Boolean = HORIZONTAL_RULE.matches(line.trimEnd())
}
