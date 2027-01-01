package app.superbook.notes.domain

data class MarkdownZipImportResult(
    val imported: Int,
    val skipped: Int,
    val redirectedLocked: Int,
    val createdNotebooks: Int,
)

object AllNotesMarkdownImport {
    const val ACTION = "导入 Markdown 压缩包"
    const val UNCATEGORIZED = AllNotesMarkdownExport.UNCATEGORIZED
    const val NEVER_OVERWRITE = "每个可读的 Markdown 文件都会新建一条笔记，不会覆盖已有笔记。"
    const val LOCAL_ONLY = "导入只在本机进行，不会上传压缩包或笔记。"
    const val EXISTING_STAY = "原来的单文件 Markdown 导入仍然可用。"
    const val FOLDERS = "压缩包里的笔记本文件夹会对应同名笔记本。没有的笔记本会新建。未分类文件夹里的笔记会放进未分类。"
    const val LOCKED_APP = "请先解锁后再导入"
    const val UNREADABLE_ZIP = "这个压缩包读不出来，现有笔记没有改动。"
    const val TOO_LARGE_ZIP = "压缩包过大，无法导入。现有笔记没有改动。"
    const val EMPTY = "压缩包里没有可导入的 Markdown 文件。现有笔记没有改动。"
    const val NOTICE = NEVER_OVERWRITE + " " + FOLDERS + " " + LOCAL_ONLY + " " + EXISTING_STAY

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun isMarkdownName(name: String): Boolean {
        val lower = name.substringAfterLast('/').lowercase()
        return lower.endsWith(".md") || lower.endsWith(".markdown")
    }

    fun isIgnoredPath(path: String): Boolean {
        val normalized = normalizePath(path) ?: return true
        val parts = normalized.split('/')
        if (parts.any { it.startsWith(".") || it.equals("__MACOSX", ignoreCase = true) }) return true
        val file = parts.last()
        return file.equals(".ds_store", ignoreCase = true)
    }

    fun normalizePath(path: String): String? {
        val cleaned = path.replace('\\', '/').trim().trimStart('/')
        if (cleaned.isBlank()) return null
        val parts = cleaned.split('/').filter { it.isNotBlank() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    fun folderName(path: String): String? {
        val normalized = normalizePath(path) ?: return null
        val parts = normalized.split('/')
        if (parts.size < 2) return null
        val folder = parts.first().trim()
        if (folder.isBlank() || folder == UNCATEGORIZED) return null
        return folder
    }

    fun skippedMessage(skipped: Int): String =
        if (skipped <= 0) "" else "跳过了 $skipped 个无法导入的文件。"

    fun redirectedMessage(redirectedLocked: Int): String =
        if (redirectedLocked <= 0) {
            ""
        } else {
            "有 $redirectedLocked 条笔记对应的笔记本已锁定且尚未解锁，已放进未分类。"
        }

    fun resultMessage(result: MarkdownZipImportResult): String {
        if (result.imported <= 0 && result.skipped <= 0 && result.redirectedLocked <= 0) return EMPTY
        val parts = mutableListOf<String>()
        if (result.imported > 0) {
            parts += "已导入 ${result.imported} 条新笔记，没有覆盖已有笔记。"
        } else {
            parts += "没有导入新笔记。现有笔记没有改动。"
        }
        skippedMessage(result.skipped).takeIf { it.isNotBlank() }?.let { parts += it }
        redirectedMessage(result.redirectedLocked).takeIf { it.isNotBlank() }?.let { parts += it }
        if (result.createdNotebooks > 0) {
            parts += "新建了 ${result.createdNotebooks} 个笔记本。"
        }
        parts += "导入只留在这台手机。"
        return parts.joinToString(" ")
    }
}
