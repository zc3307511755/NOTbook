package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

/**
 * Counts visible note text for the editor. Markup such as Markdown links is not counted.
 */
object NoteWordCount {
    const val LABEL = "字数"

    fun visibleText(document: NoteDocument): String =
        document.blocks.joinToString("\n") { visibleBlock(it) }

    fun count(document: NoteDocument): Int = document.blocks.sumOf { visibleBlock(it).length }

    fun label(document: NoteDocument): String = "$LABEL ${count(document)}"

    fun visibleBlock(block: NoteBlock): String = when (block) {
        is NoteBlock.Attachment -> block.caption
        is NoteBlock.Table -> block.rows.joinToString("\n") { row ->
            row.joinToString(" ") { visibleMarkup(it) }
        }
        is NoteBlock.Divider -> ""
        else -> visibleMarkup(block.plainText())
    }

    fun visibleMarkup(text: String): String {
        var next = text
        MarkdownLinks.findAll(text).forEach { link ->
            next = next.replace(link.raw, link.label)
        }
        return next
    }
}
