package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

object NoteDuplicate {
    const val LOCKED = "请先解锁后再复制笔记"
    const val COPY_SUFFIX = "副本"

    fun copyTitle(title: String): String {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || trimmed == "无标题笔记") return COPY_SUFFIX
        val suffix = " $COPY_SUFFIX"
        val base = if (trimmed.length + suffix.length <= Limits.TITLE_MAX) {
            trimmed
        } else {
            trimmed.take((Limits.TITLE_MAX - suffix.length).coerceAtLeast(1))
        }
        return base + suffix
    }

    fun withFreshIds(document: NoteDocument, attachmentIds: Map<String, String> = emptyMap()): NoteDocument {
        val blocks = document.blocks.map { block ->
            when (block) {
                is NoteBlock.Paragraph -> block.copy(id = NoteBlock.newId())
                is NoteBlock.Todo -> block.copy(id = NoteBlock.newId())
                is NoteBlock.Bullet -> block.copy(id = NoteBlock.newId())
                is NoteBlock.Quote -> block.copy(id = NoteBlock.newId())
                is NoteBlock.Code -> block.copy(id = NoteBlock.newId())
                is NoteBlock.Table -> block.copy(id = NoteBlock.newId(), rows = block.rows.map { it.toList() })
                is NoteBlock.Attachment -> block.copy(
                    id = NoteBlock.newId(),
                    attachmentId = attachmentIds[block.attachmentId] ?: block.attachmentId,
                )
                is NoteBlock.Divider -> block.copy(id = NoteBlock.newId())
            }
        }
        return NoteDocument(blocks.ifEmpty { listOf(NoteBlock.Paragraph()) })
    }

    fun withCopyTitle(document: NoteDocument): NoteDocument {
        val nextTitle = copyTitle(document.titleFromFirstLine())
        val blocks = document.blocks.toMutableList()
        val index = blocks.indexOfFirst { block ->
            block !is NoteBlock.Attachment && block !is NoteBlock.Divider && block.plainText().isNotBlank()
        }
        if (index < 0) {
            return NoteDocument(listOf(NoteBlock.Paragraph(text = nextTitle)) + blocks.filter { it is NoteBlock.Attachment })
        }
        blocks[index] = rewriteFirstLine(blocks[index], nextTitle)
        return NoteDocument(blocks)
    }

    private fun rewriteFirstLine(block: NoteBlock, title: String): NoteBlock {
        return when (block) {
            is NoteBlock.Paragraph -> block.copy(text = replaceFirstLine(block.text, title))
            is NoteBlock.Todo -> block.copy(text = replaceFirstLine(block.text, title))
            is NoteBlock.Bullet -> block.copy(text = replaceFirstLine(block.text, title))
            is NoteBlock.Quote -> block.copy(text = replaceFirstLine(block.text, title))
            is NoteBlock.Code -> block.copy(text = replaceFirstLine(block.text, title))
            is NoteBlock.Table -> {
                val rows = block.rows.map { it.toMutableList() }.toMutableList()
                val rowIndex = rows.indexOfFirst { row -> row.any { it.isNotBlank() } }.coerceAtLeast(0)
                val colIndex = rows[rowIndex].indexOfFirst { it.isNotBlank() }.coerceAtLeast(0)
                if (rows.isEmpty()) return NoteBlock.Paragraph(text = title)
                if (rows[rowIndex].isEmpty()) rows[rowIndex] = mutableListOf(title)
                else rows[rowIndex][colIndex] = title
                block.copy(rows = rows.map { it.toList() })
            }
            is NoteBlock.Attachment -> NoteBlock.Paragraph(text = title)
            is NoteBlock.Divider -> NoteBlock.Paragraph(text = title)
        }
    }

    private fun replaceFirstLine(text: String, title: String): String {
        val lines = text.split('\n')
        if (lines.isEmpty()) return title
        return (listOf(title) + lines.drop(1)).joinToString("\n")
    }
}
