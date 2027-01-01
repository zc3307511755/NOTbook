package app.superbook.notes.domain

import app.superbook.notes.domain.model.AttachmentKind
import java.util.Locale

object AttachmentDisplay {
    const val MISSING_FILE = "附件文件缺失。这条笔记仍可打开，其他内容不受影响。"
    const val MISSING_RECORD = "找不到这个附件。这条笔记仍可打开，其他内容不受影响。"

    fun typeLabel(kind: AttachmentKind): String = when (kind) {
        AttachmentKind.IMAGE -> "图片"
        AttachmentKind.VIDEO -> "视频"
        AttachmentKind.AUDIO -> "录音"
        AttachmentKind.SIGNATURE -> "签名"
    }

    fun formatSize(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "大小未知"
        if (bytes < 1024L) return "$bytes B"
        if (bytes < 1024L * 1024L) {
            val kb = bytes / 1024.0
            return if (kb >= 10.0) "${kb.toInt()} KB" else String.format(Locale.US, "%.1f KB", kb)
        }
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun rowSummary(kind: AttachmentKind, sizeBytes: Long?, missing: Boolean): String {
        val type = typeLabel(kind)
        val size = formatSize(sizeBytes)
        return if (missing) "$type · $size · 文件缺失" else "$type · $size"
    }

    fun missingMessage(recordMissing: Boolean): String =
        if (recordMissing) MISSING_RECORD else MISSING_FILE
}
