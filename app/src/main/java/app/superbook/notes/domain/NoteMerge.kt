package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

data class NoteMergeSource(
    val title: String,
    val document: NoteDocument,
)

object NoteMerge {
    const val ACTION = "合并"
    const val NEED_TWO = "请至少选择两条笔记再合并。"
    const val LOCKED = "所选笔记里有锁定的笔记，请先解锁后再合并。"
    const val TOO_LONG = "合并后的正文超过字数上限，请少选几条笔记。"
    const val TOO_MANY_ATTACHMENTS = "合并后的附件超过数量上限，请少选几条笔记。"
    const val PRIVACY = "合并后的笔记只留在这台手机，不会上传。原来的笔记保持不变。"

    fun orderedSelection(listOrder: List<String>, selected: Set<String>): List<String> =
        listOrder.filter { it in selected }

    fun headingTitle(title: String): String = title.trim().ifBlank { "无标题笔记" }.take(Limits.TITLE_MAX)

    fun combine(sources: List<NoteMergeSource>): NoteDocument {
        val blocks = mutableListOf<NoteBlock>()
        sources.forEach { source ->
            val title = headingTitle(source.title)
            val fresh = NoteDuplicate.withFreshIds(source.document)
            val first = fresh.blocks.firstOrNull()
            val alreadyHeading = first is NoteBlock.Paragraph && first.heading && first.text.trim() == title
            if (!alreadyHeading) {
                blocks += NoteBlock.Paragraph(text = title, heading = true)
            }
            blocks += fresh.blocks
        }
        return NoteDocument(blocks.ifEmpty { listOf(NoteBlock.Paragraph()) })
    }

    fun sharedNotebook(notebookIds: List<String?>): String? {
        val distinct = notebookIds.distinct()
        return distinct.singleOrNull()
    }
}
