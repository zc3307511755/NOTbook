package app.superbook.notes.ui.share

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

object ShareLayout {
    fun bodyBlocks(doc: NoteDocument): List<NoteBlock> {
        val title = doc.titleFromFirstLine()
        var skippedTitle = false
        return doc.blocks.mapNotNull { block ->
            if (skippedTitle || block is NoteBlock.Attachment || block is NoteBlock.Divider) return@mapNotNull block
            val text = block.plainText()
            if (text.isBlank()) return@mapNotNull block
            skippedTitle = true
            val firstLine = text.lineSequence().firstOrNull().orEmpty().trim()
            if (firstLine != title && title != "无标题笔记") return@mapNotNull block
            val rest = text.lineSequence().drop(1).joinToString("\n").trimEnd()
            if (rest.isBlank()) {
                null
            } else {
                when (block) {
                    is NoteBlock.Paragraph -> block.copy(text = rest)
                    is NoteBlock.Todo -> block.copy(text = rest)
                    is NoteBlock.Bullet -> block.copy(text = rest)
                    is NoteBlock.Quote -> block.copy(text = rest)
                    is NoteBlock.Code -> block.copy(text = rest)
                    is NoteBlock.Attachment -> block
                    is NoteBlock.Table -> block
                    is NoteBlock.Divider -> block
                }
            }
        }
    }
}
