package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

object NotePlainCopy {
    const val MENU = "复制全文"
    const val DONE = "已复制全文"
    const val LOCKED = "请先解锁后再复制全文"
    const val FAILED = "无法复制全文"

    fun fromDocument(document: NoteDocument): String {
        val title = document.titleFromFirstLine()
        val body = document.blocks.mapNotNull { readableBlock(it) }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
        return when {
            body.isBlank() -> title
            body == title || body.startsWith("$title\n") -> body
            else -> "$title\n$body"
        }
    }

    fun readableBlock(block: NoteBlock): String? = when (block) {
        is NoteBlock.Paragraph -> visible(block.text)
        is NoteBlock.Todo -> {
            val mark = if (block.checked) "☑" else "☐"
            "$mark ${visible(block.text)}".trimEnd()
        }
        is NoteBlock.Bullet -> "• ${visible(block.text)}".trimEnd()
        is NoteBlock.Quote -> visible(block.text)
        is NoteBlock.Code -> block.text
        is NoteBlock.Table -> readableTable(block.rows)
        is NoteBlock.Attachment -> block.caption.takeIf { it.isNotBlank() } ?: block.plainText()
        is NoteBlock.Divider -> "---"
    }

    fun readableTable(rows: List<List<String>>): String =
        rows.joinToString("\n") { row ->
            row.joinToString("\t") { visible(it) }
        }

    private fun visible(text: String): String = NoteWordCount.visibleMarkup(text)
}
