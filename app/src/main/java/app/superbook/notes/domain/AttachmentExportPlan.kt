package app.superbook.notes.domain

import app.superbook.notes.data.db.AttachmentEntity
import app.superbook.notes.domain.model.AttachmentKind

object AttachmentExportPlan {
    const val PRIVACY_NOTICE = "导出的附件是原始文件，不是加密备份。这些文件离开应用后不再受应用内加密保护。"
    const val LOCKED_NOTE = "请先解锁后再导出附件"
    const val EMPTY = "这条笔记没有可导出的附件"
    const val SUCCESS_PREFIX = "已导出附件。这不是加密备份。"

    fun refuseIfLocked(appLocked: Boolean, noteLocked: Boolean): String? {
        return if (appLocked || noteLocked) LOCKED_NOTE else null
    }

    fun originalFileName(attachment: AttachmentEntity, used: MutableSet<String>): String {
        val ext = extensionOf(attachment)
        val kind = kindLabel(attachment.kind)
        val base = sanitize("$kind-${attachment.uuid.take(8)}")
        var name = if (ext.isBlank()) base else "$base.$ext"
        var index = 2
        while (!used.add(name.lowercase())) {
            name = if (ext.isBlank()) "$base-$index" else "$base-$index.$ext"
            index += 1
        }
        return name
    }

    fun extensionOf(attachment: AttachmentEntity): String {
        val path = attachment.relativePath.removeSuffix(".sbx")
        val fromPath = path.substringAfterLast('.', missingDelimiterValue = "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
        if (fromPath.isNotBlank() && fromPath.length <= 8) return fromPath
        return when (attachment.mimeType.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "audio/mp4", "audio/aac", "audio/m4a" -> "m4a"
            "audio/mpeg" -> "mp3"
            else -> ""
        }
    }

    private fun kindLabel(kind: String): String = when (runCatching { AttachmentKind.valueOf(kind) }.getOrNull()) {
        AttachmentKind.IMAGE -> "图片"
        AttachmentKind.VIDEO -> "视频"
        AttachmentKind.AUDIO -> "录音"
        AttachmentKind.SIGNATURE -> "签名"
        null -> "附件"
    }

    private fun sanitize(raw: String): String {
        val cleaned = raw.replace(Regex("""[\\/:*?"<>|\n\r]"""), "_").trim().ifBlank { "附件" }
        return cleaned.take(80)
    }
}
