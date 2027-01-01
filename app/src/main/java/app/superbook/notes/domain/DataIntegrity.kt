package app.superbook.notes.domain

data class IntegrityIssue(
    val kind: Kind,
    val path: String,
    val detail: String,
) {
    enum class Kind { MISSING_ATTACHMENT, ORPHAN_FILE, MISSING_BACKGROUND }
}

data class IntegrityReport(
    val missingAttachments: List<IntegrityIssue>,
    val orphanFiles: List<IntegrityIssue>,
    val missingBackgrounds: List<IntegrityIssue>,
) {
    val issueCount: Int get() = missingAttachments.size + orphanFiles.size + missingBackgrounds.size
    val healthy: Boolean get() = issueCount == 0

    fun chineseSummary(): String {
        if (healthy) return "检查完成：笔记、附件和文件一致。没有自动删除任何数据。"
        return buildString {
            append("检查完成：发现 ")
            val parts = buildList {
                if (missingAttachments.isNotEmpty()) add("${missingAttachments.size} 个缺失附件")
                if (orphanFiles.isNotEmpty()) add("${orphanFiles.size} 个孤立文件")
                if (missingBackgrounds.isNotEmpty()) add("${missingBackgrounds.size} 个缺失背景")
            }
            append(parts.joinToString("，"))
            append("。这些项目都还保留着，没有自动删除。")
        }
    }
}

object DataIntegrity {
    fun evaluate(
        attachmentPaths: Collection<String>,
        existingAttachmentFiles: Collection<String>,
        referencedBackgrounds: Collection<String>,
        existingBackgrounds: Collection<String>,
    ): IntegrityReport {
        val referenced = attachmentPaths.filter { it.isNotBlank() }.toSet()
        val present = existingAttachmentFiles.filter { it.isNotBlank() }.toSet()
        val missing = referenced.filter { it !in present }.sorted().map {
            IntegrityIssue(IntegrityIssue.Kind.MISSING_ATTACHMENT, it, "数据库有记录，但文件不存在")
        }
        val orphans = present.filter { it !in referenced }.sorted().map {
            IntegrityIssue(IntegrityIssue.Kind.ORPHAN_FILE, it, "文件存在，但数据库没有对应记录")
        }
        val backgroundPresent = existingBackgrounds.toSet()
        val missingBackgrounds = referencedBackgrounds.filter { it.isNotBlank() && it !in backgroundPresent }.sorted().map {
            IntegrityIssue(IntegrityIssue.Kind.MISSING_BACKGROUND, it, "背景文件不存在")
        }
        return IntegrityReport(missing, orphans, missingBackgrounds)
    }
}
