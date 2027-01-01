package app.superbook.notes.domain.model

import app.superbook.notes.domain.Limits
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class NoteDocument(
    val blocks: List<NoteBlock> = listOf(NoteBlock.Paragraph()),
) {
    fun plainText(): String = blocks.joinToString("\n") { it.plainText() }

    fun titleFromFirstLine(): String {
        val firstBlock = blocks.firstOrNull { it.plainText().isNotBlank() }
        val first = firstBlock?.plainText().orEmpty()
        val line = if (firstBlock is NoteBlock.Table) {
            firstBlock.rows.firstOrNull()?.firstOrNull { it.isNotBlank() }.orEmpty().trim()
                .ifBlank { first.lineSequence().firstOrNull().orEmpty().trim() }
        } else {
            first.lineSequence().firstOrNull().orEmpty().trim()
        }
        return line.take(Limits.TITLE_MAX).ifBlank { "无标题笔记" }
    }

    fun charCount(): Int = blocks.sumOf { it.plainText().length }

    fun hasDivider(): Boolean = blocks.any { it is NoteBlock.Divider }

    fun attachmentIds(): List<String> = blocks.mapNotNull { (it as? NoteBlock.Attachment)?.attachmentId }

    fun attachmentCount(): Int = attachmentIds().size

    fun withToggledTodo(blockId: String): NoteDocument = copy(
        blocks = blocks.map { block ->
            if (block is NoteBlock.Todo && block.id == blockId) block.copy(checked = !block.checked) else block
        }
    )

    fun toggleHeadingOnLastTextBlock(): NoteDocument {
        val index = blocks.indexOfLast { it is NoteBlock.Paragraph }
        if (index < 0) return copy(blocks = blocks + NoteBlock.Paragraph(heading = true))
        val paragraph = blocks[index] as NoteBlock.Paragraph
        return copy(blocks = blocks.toMutableList().also { it[index] = paragraph.copy(heading = !paragraph.heading) })
    }

    fun toggleBoldOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(BlockTextStyle.BOLD)

    fun toggleItalicOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(BlockTextStyle.ITALIC)

    fun toggleUnderlineOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(BlockTextStyle.UNDERLINE)

    fun toggleStrikethroughOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(BlockTextStyle.STRIKETHROUGH)

    private fun toggleStyleOnLastTextBlock(style: BlockTextStyle): NoteDocument {
        val index = blocks.indexOfLast { it is NoteBlock.Paragraph || it is NoteBlock.Todo || it is NoteBlock.Bullet || it is NoteBlock.Quote }
        if (index < 0) {
            return copy(
                blocks = blocks + NoteBlock.Paragraph(
                    bold = style == BlockTextStyle.BOLD,
                    italic = style == BlockTextStyle.ITALIC,
                    underline = style == BlockTextStyle.UNDERLINE,
                    strikethrough = style == BlockTextStyle.STRIKETHROUGH,
                ),
            )
        }
        val next = when (val block = blocks[index]) {
            is NoteBlock.Paragraph -> block.toggle(style)
            is NoteBlock.Todo -> block.toggle(style)
            is NoteBlock.Bullet -> block.toggle(style)
            is NoteBlock.Quote -> block.toggle(style)
            else -> block
        }
        return copy(blocks = blocks.toMutableList().also { it[index] = next })
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            classDiscriminator = "type"
        }

        fun empty(todo: Boolean = false): NoteDocument =
            if (todo) NoteDocument(listOf(NoteBlock.Todo())) else NoteDocument()

        fun parse(raw: String?): NoteDocument {
            if (raw.isNullOrBlank()) return empty()
            return runCatching { json.decodeFromString<NoteDocument>(raw) }.getOrElse {
                NoteDocument(listOf(NoteBlock.Paragraph(text = raw)))
            }
        }

        fun stringify(doc: NoteDocument): String = json.encodeToString(doc)
    }
}

@Serializable
sealed class NoteBlock {
    abstract val id: String
    abstract fun plainText(): String

