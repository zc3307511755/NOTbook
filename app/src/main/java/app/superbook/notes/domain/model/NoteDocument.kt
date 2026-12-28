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
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("todo")
    data class Todo(
        override val id: String = newId(),
        val text: String = "",
        val checked: Boolean = false,
    ) : NoteBlock() {
        override fun plainText(): String = text
    }

    @Serializable
    @SerialName("bullet")
    data class Bullet(
        override val id: String = newId(),
        val text: String = "",
        val indent: Boolean = false,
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
