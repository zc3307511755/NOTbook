package app.superbook.notes.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL
          AND archivedAt IS NULL
          AND (
            notebookUuid IS NULL
            OR notebookUuid NOT IN (SELECT uuid FROM notebooks WHERE encrypted = 1)
            OR notebookUuid IN (:unlocked)
          )
        ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, pinnedAt DESC, updatedAt DESC
        """
    )
    fun observeTimeline(unlocked: List<String>): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL AND archivedAt IS NULL AND notebookUuid = :notebookUuid
        ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, pinnedAt DESC, updatedAt DESC
        """
    )
    fun observeNotebook(notebookUuid: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL AND archivedAt IS NULL AND notebookUuid IS NULL
        ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, pinnedAt DESC, updatedAt DESC
        """
    )
    fun observeUncategorized(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL AND archivedAt IS NULL
        ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, pinnedAt DESC, updatedAt DESC
        """
    )
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archivedAt IS NOT NULL ORDER BY archivedAt DESC")
    fun observeArchived(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE notebookUuid = :notebookUuid")
    suspend fun allInNotebook(notebookUuid: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): NoteEntity?

    @Query("SELECT * FROM notes")
    suspend fun all(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archivedAt IS NULL AND pinnedAt IS NOT NULL ORDER BY pinnedAt DESC LIMIT :limit")
    suspend fun pinned(limit: Int): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archivedAt IS NULL ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<NoteEntity>

    @Query(
        """
        SELECT notes.* FROM notes
        LEFT JOIN notebooks ON notebooks.uuid = notes.notebookUuid
        WHERE notes.deletedAt IS NULL
          AND notes.archivedAt IS NULL
          AND (
            notes.notebookUuid IS NULL
            OR notebooks.encrypted = 0
            OR notes.notebookUuid IN (:unlocked)
          )
          AND (
            notes.title LIKE '%' || :q || '%' ESCAPE '\'
            OR notes.bodyJson LIKE '%' || :q || '%' ESCAPE '\'
            OR IFNULL(notebooks.name, '') LIKE '%' || :q || '%' ESCAPE '\'
          )
        ORDER BY notes.updatedAt DESC
        """
    )
    suspend fun search(q: String, unlocked: List<String>): List<NoteEntity>

    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL AND archivedAt IS NULL AND notebookUuid IN (:notebookIds)
        """
    )
    suspend fun inNotebooks(notebookIds: List<String>): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Update
    suspend fun update(note: NoteEntity)

    @Query("DELETE FROM notes WHERE uuid = :uuid")
    suspend fun hardDelete(uuid: String)

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun expiredTrash(cutoff: Long): List<NoteEntity>

    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt IS NULL AND archivedAt IS NULL AND favoritedAt IS NOT NULL
        ORDER BY favoritedAt DESC
        """
    )
    fun observeFavorites(): Flow<List<NoteEntity>>
}

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks")
    fun observeEvery(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL ORDER BY CASE WHEN pinnedAt IS NULL THEN 1 ELSE 0 END, sortOrder ASC, createdAt ASC")
    suspend fun allActive(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks")
    suspend fun all(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): NotebookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notebook: NotebookEntity)

    @Query("DELETE FROM notebooks WHERE uuid = :uuid")
    suspend fun hardDelete(uuid: String)
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE noteUuid = :noteUuid")
    suspend fun forNote(noteUuid: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): AttachmentEntity?

    @Query("SELECT * FROM attachments")
    suspend fun all(): List<AttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE uuid = :uuid")
    suspend fun delete(uuid: String)

    @Query("DELETE FROM attachments WHERE noteUuid = :noteUuid")
    suspend fun deleteForNote(noteUuid: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun enabled(): List<ReminderEntity>

    @Query("SELECT * FROM reminders")
    suspend fun all(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE noteUuid = :noteUuid LIMIT 1")
    suspend fun forNote(noteUuid: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE type = :type LIMIT 1")
    suspend fun byType(type: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE uuid = :uuid")
    suspend fun delete(uuid: String)

    @Query("DELETE FROM reminders WHERE noteUuid = :noteUuid")
    suspend fun deleteForNote(noteUuid: String)
}

@Dao
interface CountdownDao {
    @Query("SELECT * FROM countdowns ORDER BY pinned DESC, eventAt ASC")
    fun observeAll(): Flow<List<CountdownEntity>>

    @Query("SELECT * FROM countdowns ORDER BY pinned DESC, eventAt ASC")
    suspend fun all(): List<CountdownEntity>

    @Query("SELECT * FROM countdowns WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): CountdownEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CountdownEntity)

    @Query("DELETE FROM countdowns WHERE uuid = :uuid")
    suspend fun delete(uuid: String)
}

@Dao
interface RestoreTxnDao {
    @Query("SELECT * FROM restore_txns WHERE restoreId = :id LIMIT 1")
    suspend fun get(id: String): RestoreTxnEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(txn: RestoreTxnEntity)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    suspend fun all(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): TagEntity?

    @Query("SELECT * FROM tags WHERE nameKey = :nameKey LIMIT 1")
    suspend fun byKey(nameKey: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tag: TagEntity)

    @Query("DELETE FROM tags WHERE uuid = :uuid")
    suspend fun delete(uuid: String)
}

@Dao
interface NoteTagDao {
    @Query("SELECT * FROM note_tags")
    suspend fun all(): List<NoteTagEntity>

    @Query("SELECT * FROM note_tags WHERE noteUuid = :noteUuid")
    suspend fun forNote(noteUuid: String): List<NoteTagEntity>

    @Query("SELECT tagUuid FROM note_tags WHERE noteUuid = :noteUuid")
    suspend fun tagIdsForNote(noteUuid: String): List<String>

    @Query("SELECT noteUuid FROM note_tags WHERE tagUuid = :tagUuid")
    suspend fun noteIdsForTag(tagUuid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(link: NoteTagEntity)

    @Query("DELETE FROM note_tags WHERE noteUuid = :noteUuid AND tagUuid = :tagUuid")
    suspend fun delete(noteUuid: String, tagUuid: String)

    @Query("DELETE FROM note_tags WHERE noteUuid = :noteUuid")
    suspend fun deleteForNote(noteUuid: String)

    @Query("DELETE FROM note_tags WHERE tagUuid = :tagUuid")
    suspend fun deleteForTag(tagUuid: String)
}

@Dao
interface NoteHistoryDao {
    @Query("SELECT * FROM note_history WHERE noteUuid = :noteUuid ORDER BY savedAt DESC")
    suspend fun forNote(noteUuid: String): List<NoteHistoryEntity>

    @Query("SELECT * FROM note_history WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): NoteHistoryEntity?

    @Query("SELECT * FROM note_history")
    suspend fun all(): List<NoteHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NoteHistoryEntity)

    @Query("DELETE FROM note_history WHERE uuid = :uuid")
    suspend fun delete(uuid: String)

    @Query("DELETE FROM note_history WHERE noteUuid = :noteUuid")
    suspend fun deleteForNote(noteUuid: String)
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates ORDER BY builtIn DESC, sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates ORDER BY builtIn DESC, sortOrder ASC, createdAt ASC")
    suspend fun all(): List<TemplateEntity>

    @Query("SELECT * FROM templates WHERE uuid = :uuid LIMIT 1")
    suspend fun get(uuid: String): TemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TemplateEntity)

    @Query("DELETE FROM templates WHERE uuid = :uuid")
    suspend fun delete(uuid: String)
}
