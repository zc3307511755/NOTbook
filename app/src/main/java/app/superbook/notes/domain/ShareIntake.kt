package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

enum class ShareStreamKind { IMAGE, MARKDOWN, PLAIN_TEXT, UNSUPPORTED }

data class ShareStreamRef(
    val uri: String,
    val mimeType: String? = null,
    val displayName: String? = null,
)

data class IncomingShare(
    val action: String,
    val mimeType: String? = null,
    val text: String? = null,
    val subject: String? = null,
    val streams: List<ShareStreamRef> = emptyList(),
)

object ShareIntake {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"
    const val LOCKED_APP = "请先解锁后再保存分享内容"
    const val LOCKED_NOTEBOOK = "请先解锁该笔记本"
    const val EMPTY = "没有可保存的分享内容"
    const val UNREADABLE = "无法读取分享的文件"
    const val TOO_LARGE_IMAGE = "图片过大，请选择小于 25 MB 的图片"
    const val TOO_LARGE_FILE = "附件不能超过 100 MB"
    const val UNSUPPORTED = "暂不支持这种分享内容"
    const val TEXT_TOO_LONG = "正文超过 30000 字"

    fun isShareAction(action: String?): Boolean =
        action == ACTION_SEND || action == ACTION_SEND_MULTIPLE

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun refuseIfNotebookLocked(encrypted: Boolean, unlocked: Boolean): String? =
        if (encrypted && !unlocked) LOCKED_NOTEBOOK else null

    fun classify(mimeType: String?, displayName: String?): ShareStreamKind {
        val mime = mimeType.orEmpty().lowercase()
        val name = displayName.orEmpty().lowercase()
        if (mime.startsWith("image/")) return ShareStreamKind.IMAGE
        if (isMarkdown(mime, name)) return ShareStreamKind.MARKDOWN
        if (mime.startsWith("text/") || isPlainName(name) || mime == "application/octet-stream" && isPlainName(name)) {
            return ShareStreamKind.PLAIN_TEXT
        }
        if (mime.isBlank() && (isPlainName(name) || isMarkdownName(name))) {
            return if (isMarkdownName(name)) ShareStreamKind.MARKDOWN else ShareStreamKind.PLAIN_TEXT
        }
        if (mime == "application/octet-stream" && isMarkdownName(name)) return ShareStreamKind.MARKDOWN
        return ShareStreamKind.UNSUPPORTED
    }

    fun imageLimitBytes(): Long = Limits.MAX_IMAGE_BYTES

    fun fileLimitBytes(kind: ShareStreamKind): Long = when (kind) {
        ShareStreamKind.IMAGE -> Limits.MAX_IMAGE_BYTES
        ShareStreamKind.MARKDOWN, ShareStreamKind.PLAIN_TEXT -> Limits.MAX_NOTE_CHARS.toLong() * 4
        ShareStreamKind.UNSUPPORTED -> 0L
    }

    fun tooLargeMessage(kind: ShareStreamKind): String = when (kind) {
        ShareStreamKind.IMAGE -> TOO_LARGE_IMAGE
        else -> "分享的文件过大，无法保存"
    }

    fun documentFromText(text: String, markdown: Boolean): NoteDocument {
        val trimmed = text.replace("\r\n", "\n").replace('\r', '\n')
        val doc = if (markdown) {
            MarkdownCodec.importAsNewDocument(trimmed)
        } else {
            val blocks = trimmed.split('\n').map { NoteBlock.Paragraph(text = it) }
            if (blocks.isEmpty()) NoteDocument.empty() else NoteDocument(blocks)
        }
        require(doc.charCount() <= Limits.MAX_NOTE_CHARS) { TEXT_TOO_LONG }
        return doc
    }

    fun combineText(subject: String?, text: String?): String {
        val body = text.orEmpty().trim()
        val title = subject.orEmpty().trim()
        return when {
            title.isBlank() -> body
            body.isBlank() -> title
            body.startsWith(title) -> body
            else -> "$title\n$body"
        }
    }

    private fun isMarkdown(mime: String, name: String): Boolean =
        mime == "text/markdown" || mime == "text/x-markdown" || mime == "application/markdown" || isMarkdownName(name)

    private fun isMarkdownName(name: String): Boolean =
        name.endsWith(".md") || name.endsWith(".markdown") || name.endsWith(".mdown")

    private fun isPlainName(name: String): Boolean =
        name.endsWith(".txt") || name.endsWith(".text") || name.endsWith(".csv")
}