    @Serializable
    @SerialName("paragraph")
    data class Paragraph(
        override val id: String = newId(),
        val text: String = "",
        val firstLineIndent: Boolean = false,
        val heading: Boolean = false,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
        fun toggle(style: BlockTextStyle): Paragraph = when (style) {
            BlockTextStyle.BOLD -> copy(bold = !bold)
            BlockTextStyle.ITALIC -> copy(italic = !italic)
            BlockTextStyle.UNDERLINE -> copy(underline = !underline)
            BlockTextStyle.STRIKETHROUGH -> copy(strikethrough = !strikethrough)
        }
    }

    @Serializable
    @SerialName("todo")
    data class Todo(
        override val id: String = newId(),
        val text: String = "",
        val checked: Boolean = false,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
        fun toggle(style: BlockTextStyle): Todo = when (style) {
            BlockTextStyle.BOLD -> copy(bold = !bold)
            BlockTextStyle.ITALIC -> copy(italic = !italic)
            BlockTextStyle.UNDERLINE -> copy(underline = !underline)
            BlockTextStyle.STRIKETHROUGH -> copy(strikethrough = !strikethrough)
        }
    }

    @Serializable
    @SerialName("bullet")
    data class Bullet(
        override val id: String = newId(),
        val text: String = "",
        val indent: Boolean = false,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
        fun toggle(style: BlockTextStyle): Bullet = when (style) {
            BlockTextStyle.BOLD -> copy(bold = !bold)
            BlockTextStyle.ITALIC -> copy(italic = !italic)
            BlockTextStyle.UNDERLINE -> copy(underline = !underline)
            BlockTextStyle.STRIKETHROUGH -> copy(strikethrough = !strikethrough)
        }
    }

    @Serializable
    @SerialName("quote")
    data class Quote(
        override val id: String = newId(),
        val text: String = "",
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
        fun toggle(style: BlockTextStyle): Quote = when (style) {
            BlockTextStyle.BOLD -> copy(bold = !bold)
            BlockTextStyle.ITALIC -> copy(italic = !italic)
            BlockTextStyle.UNDERLINE -> copy(underline = !underline)
            BlockTextStyle.STRIKETHROUGH -> copy(strikethrough = !strikethrough)
        }
    }

    @Serializable
    @SerialName("code")
    data class Code(
        override val id: String = newId(),
        val text: String = "",
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("attachment")
    data class Attachment(
        override val id: String = newId(),
        val attachmentId: String,
        val kind: AttachmentKind,
        val caption: String = "",
    ) : NoteBlock() {
        override fun plainText(): String = caption.ifBlank {
            when (kind) {
                AttachmentKind.IMAGE -> "[图片]"
                AttachmentKind.VIDEO -> "[视频]"
                AttachmentKind.AUDIO -> "[录音]"
                AttachmentKind.SIGNATURE -> "[签名]"
            }
        }
    }

    @Serializable
    @SerialName("table")
    data class Table(
        override val id: String = newId(),
        val rows: List<List<String>> = listOf(listOf("", ""), listOf("", "")),
    ) : NoteBlock() {
        override fun plainText(): String = rows.joinToString("\n") { row -> row.joinToString(" ") }

        fun withCell(row: Int, column: Int, text: String): Table {
            val next = rows.map { it.toMutableList() }.toMutableList()
            if (row !in next.indices || column !in next[row].indices) return this
            next[row][column] = text
            return copy(rows = next.map { it.toList() })
        }

        fun addRow(): Table = copy(rows = app.superbook.notes.domain.MarkdownTable.addRow(rows))

        fun removeRow(index: Int): Table = copy(rows = app.superbook.notes.domain.MarkdownTable.removeRow(rows, index))

        fun addColumn(): Table = copy(rows = app.superbook.notes.domain.MarkdownTable.addColumn(rows))

        fun removeColumn(index: Int): Table = copy(rows = app.superbook.notes.domain.MarkdownTable.removeColumn(rows, index))
    }

    @Serializable
    @SerialName("divider")
    data class Divider(
        override val id: String = newId(),
    ) : NoteBlock() {
        override fun plainText(): String = ""
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

@Serializable
enum class AttachmentKind { IMAGE, VIDEO, AUDIO, SIGNATURE }

enum class BlockTextStyle { BOLD, ITALIC, UNDERLINE, STRIKETHROUGH }
