package app.superbook.notes.domain

import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

enum class PdfExportKind { TEXT, TODO, LIST, IMAGE, SIGNATURE, ATTACHMENT_LIST, DIVIDER }

data class PdfExportItem(
    val kind: PdfExportKind,
    val text: String,
    val attachmentId: String? = null,
    val heading: Boolean = false,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val checked: Boolean = false,
)

data class PdfExportDecision(
    val items: List<PdfExportItem>,
    val privacyNotice: String = PRIVACY_NOTICE,
    val encryptedBackup: Boolean = false,
) {
    companion object {
        const val PRIVACY_NOTICE = "导出的 PDF 不是加密备份，其中的文字和图片不再受应用内加密保护。"
        const val CONFIRM_HINT = "请先确认预览内容，再选择保存位置。"
    }
}

object PdfExportPlan {
    fun forDocument(doc: NoteDocument): PdfExportDecision {
        val items = mutableListOf<PdfExportItem>()
        items += PdfExportItem(PdfExportKind.TEXT, doc.titleFromFirstLine(), heading = true, bold = true)
        doc.blocks.forEach { block ->
            when (block) {
                is NoteBlock.Paragraph -> if (block.text.isNotBlank()) {
                    items += PdfExportItem(
                        kind = PdfExportKind.TEXT,
                        text = block.text,
                        heading = block.heading,
                        bold = block.bold || block.heading,
                        italic = block.italic,
                        underline = block.underline,
                        strikethrough = block.strikethrough,
                    )
                }
                is NoteBlock.Todo -> items += PdfExportItem(
                    kind = PdfExportKind.TODO,
                    text = block.text,
                    bold = block.bold,
                    italic = block.italic,
                    underline = block.underline,
                    strikethrough = block.strikethrough,
                    checked = block.checked,
                )
                is NoteBlock.Bullet -> items += PdfExportItem(
                    kind = PdfExportKind.LIST,
                    text = block.text,
                    bold = block.bold,
                    italic = block.italic,
                    underline = block.underline,
                    strikethrough = block.strikethrough,
                )
                is NoteBlock.Quote -> if (block.text.isNotBlank()) {
                    items += PdfExportItem(
                        kind = PdfExportKind.TEXT,
                        text = block.text,
                        bold = block.bold,
                        italic = true,
                        underline = block.underline,
                        strikethrough = block.strikethrough,
                    )
                }
                is NoteBlock.Code -> if (block.text.isNotBlank()) {
                    items += PdfExportItem(kind = PdfExportKind.TEXT, text = block.text)
                }
                is NoteBlock.Table -> if (block.plainText().isNotBlank()) {
                    items += PdfExportItem(kind = PdfExportKind.TEXT, text = MarkdownTable.export(block.rows))
                }
                is NoteBlock.Divider -> items += PdfExportItem(kind = PdfExportKind.DIVIDER, text = "---")
                is NoteBlock.Attachment -> when (block.kind) {
                    AttachmentKind.IMAGE -> items += PdfExportItem(
                        PdfExportKind.IMAGE,
                        block.caption.ifBlank { "[图片]" },
                        attachmentId = block.attachmentId,
                    )
                    AttachmentKind.SIGNATURE -> items += PdfExportItem(
                        PdfExportKind.SIGNATURE,
                        block.caption.ifBlank { "[签名]" },
                        attachmentId = block.attachmentId,
                    )
                    AttachmentKind.VIDEO -> items += PdfExportItem(
                        PdfExportKind.ATTACHMENT_LIST,
                        "附件：视频" + block.caption.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty(),
                        attachmentId = block.attachmentId,
                    )
                    AttachmentKind.AUDIO -> items += PdfExportItem(
                        PdfExportKind.ATTACHMENT_LIST,
                        "附件：录音" + block.caption.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty(),
                        attachmentId = block.attachmentId,
                    )
                }
            }
        }
        return PdfExportDecision(items)
    }

    fun notebookNotes(titles: List<String>): List<String> = titles
}
