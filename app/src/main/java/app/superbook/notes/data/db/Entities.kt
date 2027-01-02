package app.superbook.notes.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["notebookUuid"]),
        Index(value = ["updatedAt"]),
        Index(value = ["deletedAt"]),
        Index(value = ["pinnedAt"]),
        Index(value = ["favoritedAt"]),
        Index(value = ["createdAt"]),
        Index(value = ["archivedAt"]),
    ],
)
data class NoteEntity(
    @PrimaryKey val uuid: String,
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
    val dirty: Boolean,
    val backgroundPath: String? = null,
    val favoritedAt: Long? = null,
    val archivedAt: Long? = null,
)

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val encrypted: Boolean,
    val kdfSalt: ByteArray?,
    val wrappedDek: ByteArray?,
    val kdfIterations: Int,
    val revision: Long,
    val dirty: Boolean,
    val recoverySalt: ByteArray? = null,
    val recoveryWrappedDek: ByteArray? = null,
    val recoveryKdfIterations: Int = 0,
    val pinnedAt: Long? = null,
    val color: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NotebookEntity) return false
        return uuid == other.uuid
    }

    override fun hashCode(): Int = uuid.hashCode()
}

@Entity(
    tableName = "attachments",
    indices = [Index(value = ["noteUuid"])],
)
data class AttachmentEntity(
    @PrimaryKey val uuid: String,
    val noteUuid: String,
    val kind: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val encrypted: Boolean,
)

@Entity(
    tableName = "reminders",
    indices = [Index(value = ["noteUuid"]), Index(value = ["requestCode"], unique = true)],
)
data class ReminderEntity(
    @PrimaryKey val uuid: String,
    val noteUuid: String?,
    val type: String,
    val eventAt: Long,
    val leadTimeMinutes: Int,
    val repeatRule: String,
    val enabled: Boolean,
    val requestCode: Int,
    val updatedAt: Long,
)

@Entity(tableName = "countdowns")
data class CountdownEntity(
    @PrimaryKey val uuid: String,
    val title: String,
    val eventAt: Long,
    val countDown: Boolean,
    val repeatYearly: Boolean,
    val backgroundPath: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
)

@Entity(tableName = "restore_txns")
data class RestoreTxnEntity(
    @PrimaryKey val restoreId: String,
    val state: String,
    val createdAt: Long,
)

@Entity(
    tableName = "tags",
    indices = [Index(value = ["nameKey"], unique = true)],
)
data class TagEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val nameKey: String,
    val createdAt: Long,
    val updatedAt: Long,
    val color: String? = null,
)

@Entity(
    tableName = "note_tags",
    primaryKeys = ["noteUuid", "tagUuid"],
    indices = [Index(value = ["tagUuid"]), Index(value = ["noteUuid"])],
)
data class NoteTagEntity(
    val noteUuid: String,
    val tagUuid: String,
)

@Entity(
    tableName = "note_history",
    indices = [Index(value = ["noteUuid"]), Index(value = ["savedAt"])],
)
data class NoteHistoryEntity(
    @PrimaryKey val uuid: String,
    val noteUuid: String,
    val title: String,
    val bodyJson: String,
    val savedAt: Long,
    val encrypted: Boolean,
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val bodyJson: String,
    val builtIn: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long? = null,
)
