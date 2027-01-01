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
        val first = blocks.firstOrNull { it.plainText().isNotBlank() }?.plainText().orEmpty()
        val line = first.lineSequence().firstOrNull().orEmpty().trim()
        return line.take(Limits.TITLE_MAX).ifBlank { "无标题笔记" }
    }

    fun charCount(): Int = blocks.sumOf { it.plainText().length }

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

    fun toggleBoldOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(bold = true)

    fun toggleItalicOnLastTextBlock(): NoteDocument = toggleStyleOnLastTextBlock(bold = false)

    private fun toggleStyleOnLastTextBlock(bold: Boolean): NoteDocument {
        val index = blocks.indexOfLast { it is NoteBlock.Paragraph || it is NoteBlock.Todo || it is NoteBlock.Bullet || it is NoteBlock.Quote }
        if (index < 0) {
            return copy(blocks = blocks + NoteBlock.Paragraph(bold = bold, italic = !bold))
        }
        val next = when (val block = blocks[index]) {
            is NoteBlock.Paragraph -> if (bold) block.copy(bold = !block.bold) else block.copy(italic = !block.italic)
            is NoteBlock.Todo -> if (bold) block.copy(bold = !block.bold) else block.copy(italic = !block.italic)
            is NoteBlock.Bullet -> if (bold) block.copy(bold = !block.bold) else block.copy(italic = !block.italic)
            is NoteBlock.Quote -> if (bold) block.copy(bold = !block.bold) else block.copy(italic = !block.italic)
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
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("todo")
    data class Todo(
        override val id: String = newId(),
        val text: String = "",
        val checked: Boolean = false,
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("bullet")
    data class Bullet(
        override val id: String = newId(),
        val text: String = "",
        val indent: Boolean = false,
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("quote")
    data class Quote(
        override val id: String = newId(),
        val text: String = "",
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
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

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

@Serializable
enum class AttachmentKind { IMAGE, VIDEO, AUDIO, SIGNATURE }
