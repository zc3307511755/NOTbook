package app.superbook.notes.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupHeader(
    val magic: String = BackupCodec.MAGIC,
    val version: Int = 1,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int,
    val saltB64: String,
    val createdAt: Long,
    val app: String = "Superbook",
)

@Serializable
data class BackupPayload(
    val notes: List<BackupNote>,
    val notebooks: List<BackupNotebook>,
    val attachments: List<BackupAttachment>,
    val reminders: List<BackupReminder>,
    val countdowns: List<BackupCountdown>,
    val tags: List<BackupTag> = emptyList(),
    val noteTags: List<BackupNoteTag> = emptyList(),
    val templates: List<BackupTemplate> = emptyList(),
    val history: List<BackupNoteHistory> = emptyList(),
)

@Serializable
data class BackupNoteHistory(
    val uuid: String,
    val noteUuid: String,
    val title: String,
    val bodyJson: String,
    val savedAt: Long,
    val encrypted: Boolean,
)

@Serializable
data class BackupNote(
    val uuid: String,
    val title: String,
    val bodyJson: String,
    val notebookUuid: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long?,
    val deletedAt: Long?,
    val paperId: String,
    val charCount: Int,
    val attachmentCount: Int,
    val encrypted: Boolean,
    val revision: Long,
    val deviceId: String,
    val backgroundPath: String? = null,
    val favoritedAt: Long? = null,
    val archivedAt: Long? = null,
)

@Serializable
data class BackupNotebook(
    val uuid: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val encrypted: Boolean,
    val kdfSaltB64: String?,
    val wrappedDekB64: String?,
    val kdfIterations: Int,
    val revision: Long,
    val recoverySaltB64: String? = null,
    val recoveryWrappedDekB64: String? = null,
    val recoveryKdfIterations: Int = 0,
    val pinnedAt: Long? = null,
    val color: String? = null,
)

@Serializable
data class BackupAttachment(
    val uuid: String,
    val noteUuid: String,
    val kind: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val encrypted: Boolean,
    val zipEntry: String,
    val sha256B64: String? = null,
)

@Serializable
data class BackupReminder(
    val uuid: String,
    val noteUuid: String?,
    val type: String,
    val eventAt: Long,
    val leadTimeMinutes: Int,
    val repeatRule: String,
    val enabled: Boolean,
    val requestCode: Int,
    val updatedAt: Long,
)

@Serializable
data class BackupTag(
    val uuid: String,
    val name: String,
    val nameKey: String,
    val createdAt: Long,
    val updatedAt: Long,
    val color: String? = null,
)

@Serializable
data class BackupNoteTag(
    val noteUuid: String,
    val tagUuid: String,
)

@Serializable
data class BackupTemplate(
    val uuid: String,
    val name: String,
    val bodyJson: String,
    val builtIn: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupCountdown(
    val uuid: String,
    val title: String,
    val eventAt: Long,
    val countDown: Boolean,
    val repeatYearly: Boolean,
    val backgroundPath: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
)

data class BackupPreview(
    val createdAt: Long,
    val noteCount: Int,
    val notebookCount: Int,
    val attachmentCount: Int,
    val reminderCount: Int,
    val countdownCount: Int,
    val conflicts: List<BackupConflict>,
)

data class BackupConflict(
    val uuid: String,
    val title: String,
    val localUpdatedAt: Long,
    val backupUpdatedAt: Long,
    val encrypted: Boolean = false,
    val notebookUuid: String? = null,
    val notebookName: String? = null,
)

enum class ConflictChoice { KEEP_LOCAL, OVERWRITE, IMPORT_COPY }

data class RestoreResult(
    val skippedEncrypted: Int = 0,
    val skippedTrashedBackup: Int = 0,
) {
    fun summarySuffix(): String {
        val parts = buildList {
            if (skippedEncrypted > 0) add("有 $skippedEncrypted 条加密笔记因笔记本密钥不一致未覆盖")
            if (skippedTrashedBackup > 0) add("有 $skippedTrashedBackup 条备份里已删除的笔记未覆盖本地仍在用的笔记")
        }
        return if (parts.isEmpty()) "" else "。" + parts.joinToString("；")
    }
}
