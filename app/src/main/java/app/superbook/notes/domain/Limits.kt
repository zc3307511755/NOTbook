package app.superbook.notes.domain

object Limits {
    const val MAX_NOTE_CHARS = 30_000
    const val MAX_ATTACHMENTS = 30
    const val LARGE_VIDEO_BYTES = 100L * 1024L * 1024L
    const val MAX_IMAGE_BYTES = 25L * 1024L * 1024L
    const val TRASH_RETENTION_DAYS = 30
    const val AUTOSAVE_DELAY_MS = 500L
    const val TITLE_MAX = 80
    const val MAX_BACKUP_BYTES = 200L * 1024L * 1024L
    const val MAX_MARKDOWN_ZIP_BYTES = 50L * 1024L * 1024L
    const val MAX_MARKDOWN_ZIP_UNCOMPRESSED_BYTES = 80L * 1024L * 1024L
    const val MAX_COUNTDOWN_IMPORT_BYTES = 2L * 1024L * 1024L
    const val MAX_TEMPLATE_IMPORT_BYTES = 2L * 1024L * 1024L
    const val MAX_TAG_IMPORT_BYTES = 2L * 1024L * 1024L
}
