package app.superbook.notes.domain

object FileOpenIntake {
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val LOCKED_APP = "请先解锁后再打开文件"
    const val LOCKED_NOTEBOOK = "请先解锁该笔记本"
    const val EMPTY = "没有可打开的文件内容"
    const val UNREADABLE = "无法读取这个文件"
    const val UNSUPPORTED = "暂不支持打开这种文件"
    const val TOO_LARGE = "文件过大，无法打开"
    const val TEXT_TOO_LONG = "正文超过 30000 字"
    const val ERROR_TITLE = "无法打开文件"

    fun isViewAction(action: String?): Boolean = action == ACTION_VIEW

    fun isFileScheme(scheme: String?): Boolean {
        val value = scheme.orEmpty().lowercase()
        return value == "content" || value == "file"
    }

    fun isFileOpen(action: String?, scheme: String?): Boolean =
        isViewAction(action) && isFileScheme(scheme)

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun refuseIfNotebookLocked(encrypted: Boolean, unlocked: Boolean): String? =
        if (encrypted && !unlocked) LOCKED_NOTEBOOK else null

    fun isSupported(mimeType: String?, displayName: String?): Boolean {
        val kind = ShareIntake.classify(mimeType, displayName)
        return kind == ShareStreamKind.MARKDOWN || kind == ShareStreamKind.PLAIN_TEXT
    }

    fun isMarkdown(mimeType: String?, displayName: String?): Boolean =
        ShareIntake.classify(mimeType, displayName) == ShareStreamKind.MARKDOWN

    fun mapShareError(message: String?): String {
        val text = message.orEmpty()
        return when {
            text == ShareIntake.LOCKED_APP -> LOCKED_APP
            text == ShareIntake.LOCKED_NOTEBOOK -> LOCKED_NOTEBOOK
            text == ShareIntake.EMPTY -> EMPTY
            text == ShareIntake.UNREADABLE -> UNREADABLE
            text == ShareIntake.UNSUPPORTED -> UNSUPPORTED
            text == ShareIntake.TEXT_TOO_LONG -> TEXT_TOO_LONG
            text.contains("过大") || text.contains("超过") -> TOO_LARGE
            text.isBlank() -> UNREADABLE
            else -> text
        }
    }
}
