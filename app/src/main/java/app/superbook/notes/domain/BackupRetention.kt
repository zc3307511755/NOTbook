package app.superbook.notes.domain

data class BackupFileStamp(
    val name: String,
    val modifiedAt: Long,
    val verified: Boolean,
)

object BackupRetention {
    const val KEEP = 7
    const val PREFIX = "superbook-auto-"
    const val SUFFIX = ".sbk"
    const val TEMP_SUFFIX = ".part"

    fun isAutoBackupName(name: String): Boolean {
        if (!name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) return false
        if (name.endsWith(TEMP_SUFFIX) || name.contains(".part")) return false
        return true
    }

    fun isTempName(name: String): Boolean =
        name.startsWith(PREFIX) && (name.endsWith(TEMP_SUFFIX) || name.contains(".part"))

    fun filesToDelete(
        files: List<BackupFileStamp>,
        newBackupVerified: Boolean,
        keep: Int = KEEP,
    ): List<String> {
        if (!newBackupVerified) return emptyList()
        val successful = files
            .filter { it.verified && isAutoBackupName(it.name) }
            .sortedWith(compareByDescending<BackupFileStamp> { it.modifiedAt }.thenByDescending { it.name })
        if (successful.size <= keep) return emptyList()
        return successful.drop(keep).map { it.name }
    }
}
