package app.superbook.notes.data.repo

import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.AttachmentEntity
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NoteHistoryEntity
import app.superbook.notes.data.db.NoteTagEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.db.TemplateEntity
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarNoteStamp
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.NoteTemplates
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.SearchFilterMath
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.SearchableNote
import app.superbook.notes.domain.TagNames
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.domain.BatchArchiveResult
import app.superbook.notes.domain.BatchFavorite
import app.superbook.notes.domain.BatchFavoriteResult
import app.superbook.notes.domain.BatchTagResult
import app.superbook.notes.domain.BatchUnarchiveResult
import app.superbook.notes.domain.BatchUnfavoriteResult
import app.superbook.notes.domain.BatchRemoveTagResult
import app.superbook.notes.domain.ArchiveExportItem
import app.superbook.notes.domain.ArchiveExportPlan
import app.superbook.notes.domain.BatchRemoveRecentResult
import app.superbook.notes.domain.CalendarDayExportItem
import app.superbook.notes.domain.CalendarDayExportPlan
import app.superbook.notes.domain.CalendarMonthExportItem
import app.superbook.notes.domain.CalendarMonthExportPlan
import app.superbook.notes.domain.SearchResultsExportItem
import app.superbook.notes.domain.SearchResultsExportPlan
import app.superbook.notes.domain.FavoriteExportItem
import app.superbook.notes.domain.FavoriteExportPlan
import app.superbook.notes.domain.UnfinishedTodoExportItem
import app.superbook.notes.domain.UnfinishedTodoExportPlan
import app.superbook.notes.domain.UpcomingReminderExport
import app.superbook.notes.domain.UpcomingReminderExportPlan
import app.superbook.notes.domain.FavoriteSearch
import app.superbook.notes.domain.TagNotesExportItem
import app.superbook.notes.domain.TagNotesExportPlan
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.UnusedTags
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.NoteDuplicate
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.NoteMerge
import app.superbook.notes.domain.NoteMergeSource
import app.superbook.notes.domain.NotePlainCopy
import app.superbook.notes.domain.UnfinishedTodoItem
import app.superbook.notes.domain.UnfinishedTodos
import app.superbook.notes.domain.NoteWordCount
import app.superbook.notes.domain.NotebookColors
import app.superbook.notes.domain.NotebookDuplicate
import app.superbook.notes.domain.NotebookOrder
import app.superbook.notes.domain.RecoveryKeys
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.crypto.SecretKey

class NotesRepository(
    private val db: AppDatabase,
    private val files: AttachmentStore,
    private val settings: SettingsStore,
    val session: UnlockSession,
) {
    var onDataChanged: (() -> Unit)? = null

    private fun changed() {
        runCatching { onDataChanged?.invoke() }
    }

    fun notifyDataChanged() = changed()

    suspend fun <T> inTransaction(block: suspend () -> T): T = db.withTransaction { block() }
    fun observeTimeline(): Flow<List<NoteEntity>> =
        combine(db.notes().observeActive(), db.notebooks().observeAll(), session.revision) { notes, notebooks, _ ->
            val encryptedIds = notebooks.filter { it.encrypted }.map { it.uuid }.toSet()
            val unlocked = session.unlockedNotebookIds()
            notes.filter { note ->
                val nb = note.notebookUuid
                nb == null || nb !in encryptedIds || nb in unlocked
            }
        }

    fun notebooks(): Flow<List<NotebookEntity>> = db.notebooks().observeAll()
    fun trashNotebooks(): Flow<List<NotebookEntity>> =
        combine(db.notebooks().observeTrash(), session.revision) { notebooks, _ ->
            notebooks.filter { notebook ->
                !notebook.encrypted || session.isNotebookUnlocked(notebook.uuid)
            }
        }

    fun trash(): Flow<List<NoteEntity>> =
        combine(db.notes().observeTrash(), db.notebooks().observeEvery(), session.revision) { notes, notebooks, _ ->
            val encryptedIds = notebooks.filter { it.encrypted }.map { it.uuid }.toSet()
            val unlocked = session.unlockedNotebookIds()
            notes.filter { note ->
                val nb = note.notebookUuid
                nb == null || nb !in encryptedIds || nb in unlocked
            }
        }

    fun observeArchived(): Flow<List<NoteEntity>> =
        combine(db.notes().observeArchived(), db.notebooks().observeEvery(), session.revision) { notes, _, _ ->
            notes
        }
    fun countdowns(): Flow<List<CountdownEntity>> = db.countdowns().observeAll()
    fun notesInNotebook(uuid: String): Flow<List<NoteEntity>> = db.notes().observeNotebook(uuid)

    fun notesUncategorized(): Flow<List<NoteEntity>> = db.notes().observeUncategorized()

    fun observeActiveNotes(): Flow<List<NoteEntity>> = db.notes().observeActive()

    suspend fun notesSnapshotInNotebook(uuid: String): List<NoteEntity> = db.notes().allInNotebook(uuid)

    suspend fun seedIfNeeded() {
        val current = settings.current()
        settings.ensureDeviceId()
        seedTemplatesIfNeeded()
        if (current.seeded) return
        if (db.notebooks().all().isNotEmpty()) {
            settings.setSeeded()
            return
        }
        val now = System.currentTimeMillis()
        listOf("日记", "待办", "灵感", "购物").forEachIndexed { index, name ->
            db.notebooks().upsert(
                NotebookEntity(
                    uuid = UUID.randomUUID().toString(),
                    name = name,
                    sortOrder = index,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    encrypted = false,
                    kdfSalt = null,
                    wrappedDek = null,
                    kdfIterations = CryptoEngine.PBKDF2_ITERATIONS,
                    revision = 1,
                    dirty = true,
                )
            )
        }
        settings.setSeeded()
        seedTemplatesIfNeeded()
        changed()
    }

    suspend fun seedTemplatesIfNeeded() {
        if (db.templates().all().isNotEmpty()) return
        val now = System.currentTimeMillis()
        NoteTemplates.builtIns.forEachIndexed { index, item ->
            db.templates().upsert(
                TemplateEntity(
                    uuid = item.uuid,
                    name = item.name,
                    bodyJson = NoteDocument.stringify(item.document),
                    builtIn = true,
                    sortOrder = index,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun getNote(uuid: String): NoteEntity? = db.notes().get(uuid)
    suspend fun getNotebook(uuid: String): NotebookEntity? = db.notebooks().get(uuid)
    suspend fun allNotes(): List<NoteEntity> = db.notes().all()
    suspend fun allNotebooks(): List<NotebookEntity> = db.notebooks().all()
    suspend fun allAttachments(): List<AttachmentEntity> = db.attachments().all()
    suspend fun allReminders(): List<ReminderEntity> = db.reminders().all()
    suspend fun allCountdowns(): List<CountdownEntity> = db.countdowns().all()
    suspend fun attachmentsFor(noteUuid: String) = db.attachments().forNote(noteUuid)
    suspend fun reminderFor(noteUuid: String) = db.reminders().forNote(noteUuid)
    suspend fun reminderByUuid(uuid: String) = db.reminders().get(uuid)
    suspend fun dailyReminder() = db.reminders().byType(ReminderTypes.DAILY_WRITE)
    suspend fun enabledReminders() = db.reminders().enabled()
    suspend fun countdownReminder(countdownUuid: String) =
        db.reminders().get(app.superbook.notes.domain.CountdownReminderMath.reminderUuid(countdownUuid))

    suspend fun lockedNotebookNames(): List<String> =
        db.notebooks().allActive()
            .filter { it.encrypted && !session.isNotebookUnlocked(it.uuid) }
            .map { it.name }

    suspend fun search(query: String, filters: SearchFilters = SearchFilters()): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank() && !filters.isActive()) return@withContext emptyList()
        val candidates = if (q.isBlank()) {
            visibleActiveNotes()
        } else {
            val like = escapeLike(q)
            val fromSql = db.notes().search(like, unlockedIds())
            val openEncrypted = db.notebooks().allActive().filter { notebook ->
                notebook.encrypted && session.isNotebookUnlocked(notebook.uuid)
            }
            val fromOpen = if (openEncrypted.isEmpty()) {
                emptyList()
            } else {
                val names = openEncrypted.associate { it.uuid to it.name }
                db.notes().inNotebooks(openEncrypted.map { it.uuid }).filter { note ->
                    val notebookName = note.notebookUuid?.let { names[it] }.orEmpty()
                    val title = displayTitle(note)
                    val body = runCatching { decodeDocument(note).plainText() }.getOrDefault("")
                    title.contains(q, ignoreCase = true) ||
                        body.contains(q, ignoreCase = true) ||
                        notebookName.contains(q, ignoreCase = true)
                }
            }
            (fromSql + fromOpen).distinctBy { it.uuid }
        }
        val reminderIds = db.reminders().enabled().mapNotNull { it.noteUuid }.toSet()
        val attachments = db.attachments().all().groupBy { it.noteUuid }
        val tagLinks = db.noteTags().all().groupBy { it.noteUuid }
        candidates.filter { note ->
            note.deletedAt == null && note.archivedAt == null &&
            SearchFilterMath.matches(
                SearchableNote(
                    uuid = note.uuid,
                    notebookUuid = note.notebookUuid,
                    pinned = note.pinnedAt != null,
                    favorite = note.favoritedAt != null,
                    hasReminder = note.uuid in reminderIds,
                    attachmentKinds = attachments[note.uuid].orEmpty().map { it.kind }.toSet(),
                    tagUuids = tagLinks[note.uuid].orEmpty().map { it.tagUuid }.toSet(),
                    visible = isNoteVisible(note),
                ),
                filters,
            )
        }.sortedByDescending { it.updatedAt }
    }

    suspend fun searchTrash(query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        db.notes().all()
            .filter { it.deletedAt != null }
            .filterVisibleIncludingLockedNotebooks()
            .filter { note ->
                val title = displayTitle(note)
                val body = runCatching { decodeDocument(note).plainText() }.getOrDefault("")
                title.contains(q, ignoreCase = true) || body.contains(q, ignoreCase = true)
            }
            .sortedByDescending { it.deletedAt ?: 0L }
    }

    suspend fun searchInNotebook(notebookUuid: String?, query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        if (notebookUuid != null) {
            val notebook = db.notebooks().get(notebookUuid) ?: return@withContext emptyList()
            if (notebook.encrypted && !session.isNotebookUnlocked(notebookUuid)) {
                return@withContext emptyList()
            }
        }
        db.notes().all()
            .filter {
                app.superbook.notes.domain.NotebookNoteSearch.isLiveInNotebook(
                    notebookUuid = it.notebookUuid,
                    targetNotebookUuid = notebookUuid,
                    deletedAt = it.deletedAt,
                    archivedAt = it.archivedAt,
                )
            }
            .filter { note ->
                if (notebookUuid == null) !note.encrypted && !isNoteLocked(note) else !isNoteLocked(note)
            }
            .filter { note ->
                val title = displayTitle(note)
                val body = runCatching {
                    app.superbook.notes.domain.NoteWordCount.visibleText(decodeDocument(note))
                }.getOrDefault("")
                app.superbook.notes.domain.NotebookNoteSearch.matches(title, body, q)
            }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun searchFavorites(query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        db.notes().all()
            .filter {
                app.superbook.notes.domain.FavoriteSearch.isLiveFavorite(
                    favoritedAt = it.favoritedAt,
                    deletedAt = it.deletedAt,
                    archivedAt = it.archivedAt,
                )
            }
            .filterVisible()
            .filter { note ->
                val title = displayTitle(note)
                val body = runCatching { NoteWordCount.visibleText(decodeDocument(note)) }.getOrDefault("")
                app.superbook.notes.domain.FavoriteSearch.matches(title, body, q)
            }
    }

    suspend fun liveNotesForTag(tagUuid: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val ids = db.noteTags().noteIdsForTag(tagUuid).toSet()
        db.notes().all()
            .filter { it.uuid in ids && app.superbook.notes.domain.TagNotes.isLive(it.deletedAt, it.archivedAt) }
            .filterVisible()
            .sortedByDescending { it.updatedAt }
    }

    suspend fun searchLiveNotesForTag(tagUuid: String, query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val notes = liveNotesForTag(tagUuid)
        if (q.isBlank()) return@withContext notes
        notes.filter { note ->
            val title = displayTitle(note)
            val body = runCatching { NoteWordCount.visibleText(decodeDocument(note)) }.getOrDefault("")
            app.superbook.notes.domain.TagNotesSearch.matches(title, body, q)
        }
    }

    suspend fun searchUnfinishedTodos(query: String): List<UnfinishedTodoItem> = withContext(Dispatchers.IO) {
        app.superbook.notes.domain.UnfinishedTodoSearch.filter(unfinishedTodos(), query)
    }

    suspend fun searchUpcomingReminders(
        query: String,
        now: Long = System.currentTimeMillis(),
    ): List<app.superbook.notes.domain.UpcomingReminderItem> = withContext(Dispatchers.IO) {
        app.superbook.notes.domain.UpcomingReminderSearch.filter(upcomingReminders(now), query)
    }

    suspend fun searchRecentOpens(query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        val order = settings.current().recentOpens.map { it.uuid }
        val byId = db.notes().all().associateBy { it.uuid }
        order.mapNotNull { byId[it] }
            .filter {
                app.superbook.notes.domain.RecentOpenSearch.isLiveRecent(it.deletedAt, it.archivedAt)
            }
            .filterVisible()
            .filter { note ->
                val title = displayTitle(note)
                val body = runCatching { NoteWordCount.visibleText(decodeDocument(note)) }.getOrDefault("")
                app.superbook.notes.domain.RecentOpenSearch.matches(title, body, q)
            }
    }

    suspend fun searchArchived(query: String): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        db.notes().all()
            .filter { ArchiveSearch.isArchivedCandidate(it.deletedAt, it.archivedAt) }
            .filterVisibleIncludingLockedNotebooks()
            .filter { note ->
                val title = displayTitle(note)
                val body = runCatching { NoteWordCount.visibleText(decodeDocument(note)) }.getOrDefault("")
                ArchiveSearch.matches(title, body, q)
            }
            .sortedByDescending { it.archivedAt ?: 0L }
    }

    suspend fun plainTextForCopy(uuid: String): String = withContext(Dispatchers.IO) {
        val note = db.notes().get(uuid) ?: error("笔记不存在")
        require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再操作" }
        val notebook = note.notebookUuid?.let { db.notebooks().get(it) }
        if (notebook?.encrypted == true && !session.isNotebookUnlocked(notebook.uuid)) {
            error(NotePlainCopy.LOCKED)
        }
        NotePlainCopy.fromDocument(decodeDocument(note))
    }

    suspend fun createNote(
        notebookUuid: String? = null,
        document: NoteDocument = NoteDocument.empty(),
        paperId: String? = null,
        createdAt: Long? = null,
        templateUuid: String? = null,
    ): NoteEntity {
        val now = createdAt ?: System.currentTimeMillis()
        val initial = if (templateUuid.isNullOrBlank()) {
            document
        } else {
            val template = db.templates().get(templateUuid)
            if (template == null) document else NoteTemplates.initializeNewNote(NoteDocument.parse(template.bodyJson))
        }
        val paper = paperId ?: settings.current().defaultPaper
        val notebook = notebookUuid?.let { db.notebooks().get(it) }
        if (notebook?.deletedAt != null) error("笔记本已删除")
        if (notebook?.encrypted == true && !session.isNotebookUnlocked(notebook.uuid)) {
            error("请先解锁笔记本")
        }
        val stored = protectForStorage(initial, notebookUuid)
        val note = NoteEntity(
            uuid = UUID.randomUUID().toString(),
            title = stored.title,
            bodyJson = stored.bodyJson,
            notebookUuid = notebookUuid,
            createdAt = now,
            updatedAt = now,
            pinnedAt = null,
            deletedAt = null,
            paperId = paper,
            charCount = initial.charCount(),
            attachmentCount = initial.attachmentCount(),
            encrypted = stored.encrypted,
            revision = 1,
            deviceId = settings.ensureDeviceId(),
            dirty = true,
        )
        db.notes().upsert(note)
        changed()
        return note
    }

    suspend fun duplicateNote(uuid: String): NoteEntity = duplicateNoteInto(
        uuid = uuid,
        targetNotebookUuid = null,
        markCopyTitle = true,
        keepSourceNotebook = true,
    )

    suspend fun duplicateNotebook(uuid: String): NotebookEntity = withContext(Dispatchers.IO) {
        val source = db.notebooks().get(uuid) ?: error("笔记本不存在")
        if (source.deletedAt != null) error("笔记本已删除")
        if (source.encrypted && !session.isNotebookUnlocked(uuid)) error(NotebookDuplicate.LOCKED)
        val created = createNotebook(NotebookDuplicate.copyName(source.name))
        try {
            val live = db.notes().allInNotebook(uuid)
                .filter { it.deletedAt == null && it.archivedAt == null }
                .sortedByDescending { it.updatedAt }
            live.forEach { note ->
                duplicateNoteInto(
                    uuid = note.uuid,
                    targetNotebookUuid = created.uuid,
                    markCopyTitle = false,
                    keepSourceNotebook = false,
                )
            }
            getNotebook(created.uuid) ?: created
        } catch (t: Throwable) {
            runCatching { permanentlyDeleteNotebook(created.uuid) }
            throw t
        }
    }

    private suspend fun duplicateNoteInto(
        uuid: String,
        targetNotebookUuid: String?,
        markCopyTitle: Boolean,
        keepSourceNotebook: Boolean,
    ): NoteEntity = withContext(Dispatchers.IO) {
        val source = requireOpenNote(uuid)
        val document = decodeDocument(source)
        val sourceAttachments = db.attachments().forNote(uuid).associateBy { it.uuid }
        val decryptKey = if (source.encrypted) {
            val notebookId = source.notebookUuid ?: error(NoteDuplicate.LOCKED)
            session.notebookKey(notebookId) ?: error(NoteDuplicate.LOCKED)
        } else {
            null
        }
        val prepared = NoteDuplicate.withFreshIds(document).let { fresh ->
            if (markCopyTitle) NoteDuplicate.withCopyTitle(fresh) else fresh
        }
        val destNotebook = if (keepSourceNotebook) source.notebookUuid else targetNotebookUuid
        var created: NoteEntity? = null
        try {
            val copy = createNote(
                notebookUuid = destNotebook,
                document = NoteDocument(prepared.blocks.filterNot { it is NoteBlock.Attachment }.ifEmpty { listOf(NoteBlock.Paragraph()) }),
                paperId = source.paperId,
            )
            created = copy
            val remapped = mutableMapOf<String, String>()
            val attachmentOrder = (prepared.attachmentIds() + sourceAttachments.keys).distinct()
            attachmentOrder.forEach { oldId ->
                val attachment = sourceAttachments[oldId] ?: error("附件缺失，无法复制笔记")
                val bytes = files.readBytes(attachment.relativePath, decryptKey)
                val ext = attachment.relativePath.removeSuffix(".sbx").substringAfterLast('.', "bin")
                val kind = runCatching { AttachmentKind.valueOf(attachment.kind) }.getOrDefault(AttachmentKind.IMAGE)
                val stored = addAttachment(copy.uuid, kind, ext, attachment.mimeType, bytes)
                remapped[oldId] = stored.uuid
            }
            val copiedBlocks = prepared.blocks.map { block ->
                if (block is NoteBlock.Attachment) {
                    block.copy(attachmentId = remapped[block.attachmentId] ?: error("附件缺失，无法复制笔记"))
                } else {
                    block
                }
            }.toMutableList()
            sourceAttachments.keys.filter { it !in prepared.attachmentIds() }.forEach { oldId ->
                val attachment = sourceAttachments.getValue(oldId)
                val kind = runCatching { AttachmentKind.valueOf(attachment.kind) }.getOrDefault(AttachmentKind.IMAGE)
                copiedBlocks += NoteBlock.Attachment(
                    attachmentId = remapped.getValue(oldId),
                    kind = kind,
                )
            }
            val copiedDocument = NoteDocument(copiedBlocks)
            saveNote(copy.uuid, copiedDocument, destNotebook, source.paperId)
            if (!source.backgroundPath.isNullOrBlank()) {
                val background = files.readNoteBackground(source.backgroundPath, decryptKey)
                setNoteBackground(copy.uuid, background)
            }
            val tagIds = db.noteTags().tagIdsForNote(uuid)
            if (tagIds.isNotEmpty()) setNoteTags(copy.uuid, tagIds)
            getNote(copy.uuid) ?: copy
        } catch (t: Throwable) {
            created?.uuid?.let { id -> runCatching { permanentlyDelete(id) } }
            throw t
        }
    }

    suspend fun mergeNotes(orderedIds: List<String>): NoteEntity = withContext(Dispatchers.IO) {
        val ids = orderedIds.distinct()
        if (ids.size < 2) error(NoteMerge.NEED_TWO)
        val notes = ids.map { uuid ->
            val note = db.notes().get(uuid) ?: error("笔记不存在")
            require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再操作" }
            require(note.archivedAt == null) { "归档的笔记不能合并，请先取消归档" }
            if (isNoteLocked(note)) error(NoteMerge.LOCKED)
            note
        }
        val sources = notes.map { note ->
            NoteMergeSource(title = displayTitle(note), document = decodeDocument(note))
        }
        val combined = NoteMerge.combine(sources)
        if (combined.charCount() > Limits.MAX_NOTE_CHARS) error(NoteMerge.TOO_LONG)
        val totalAttachments = notes.sumOf { db.attachments().forNote(it.uuid).size }
        if (totalAttachments > Limits.MAX_ATTACHMENTS || combined.attachmentCount() > Limits.MAX_ATTACHMENTS) {
            error(NoteMerge.TOO_MANY_ATTACHMENTS)
        }
        val notebookUuid = NoteMerge.sharedNotebook(notes.map { it.notebookUuid })
        val paperId = notes.first().paperId
        var created: NoteEntity? = null
        try {
            val copy = createNote(
                notebookUuid = notebookUuid,
                document = NoteDocument(combined.blocks.filterNot { it is NoteBlock.Attachment }.ifEmpty { listOf(NoteBlock.Paragraph()) }),
                paperId = paperId,
            )
            created = copy
            val remapped = mutableMapOf<String, String>()
            notes.forEach { source ->
                val decryptKey = if (source.encrypted) {
                    val notebookId = source.notebookUuid ?: error(NoteMerge.LOCKED)
                    session.notebookKey(notebookId) ?: error(NoteMerge.LOCKED)
                } else {
                    null
                }
                db.attachments().forNote(source.uuid).forEach { attachment ->
                    val bytes = files.readBytes(attachment.relativePath, decryptKey)
                    val ext = attachment.relativePath.removeSuffix(".sbx").substringAfterLast('.', "bin")
                    val kind = runCatching { AttachmentKind.valueOf(attachment.kind) }.getOrDefault(AttachmentKind.IMAGE)
                    val stored = addAttachment(copy.uuid, kind, ext, attachment.mimeType, bytes)
                    remapped[attachment.uuid] = stored.uuid
                }
            }
            val mergedBlocks = combined.blocks.map { block ->
                if (block is NoteBlock.Attachment) {
                    block.copy(attachmentId = remapped[block.attachmentId] ?: error("附件缺失，无法合并笔记"))
                } else {
                    block
                }
            }.toMutableList()
            notes.forEach { source ->
                val documentIds = decodeDocument(source).attachmentIds().toSet()
                db.attachments().forNote(source.uuid).filter { it.uuid !in documentIds }.forEach { attachment ->
                    val kind = runCatching { AttachmentKind.valueOf(attachment.kind) }.getOrDefault(AttachmentKind.IMAGE)
                    mergedBlocks += NoteBlock.Attachment(
                        attachmentId = remapped[attachment.uuid] ?: error("附件缺失，无法合并笔记"),
                        kind = kind,
                    )
                }
            }
            saveNote(copy.uuid, NoteDocument(mergedBlocks), notebookUuid, paperId)
            getNote(copy.uuid) ?: copy
        } catch (t: Throwable) {
            created?.uuid?.let { id -> runCatching { permanentlyDelete(id) } }
            throw t
        }
    }

    suspend fun unfinishedTodos(): List<UnfinishedTodoItem> = withContext(Dispatchers.IO) {
        val notebooks = db.notebooks().all().associateBy { it.uuid }
        db.notes().all()
            .filter { UnfinishedTodos.isLive(it.deletedAt, it.archivedAt) }
            .sortedByDescending { it.updatedAt }
            .mapNotNull { note ->
                val locked = isNoteLocked(note)
                if (locked) return@mapNotNull null
                val document = decodeDocument(note)
                val unchecked = UnfinishedTodos.uncheckedCount(document)
                if (!UnfinishedTodos.shouldList(note.deletedAt, note.archivedAt, locked = false, unchecked = unchecked)) {
                    return@mapNotNull null
                }
                UnfinishedTodoItem(
                    uuid = note.uuid,
                    title = displayTitle(note),
                    notebookName = note.notebookUuid?.let { notebooks[it]?.name } ?: "未分类",
                    unchecked = unchecked,
                    locked = false,
                    todoText = app.superbook.notes.domain.UnfinishedTodoSearch.unfinishedText(document),
                    updatedAt = note.updatedAt,
                )
            }
    }

    suspend fun lockedLiveNoteCount(): Int = withContext(Dispatchers.IO) {
        db.notes().all().count { UnfinishedTodos.isLive(it.deletedAt, it.archivedAt) && isNoteLocked(it) }
    }

    suspend fun unfinishedTodoExportPlan(): UnfinishedTodoExportPlan = withContext(Dispatchers.IO) {
        val notebooks = db.notebooks().all().associateBy { it.uuid }
        val items = mutableListOf<UnfinishedTodoExportItem>()
        db.notes().all()
            .filter { UnfinishedTodos.isLive(it.deletedAt, it.archivedAt) }
            .sortedByDescending { it.updatedAt }
            .forEach { note ->
                if (isNoteLocked(note)) return@forEach
                val document = decodeDocument(note)
                val unchecked = UnfinishedTodos.uncheckedCount(document)
                if (!UnfinishedTodos.shouldList(note.deletedAt, note.archivedAt, locked = false, unchecked = unchecked)) {
                    return@forEach
                }
                items += UnfinishedTodoExportItem(
                    title = displayTitle(note),
                    notebookName = note.notebookUuid?.let { notebooks[it]?.name } ?: "未分类",
                    todoText = app.superbook.notes.domain.UnfinishedTodoSearch.unfinishedText(document),
                    unchecked = unchecked,
                )
            }
        UnfinishedTodoExportPlan(items = items, skippedLocked = 0)
    }

    suspend fun saveNote(
        uuid: String,
        document: NoteDocument,
        notebookUuid: String?,
        paperId: String,
    ): NoteEntity = withContext(Dispatchers.IO) {
        require(document.charCount() <= Limits.MAX_NOTE_CHARS) { "正文超过 ${Limits.MAX_NOTE_CHARS} 字" }
        require(document.attachmentCount() <= Limits.MAX_ATTACHMENTS) { "附件不能超过 ${Limits.MAX_ATTACHMENTS} 个" }
        val existing = db.notes().get(uuid) ?: error("笔记不存在")
        require(existing.deletedAt == null) { "这条笔记在回收站里，请先恢复再编辑" }
        val stored = protectForStorage(document, notebookUuid)
        var backgroundPath = existing.backgroundPath
        if (existing.bodyJson != stored.bodyJson || existing.title != stored.title) {
            recordHistorySnapshot(existing)
        }
        if (existing.notebookUuid != notebookUuid || existing.encrypted != stored.encrypted) {
            reprotectHistory(uuid, existing.notebookUuid, existing.encrypted, notebookUuid, stored.encrypted)
            reprotectAttachments(
                noteUuid = uuid,
                oldNotebook = existing.notebookUuid,
                wasEncrypted = existing.encrypted,
                newNotebook = notebookUuid,
                nowEncrypted = stored.encrypted,
            )
            backgroundPath = reprotectBackground(
                noteUuid = uuid,
                path = existing.backgroundPath,
                oldNotebook = existing.notebookUuid,
                wasEncrypted = existing.encrypted,
                newNotebook = notebookUuid,
                nowEncrypted = stored.encrypted,
            )
        }
        val updated = existing.copy(
            title = stored.title,
            bodyJson = stored.bodyJson,
            notebookUuid = notebookUuid,
            paperId = paperId,
            charCount = document.charCount(),
            attachmentCount = document.attachmentCount(),
            encrypted = stored.encrypted,
            updatedAt = System.currentTimeMillis(),
            revision = existing.revision + 1,
            dirty = true,
            backgroundPath = backgroundPath,
        )
        db.notes().upsert(updated)
        changed()
        updated
    }

    private suspend fun requireHistoryNote(noteUuid: String): NoteEntity {
        val note = db.notes().get(noteUuid) ?: error("笔记不存在")
        require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再操作" }
        if (isNoteLocked(note)) error(NoteHistory.LOCKED)
        return note
    }

    suspend fun listHistory(noteUuid: String): List<NoteHistoryEntity> = withContext(Dispatchers.IO) {
        val note = requireHistoryNote(noteUuid)
        db.noteHistory().forNote(noteUuid).filter { canDecodeHistory(it, note) }
    }

    suspend fun previewHistory(noteUuid: String, historyUuid: String): NoteDocument = withContext(Dispatchers.IO) {
        val note = requireHistoryNote(noteUuid)
        val item = db.noteHistory().get(historyUuid) ?: error("找不到这个历史版本")
        require(item.noteUuid == noteUuid) { "找不到这个历史版本" }
        decodeHistory(item, note) ?: error(NoteHistory.LOCKED)
    }

    suspend fun restoreHistory(noteUuid: String, historyUuid: String): NoteEntity = withContext(Dispatchers.IO) {
        val note = requireHistoryNote(noteUuid)
        val item = db.noteHistory().get(historyUuid) ?: error("找不到这个历史版本")
        require(item.noteUuid == noteUuid) { "找不到这个历史版本" }
        val document = decodeHistory(item, note) ?: error(NoteHistory.LOCKED)
        saveNote(noteUuid, document, note.notebookUuid, note.paperId)
    }

    suspend fun clearHistory(noteUuid: String): Int = withContext(Dispatchers.IO) {
        val note = requireHistoryNote(noteUuid)
        val items = db.noteHistory().forNote(noteUuid)
        if (items.isEmpty()) return@withContext 0
        val titleBefore = note.title
        val bodyBefore = note.bodyJson
        db.noteHistory().deleteForNote(noteUuid)
        val after = db.notes().get(noteUuid) ?: error("笔记不存在")
        require(after.title == titleBefore && after.bodyJson == bodyBefore) { "清除历史版本时笔记内容被改动" }
        changed()
        items.size
    }

    suspend fun allHistory(): List<NoteHistoryEntity> = db.noteHistory().all()

    suspend fun upsertHistoryEntity(item: NoteHistoryEntity) = db.noteHistory().upsert(item)

    suspend fun replaceHistoryForNote(noteUuid: String, items: List<NoteHistoryEntity>) {
        db.noteHistory().deleteForNote(noteUuid)
        items.forEach { db.noteHistory().upsert(it.copy(noteUuid = noteUuid)) }
        trimHistory(noteUuid)
    }

    suspend fun decodeDocument(note: NoteEntity): NoteDocument {
        if (!note.encrypted) return NoteDocument.parse(note.bodyJson)
        val notebookId = note.notebookUuid ?: return NoteDocument.empty()
        val key = session.notebookKey(notebookId) ?: return NoteDocument.empty()
        val plain = CryptoEngine.decrypt(android.util.Base64.decode(note.bodyJson, android.util.Base64.NO_WRAP), key)
        return NoteDocument.parse(plain.decodeToString())
    }

    fun displayTitle(note: NoteEntity): String {
        if (!note.encrypted) return note.title
        val notebookId = note.notebookUuid ?: return "加密笔记"
        val key = session.notebookKey(notebookId) ?: return "加密笔记"
        return runCatching {
            CryptoEngine.decrypt(android.util.Base64.decode(note.title, android.util.Base64.NO_WRAP), key).decodeToString()
        }.getOrDefault("加密笔记")
    }

    suspend fun pin(uuid: String, pinned: Boolean) {
        val note = requireOpenNote(uuid)
        db.notes().upsert(note.copy(pinnedAt = if (pinned) System.currentTimeMillis() else null, updatedAt = System.currentTimeMillis(), dirty = true))
        changed()
    }

    suspend fun moveToNotebook(uuid: String, notebookUuid: String?) {
        val note = requireOpenNote(uuid)
        if (notebookUuid != null) {
            val notebook = db.notebooks().get(notebookUuid) ?: error("目标笔记本不存在")
            require(notebook.deletedAt == null) { "目标笔记本还在回收站里" }
            if (notebook.encrypted && !session.isNotebookUnlocked(notebook.uuid)) error("请先解锁笔记本")
        }
        val document = decodeDocument(note)
        saveNote(uuid, document, notebookUuid, note.paperId)
    }

    suspend fun favorite(uuid: String, favorited: Boolean) {
        val note = requireOpenNote(uuid)
        db.notes().upsert(
            note.copy(
                favoritedAt = if (favorited) System.currentTimeMillis() else null,
                dirty = true,
            ),
        )
        changed()
    }

    suspend fun archive(uuid: String) {
        val note = requireOpenNote(uuid)
        require(note.archivedAt == null) { "这条笔记已经归档" }
        db.notes().upsert(
            note.copy(
                archivedAt = System.currentTimeMillis(),
                dirty = true,
            ),
        )
        changed()
    }

    suspend fun archiveMany(ids: List<String>): BatchArchiveResult {
        val archived = mutableListOf<String>()
        var skippedLocked = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt != null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            archive(id)
            archived += id
        }
        return BatchArchiveResult(archivedIds = archived, skippedLocked = skippedLocked)
    }

    suspend fun favoriteMany(ids: List<String>): BatchFavoriteResult {
        val unlocked = mutableListOf<NoteEntity>()
        var skippedLocked = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt != null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            unlocked += note
        }
        val favorited = BatchFavorite.shouldFavorite(unlocked.map { it.favoritedAt != null })
        val changed = mutableListOf<String>()
        unlocked.forEach { note ->
            favorite(note.uuid, favorited)
            changed += note.uuid
        }
        return BatchFavoriteResult(changedIds = changed, skippedLocked = skippedLocked, favorited = favorited)
    }

    suspend fun unfavoriteSelected(ids: List<String>): BatchUnfavoriteResult {
        val unfavorited = mutableListOf<String>()
        var skippedLocked = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt != null || note.favoritedAt == null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            favorite(id, false)
            unfavorited += id
        }
        return BatchUnfavoriteResult(unfavoritedIds = unfavorited, skippedLocked = skippedLocked)
    }

    suspend fun visibleFavoriteNotes(): List<NoteEntity> = withContext(Dispatchers.IO) {
        db.notes().all()
            .filter {
                FavoriteSearch.isLiveFavorite(
                    favoritedAt = it.favoritedAt,
                    deletedAt = it.deletedAt,
                    archivedAt = it.archivedAt,
                )
            }
            .filterVisible()
            .sortedByDescending { it.favoritedAt ?: 0L }
    }

    suspend fun favoriteExportPlan(): FavoriteExportPlan = withContext(Dispatchers.IO) {
        val liveFavorites = db.notes().all().filter {
            FavoriteSearch.isLiveFavorite(
                favoritedAt = it.favoritedAt,
                deletedAt = it.deletedAt,
                archivedAt = it.archivedAt,
            )
        }
        var skippedLocked = 0
        val items = mutableListOf<FavoriteExportItem>()
        liveFavorites.sortedByDescending { it.favoritedAt ?: 0L }.forEach { note ->
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            val title = displayTitle(note)
            val body = MarkdownCodec.exportDocument(decodeDocument(note))
            items += FavoriteExportItem(title = title, body = body)
        }
        FavoriteExportPlan(items = items, skippedLocked = skippedLocked)
    }

    suspend fun archiveExportPlan(): ArchiveExportPlan = withContext(Dispatchers.IO) {
        val archived = db.notes().all().filter {
            ArchiveSearch.isArchivedCandidate(it.deletedAt, it.archivedAt)
        }
        var skippedLocked = 0
        val items = mutableListOf<ArchiveExportItem>()
        archived.sortedByDescending { it.archivedAt ?: 0L }.forEach { note ->
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            val title = displayTitle(note)
            val body = MarkdownCodec.exportDocument(decodeDocument(note))
            items += ArchiveExportItem(title = title, body = body)
        }
        ArchiveExportPlan(items = items, skippedLocked = skippedLocked)
    }

    suspend fun tagNotesExportPlan(tagUuid: String): TagNotesExportPlan = withContext(Dispatchers.IO) {
        val tag = db.tags().get(tagUuid) ?: error("标签不存在")
        val ids = db.noteTags().noteIdsForTag(tagUuid).toSet()
        val live = db.notes().all().filter {
            it.uuid in ids && app.superbook.notes.domain.TagNotes.isLive(it.deletedAt, it.archivedAt)
        }
        var skippedLocked = 0
        val items = mutableListOf<TagNotesExportItem>()
        live.sortedByDescending { it.updatedAt }.forEach { note ->
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            val title = displayTitle(note)
            val body = MarkdownCodec.exportDocument(decodeDocument(note))
            items += TagNotesExportItem(title = title, body = body)
        }
        TagNotesExportPlan(items = items, skippedLocked = skippedLocked, tagName = tag.name)
    }

    suspend fun removeSelectedRecentOpens(ids: List<String>): BatchRemoveRecentResult {
        val removed = mutableListOf<String>()
        var skippedLocked = 0
        val recentIds = settings.current().recentOpens.map { it.uuid }.toSet()
        ids.distinct().forEach { id ->
            if (id !in recentIds) return@forEach
            val note = db.notes().get(id)
            if (note != null && isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            removed += id
        }
        if (removed.isNotEmpty()) {
            settings.removeRecentOpens(removed)
        }
        return BatchRemoveRecentResult(removedIds = removed, skippedLocked = skippedLocked)
    }

    suspend fun removeTagFromNote(noteUuid: String, tagUuid: String) {
        requireOpenNote(noteUuid)
        db.noteTags().delete(noteUuid, tagUuid)
        changed()
    }

    suspend fun removeTagFromSelected(tagUuid: String, ids: List<String>): BatchRemoveTagResult {
        val tag = db.tags().get(tagUuid) ?: error("标签不存在")
        val changedIds = mutableListOf<String>()
        var skippedLocked = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt != null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            val current = db.noteTags().tagIdsForNote(id)
            if (tagUuid !in current) return@forEach
            removeTagFromNote(id, tagUuid)
            changedIds += id
        }
        return BatchRemoveTagResult(changedIds = changedIds, skippedLocked = skippedLocked, tagName = tag.name)
    }

    suspend fun tagMany(ids: List<String>, raw: String): BatchTagResult {
        val tag = createTag(raw)
        val tagged = mutableListOf<String>()
        var skippedLocked = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt != null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            addTagToNote(id, tag.name)
            tagged += id
        }
        return BatchTagResult(taggedIds = tagged, skippedLocked = skippedLocked, tagName = tag.name)
    }

    suspend fun unarchiveMany(ids: List<String>) {
        ids.distinct().forEach { id ->
            runCatching { unarchive(id) }
        }
    }

    suspend fun unarchiveSelected(ids: List<String>): BatchUnarchiveResult {
        val unarchived = mutableListOf<String>()
        var skippedLocked = 0
        var missingNotebook = 0
        ids.distinct().forEach { id ->
            val note = db.notes().get(id) ?: return@forEach
            if (note.deletedAt != null || note.archivedAt == null) return@forEach
            if (isNoteLocked(note)) {
                skippedLocked++
                return@forEach
            }
            val notebookMissing = note.notebookUuid != null && db.notebooks().get(note.notebookUuid) == null
            unarchive(id)
            unarchived += id
            if (notebookMissing) missingNotebook++
        }
        return BatchUnarchiveResult(
            unarchivedIds = unarchived,
            skippedLocked = skippedLocked,
            missingNotebook = missingNotebook,
        )
    }

    suspend fun unarchive(uuid: String) {
        val note = db.notes().get(uuid) ?: error("笔记不存在")
        require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再操作" }
        require(note.archivedAt != null) { "这条笔记没有归档" }
        val notebook = note.notebookUuid?.let { db.notebooks().get(it) }
        if (notebook?.encrypted == true && !session.isNotebookUnlocked(notebook.uuid)) {
            error("请先解锁笔记本")
        }
        db.notes().upsert(
            note.copy(
                archivedAt = null,
                dirty = true,
            ),
        )
        changed()
    }

    suspend fun isNoteLocked(note: NoteEntity): Boolean {
        val notebookId = note.notebookUuid ?: return note.encrypted
        val notebook = db.notebooks().get(notebookId) ?: return note.encrypted
        if (!notebook.encrypted && !note.encrypted) return false
        return !session.isNotebookUnlocked(notebookId)
    }

    fun observeFavorites(): Flow<List<NoteEntity>> =
        combine(db.notes().observeFavorites(), db.notebooks().observeAll(), session.revision) { notes, notebooks, _ ->
            val encryptedIds = notebooks.filter { it.encrypted }.map { it.uuid }.toSet()
            val unlocked = session.unlockedNotebookIds()
            notes.filter { note ->
                val nb = note.notebookUuid
                nb == null || nb !in encryptedIds || nb in unlocked
            }
        }

    fun tags(): Flow<List<TagEntity>> = db.tags().observeAll()
    fun templates(): Flow<List<TemplateEntity>> = db.templates().observeAll()
    suspend fun allTags(): List<TagEntity> = db.tags().all()
    suspend fun allNoteTags(): List<NoteTagEntity> = db.noteTags().all()
    suspend fun allTemplates(): List<TemplateEntity> = db.templates().all()
    suspend fun tagsForNote(noteUuid: String): List<TagEntity> {
        val ids = db.noteTags().tagIdsForNote(noteUuid).toSet()
        return db.tags().all().filter { it.uuid in ids }
    }

    suspend fun visibleTags(): List<TagEntity> {
        val visibleNoteIds = visibleActiveNotes().map { it.uuid }.toSet()
        val usedByVisible = db.noteTags().all().filter { it.noteUuid in visibleNoteIds }.map { it.tagUuid }.toSet()
        val usedAnywhere = db.noteTags().all().map { it.tagUuid }.toSet()
        return db.tags().all().filter { tag ->
            tag.uuid in usedByVisible || tag.uuid !in usedAnywhere
        }
    }

    suspend fun visibleTagNoteCounts(): Map<String, Int> {
        val visibleNoteIds = visibleActiveNotes().map { it.uuid }.toSet()
        return db.noteTags().all()
            .filter { it.noteUuid in visibleNoteIds }
            .groupingBy { it.tagUuid }
            .eachCount()
    }

    suspend fun createTag(raw: String): TagEntity {
        require(TagNames.isValid(raw)) { "标签名称不能为空，且不超过 24 个字" }
        val name = TagNames.normalize(raw)
        val key = TagNames.key(raw)
        db.tags().byKey(key)?.let { return it }
        val now = System.currentTimeMillis()
        val tag = TagEntity(UUID.randomUUID().toString(), name, key, now, now)
        db.tags().upsert(tag)
        changed()
        return tag
    }

    suspend fun renameTag(uuid: String, raw: String) {
        require(TagNames.isValid(raw)) { "标签名称不能为空，且不超过 24 个字" }
        val tag = db.tags().get(uuid) ?: return
        val key = TagNames.key(raw)
        val clash = db.tags().byKey(key)
        if (clash != null && clash.uuid != uuid) error("已有同名标签")
        db.tags().upsert(tag.copy(name = TagNames.normalize(raw), nameKey = key, updatedAt = System.currentTimeMillis()))
        changed()
    }

    suspend fun setTagColor(uuid: String, color: String?) {
        val tag = db.tags().get(uuid) ?: return
        val normalized = app.superbook.notes.domain.TagColors.normalize(color)
        db.tags().upsert(tag.copy(color = normalized, updatedAt = System.currentTimeMillis()))
        changed()
    }

    suspend fun upcomingReminders(now: Long = System.currentTimeMillis()): List<app.superbook.notes.domain.UpcomingReminderItem> {
        val notes = db.notes().all().associateBy { it.uuid }
        val locked = notes.mapValues { isNoteLocked(it.value) }
        val countdowns = db.countdowns().all().associateBy { it.uuid }
        val appLockOn = settings.lockEnabled()
        return app.superbook.notes.domain.UpcomingReminders.collect(
            reminders = db.reminders().all(),
            notes = notes,
            countdowns = countdowns,
            noteTitle = { displayTitle(it) },
            notebookLocked = { note -> locked[note.uuid] == true },
            appLockOn = appLockOn,
            now = now,
        )
    }

    suspend fun upcomingReminderExportPlan(
        now: Long = System.currentTimeMillis(),
        zone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): UpcomingReminderExportPlan {
        val listed = upcomingReminders(now)
        return UpcomingReminderExportPlan(items = UpcomingReminderExport.itemsFrom(listed, zone))
    }

    suspend fun deleteTag(uuid: String) {
        db.noteTags().deleteForTag(uuid)
        db.tags().delete(uuid)
        changed()
    }

    suspend fun unusedTagIds(): List<String> {
        val used = db.noteTags().all().map { it.tagUuid }.toSet()
        return UnusedTags.unusedIds(db.tags().all().map { it.uuid }, used)
    }

    suspend fun unusedTagCount(): Int = unusedTagIds().size

    suspend fun deleteUnusedTags(): Int {
        val unused = unusedTagIds()
        unused.forEach { uuid ->
            db.noteTags().deleteForTag(uuid)
            db.tags().delete(uuid)
        }
        if (unused.isNotEmpty()) changed()
        return unused.size
    }

    suspend fun visibleTagExportItems(): List<app.superbook.notes.domain.TagExportItem> {
        val counts = visibleTagNoteCounts()
        return visibleTags().map { tag ->
            app.superbook.notes.domain.TagExportItem(
                name = tag.name,
                color = tag.color,
                visibleCount = counts[tag.uuid] ?: 0,
            )
        }
    }

    suspend fun importTags(items: List<app.superbook.notes.domain.TagImportItem>): app.superbook.notes.domain.TagImportResult {
        var imported = 0
        var skippedExisting = 0
        items.forEach { item ->
            if (!TagNames.isValid(item.name)) return@forEach
            val key = TagNames.key(item.name)
            if (db.tags().byKey(key) != null) {
                skippedExisting += 1
                return@forEach
            }
            val now = System.currentTimeMillis()
            val tag = TagEntity(
                uuid = UUID.randomUUID().toString(),
                name = TagNames.normalize(item.name),
                nameKey = key,
                createdAt = now,
                updatedAt = now,
                color = app.superbook.notes.domain.TagColors.normalize(item.color)
                    ?: app.superbook.notes.domain.TagImport.restoreColor(item.color),
            )
            db.tags().upsert(tag)
            imported += 1
        }
        if (imported > 0) changed()
        return app.superbook.notes.domain.TagImportResult(
            imported = imported,
            skippedUnreadable = 0,
            skippedExisting = skippedExisting,
        )
    }

    suspend fun duplicateTag(uuid: String): TagEntity {
        val source = db.tags().get(uuid) ?: error(app.superbook.notes.domain.TagDuplicate.MISSING)
        if (visibleTags().none { it.uuid == uuid }) {
            error(app.superbook.notes.domain.TagDuplicate.HIDDEN)
        }
        val existingKeys = db.tags().all().map { it.nameKey }.toSet()
        val name = app.superbook.notes.domain.TagDuplicate.uniqueCopyName(source.name, existingKeys)
        val now = System.currentTimeMillis()
        val copy = TagEntity(
            uuid = UUID.randomUUID().toString(),
            name = name,
            nameKey = TagNames.key(name),
            createdAt = now,
            updatedAt = now,
            color = app.superbook.notes.domain.TagColors.normalize(source.color),
        )
        db.tags().upsert(copy)
        db.noteTags().noteIdsForTag(source.uuid).forEach { noteId ->
            db.noteTags().upsert(NoteTagEntity(noteId, copy.uuid))
        }
        changed()
        return copy
    }

    suspend fun setNoteTags(noteUuid: String, tagUuids: Collection<String>) {
        requireOpenNote(noteUuid)
        db.noteTags().deleteForNote(noteUuid)
        tagUuids.distinct().forEach { tagId ->
            if (db.tags().get(tagId) != null) db.noteTags().upsert(NoteTagEntity(noteUuid, tagId))
        }
        changed()
    }

    suspend fun addTagToNote(noteUuid: String, raw: String): TagEntity {
        val tag = createTag(raw)
        requireOpenNote(noteUuid)
        db.noteTags().upsert(NoteTagEntity(noteUuid, tag.uuid))
        changed()
        return tag
    }

    suspend fun createTemplate(name: String, document: NoteDocument): TemplateEntity {
        val now = System.currentTimeMillis()
        val item = TemplateEntity(
            uuid = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "未命名模板" },
            bodyJson = NoteDocument.stringify(document),
            builtIn = false,
            sortOrder = db.templates().all().size,
            createdAt = now,
            updatedAt = now,
        )
        db.templates().upsert(item)
        changed()
        return item
    }

    suspend fun duplicateTemplate(uuid: String): TemplateEntity {
        val source = db.templates().get(uuid) ?: error("模板不存在")
        val now = System.currentTimeMillis()
        val item = TemplateEntity(
            uuid = UUID.randomUUID().toString(),
            name = TemplateDuplicate.copyName(source.name),
            bodyJson = source.bodyJson,
            builtIn = false,
            sortOrder = db.templates().all().size,
            createdAt = now,
            updatedAt = now,
        )
        db.templates().upsert(item)
        changed()
        return item
    }

    suspend fun renameTemplate(uuid: String, name: String) {
        val item = db.templates().get(uuid) ?: return
        db.templates().upsert(item.copy(name = name.trim().ifBlank { item.name }, updatedAt = System.currentTimeMillis()))
        changed()
    }

    suspend fun updateTemplate(uuid: String, name: String, document: NoteDocument) {
        val item = db.templates().get(uuid) ?: return
        db.templates().upsert(
            item.copy(
                name = name.trim().ifBlank { item.name },
                bodyJson = NoteDocument.stringify(document),
                updatedAt = System.currentTimeMillis(),
            ),
        )
        changed()
    }

    suspend fun deleteTemplate(uuid: String) {
        db.templates().delete(uuid)
        changed()
    }

    suspend fun pinTemplate(uuid: String, pinned: Boolean) {
        val item = db.templates().get(uuid) ?: return
        db.templates().upsert(
            item.copy(pinnedAt = if (pinned) System.currentTimeMillis() else null),
        )
        changed()
    }

    suspend fun searchExportPlan(
        query: String,
        filters: SearchFilters = SearchFilters(),
    ): SearchResultsExportPlan = withContext(Dispatchers.IO) {
        val filteredOnly = query.isBlank() && filters.isActive()
        val results = search(query, filters)
        val items = results.map { note ->
            SearchResultsExportItem(
                title = displayTitle(note),
                body = MarkdownCodec.exportDocument(decodeDocument(note)),
            )
        }
        SearchResultsExportPlan(
            items = items,
            skippedLocked = 0,
            query = query,
            filteredOnly = filteredOnly,
        )
    }

    suspend fun calendarNotes(mode: CalendarTimeMode): List<Pair<NoteEntity, Boolean>> {
        val notes = db.notes().all().filter { it.deletedAt == null && it.archivedAt == null }
        return notes.map { it to isNoteVisible(it) }
    }

    suspend fun notesOnCalendarDay(year: Int, month: Int, day: Int, mode: CalendarTimeMode): List<NoteEntity> {
        val stamps = db.notes().all().filter { it.deletedAt == null && it.archivedAt == null }.map { note ->
            CalendarNoteStamp(note.uuid, note.createdAt, note.updatedAt, isNoteVisible(note))
        }
        val ids = CalendarNotes.notesOnDay(stamps, year, month, day, mode).map { it.uuid }.toSet()
        return db.notes().all().filter { it.uuid in ids }.sortedByDescending {
            if (mode == CalendarTimeMode.CREATED) it.createdAt else it.updatedAt
        }
    }

    suspend fun calendarDayExportPlan(
        year: Int,
        month: Int,
        day: Int,
        mode: CalendarTimeMode,
        zone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): CalendarDayExportPlan = withContext(Dispatchers.IO) {
        val live = db.notes().all().filter { it.deletedAt == null && it.archivedAt == null }
        var skippedLocked = 0
        val items = mutableListOf<CalendarDayExportItem>()
        live.sortedByDescending { if (mode == CalendarTimeMode.CREATED) it.createdAt else it.updatedAt }.forEach { note ->
            val stamp = if (mode == CalendarTimeMode.CREATED) note.createdAt else note.updatedAt
            val key = CalendarNotes.localDayKey(stamp, zone)
            if (key.first != year || key.second != month || key.third != day) return@forEach
            if (!isNoteVisible(note)) {
                skippedLocked++
                return@forEach
            }
            items += CalendarDayExportItem(
                title = displayTitle(note),
                body = MarkdownCodec.exportDocument(decodeDocument(note)),
            )
        }
        CalendarDayExportPlan(
            items = items,
            skippedLocked = skippedLocked,
            year = year,
            month = month,
            day = day,
            mode = mode,
        )
    }

    suspend fun calendarMonthExportPlan(
        year: Int,
        month: Int,
        mode: CalendarTimeMode,
        zone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): CalendarMonthExportPlan = withContext(Dispatchers.IO) {
        val live = db.notes().all().filter { it.deletedAt == null && it.archivedAt == null }
        var skippedLocked = 0
        val grouped = linkedMapOf<Int, MutableList<CalendarMonthExportItem>>()
        live.sortedByDescending { if (mode == CalendarTimeMode.CREATED) it.createdAt else it.updatedAt }.forEach { note ->
            val stamp = if (mode == CalendarTimeMode.CREATED) note.createdAt else note.updatedAt
            val key = CalendarNotes.localDayKey(stamp, zone)
            if (key.first != year || key.second != month) return@forEach
            if (!isNoteVisible(note)) {
                skippedLocked++
                return@forEach
            }
            grouped.getOrPut(key.third) { mutableListOf() } += CalendarMonthExportItem(
                day = key.third,
                title = displayTitle(note),
                body = MarkdownCodec.exportDocument(decodeDocument(note)),
            )
        }
        val items = grouped.toSortedMap().values.flatten()
        CalendarMonthExportPlan(
            items = items,
            skippedLocked = skippedLocked,
            year = year,
            month = month,
            mode = mode,
        )
    }

    suspend fun createNoteForDay(year: Int, month: Int, day: Int, notebookUuid: String? = null, templateUuid: String? = null): NoteEntity {
        val noon = CalendarNotes.localNoon(year, month, day)
        return createNote(notebookUuid = notebookUuid, createdAt = noon, templateUuid = templateUuid)
    }

    suspend fun requireOpenNote(uuid: String): NoteEntity {
        val note = db.notes().get(uuid) ?: error("笔记不存在")
        require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再操作" }
        val notebook = note.notebookUuid?.let { db.notebooks().get(it) }
        if (notebook?.encrypted == true && !session.isNotebookUnlocked(notebook.uuid)) {
            error("请先解锁笔记本")
        }
        return note
    }

    suspend fun moveToTrash(uuid: String): Int? {
        val reminder = db.reminders().forNote(uuid)
        val note = db.notes().get(uuid) ?: return null
        val now = System.currentTimeMillis()
        db.notes().upsert(note.copy(deletedAt = now, pinnedAt = null, dirty = true))
        changed()
        return reminder?.takeIf { it.enabled }?.requestCode
    }

    suspend fun restore(uuid: String): ReminderEntity? {
        val note = db.notes().get(uuid) ?: return null
        val now = System.currentTimeMillis()
        val notebookId = note.notebookUuid
        val notebook = notebookId?.let { db.notebooks().get(it) }
        when (
            app.superbook.notes.domain.TrashRestore.noteAction(
                notebookUuid = notebookId,
                notebookExists = notebook != null,
                notebookDeleted = notebook?.deletedAt != null,
            )
        ) {
            app.superbook.notes.domain.TrashRestore.NoteRestoreAction.NOTEBOOK_MISSING ->
                error("原笔记本已不存在，请先恢复笔记本，或把笔记恢复到其他笔记本")
            app.superbook.notes.domain.TrashRestore.NoteRestoreAction.RESTORE_NOTE_AND_NOTEBOOK -> {
                db.notebooks().upsert(notebook!!.copy(deletedAt = null, updatedAt = now, dirty = true))
            }
            app.superbook.notes.domain.TrashRestore.NoteRestoreAction.RESTORE_NOTE -> Unit
        }
        db.notes().upsert(note.copy(deletedAt = null, updatedAt = now, dirty = true))
        changed()
        return db.reminders().forNote(uuid)?.takeIf { it.enabled }
    }

    suspend fun restoreNoteToNotebook(uuid: String, notebookUuid: String?): ReminderEntity? {
        val note = db.notes().get(uuid) ?: return null
        if (notebookUuid != null) {
            val notebook = db.notebooks().get(notebookUuid) ?: error("目标笔记本不存在")
            require(notebook.deletedAt == null) { "目标笔记本还在回收站里" }
            if (notebook.encrypted && !session.isNotebookUnlocked(notebook.uuid)) error("请先解锁笔记本")
        }
        val now = System.currentTimeMillis()
        db.notes().upsert(note.copy(notebookUuid = notebookUuid, deletedAt = null, updatedAt = now, dirty = true))
        changed()
        return db.reminders().forNote(uuid)?.takeIf { it.enabled }
    }

    suspend fun restoreNotebook(uuid: String): List<ReminderEntity> {
        val notebook = db.notebooks().get(uuid) ?: return emptyList()
        if (notebook.encrypted && !session.isNotebookUnlocked(uuid)) {
            error("请先解锁笔记本")
        }
        val now = System.currentTimeMillis()
        db.notebooks().upsert(notebook.copy(deletedAt = null, updatedAt = now, dirty = true))
        val reminders = mutableListOf<ReminderEntity>()
        db.notes().allInNotebook(uuid).filter { it.deletedAt != null }.forEach { note ->
            db.notes().upsert(note.copy(deletedAt = null, updatedAt = now, dirty = true))
            db.reminders().forNote(note.uuid)?.takeIf { it.enabled }?.let { reminders += it }
        }
        changed()
        return reminders
    }

    suspend fun permanentlyDeleteNotebook(uuid: String): List<Int> {
        val notes = db.notes().allInNotebook(uuid)
        val codes = notes.mapNotNull { permanentlyDelete(it.uuid) }
        db.notebooks().hardDelete(uuid)
        changed()
        return codes
    }

    suspend fun permanentlyDelete(uuid: String): Int? {
        val requestCode = db.reminders().forNote(uuid)?.requestCode
        val own = db.attachments().forNote(uuid)
        val others = db.attachments().all().filter { it.noteUuid != uuid }.map { it.relativePath }.toSet()
        own.forEach { att ->
            if (att.relativePath !in others) files.delete(att.relativePath)
        }
        db.attachments().deleteForNote(uuid)
        db.reminders().deleteForNote(uuid)
        db.noteTags().deleteForNote(uuid)
        db.noteHistory().deleteForNote(uuid)
        val prefix = "$uuid/"
        val stillUsed = db.attachments().all().any { it.relativePath.startsWith(prefix) }
        if (!stillUsed) files.deleteNoteDir(uuid)
        db.notes().get(uuid)?.let { files.deleteNoteBackground(uuid, it.backgroundPath) }
        db.notes().hardDelete(uuid)
        changed()
        return requestCode
    }

    suspend fun setNotePaper(uuid: String, paperId: String): NoteEntity {
        val note = requireOpenNote(uuid)
        val updated = note.copy(
            paperId = paperId,
            updatedAt = System.currentTimeMillis(),
            revision = note.revision + 1,
            dirty = true,
        )
        db.notes().upsert(updated)
        changed()
        return updated
    }

    suspend fun setNoteBackground(uuid: String, bytes: ByteArray): NoteEntity = withContext(Dispatchers.IO) {
        if (bytes.size > Limits.MAX_IMAGE_BYTES) error("图片过大，请选择小于 ${Limits.MAX_IMAGE_BYTES / (1024 * 1024)} MB 的图片")
        val note = requireOpenNote(uuid)
        val key = if (note.encrypted) {
            val notebookId = note.notebookUuid ?: error("请先解锁笔记本")
            session.notebookKey(notebookId) ?: error("请先解锁笔记本")
        } else {
            null
        }
        val path = files.writeNoteBackground(uuid, bytes, key)
        val updated = note.copy(
            backgroundPath = path,
            updatedAt = System.currentTimeMillis(),
            revision = note.revision + 1,
            dirty = true,
        )
        db.notes().upsert(updated)
        changed()
        updated
    }

    suspend fun clearNoteBackground(uuid: String): NoteEntity {
        val note = requireOpenNote(uuid)
        files.deleteNoteBackground(uuid, note.backgroundPath)
        val updated = note.copy(
            backgroundPath = null,
            updatedAt = System.currentTimeMillis(),
            revision = note.revision + 1,
            dirty = true,
        )
        db.notes().upsert(updated)
        changed()
        return updated
    }

    suspend fun findAttachment(uuid: String): AttachmentEntity? = db.attachments().get(uuid)

    suspend fun pruneUnusedAttachments(noteUuid: String, keepIds: Set<String>) = withContext(Dispatchers.IO) {
        db.attachments().forNote(noteUuid).forEach { att ->
            if (att.uuid !in keepIds) deleteAttachment(att.uuid)
        }
    }

    suspend fun deleteAttachment(uuid: String) = withContext(Dispatchers.IO) {
        val att = db.attachments().get(uuid) ?: return@withContext
        val shared = db.attachments().all().any { it.uuid != att.uuid && it.relativePath == att.relativePath }
        if (!shared) files.delete(att.relativePath)
        db.attachments().delete(uuid)
    }

    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()) {
        val cutoff = now - Limits.TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
        db.notes().expiredTrash(cutoff).forEach { permanentlyDelete(it.uuid) }
        db.notebooks().all().filter { notebook ->
            val deletedAt = notebook.deletedAt ?: return@filter false
            deletedAt < cutoff && db.notes().allInNotebook(notebook.uuid).none { it.deletedAt != null }
        }.forEach { db.notebooks().hardDelete(it.uuid) }
    }

    suspend fun emptyTrash(): List<Int> {
        val codes = db.notes().all().filter { it.deletedAt != null }.mapNotNull { permanentlyDelete(it.uuid) }
        db.notebooks().all().filter { it.deletedAt != null }.forEach { db.notebooks().hardDelete(it.uuid) }
        changed()
        return codes
    }

    suspend fun expiredTrashRequestCodes(now: Long = System.currentTimeMillis()): List<Int> {
        val cutoff = now - Limits.TRASH_RETENTION_DAYS * 24L * 60L * 60L * 1000L
        return db.notes().expiredTrash(cutoff).mapNotNull { db.reminders().forNote(it.uuid)?.requestCode }
    }

    suspend fun createNotebook(name: String): NotebookEntity {
        val now = System.currentTimeMillis()
        val item = NotebookEntity(
            uuid = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "未命名笔记本" },
            sortOrder = db.notebooks().allActive().size,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            encrypted = false,
            kdfSalt = null,
            wrappedDek = null,
            kdfIterations = CryptoEngine.PBKDF2_ITERATIONS,
            revision = 1,
            dirty = true,
        )
        db.notebooks().upsert(item)
        changed()
        return item
    }

    suspend fun renameNotebook(uuid: String, name: String) {
        val item = db.notebooks().get(uuid) ?: return
        db.notebooks().upsert(item.copy(name = name.trim().ifBlank { item.name }, updatedAt = System.currentTimeMillis(), revision = item.revision + 1, dirty = true))
        changed()
    }

    suspend fun setNotebookColor(uuid: String, color: String?) {
        val item = db.notebooks().get(uuid) ?: return
        if (item.deletedAt != null) return
        db.notebooks().upsert(
            item.copy(
                color = NotebookColors.normalize(color),
                updatedAt = System.currentTimeMillis(),
                revision = item.revision + 1,
                dirty = true,
            ),
        )
        changed()
    }

    suspend fun moveNotebook(uuid: String, delta: Int) {
        val item = db.notebooks().get(uuid) ?: return
        if (item.deletedAt != null) return
        val active = db.notebooks().allActive()
        val pinnedIds = active.filter { it.pinnedAt != null }.map { it.uuid }
        val unpinnedIds = active.filter { it.pinnedAt == null }.map { it.uuid }
        val group = NotebookOrder.groupFor(uuid, pinnedIds, unpinnedIds)
        val movedGroup = NotebookOrder.move(group, uuid, delta)
        if (movedGroup == group) return
        val ordered = if (uuid in pinnedIds) {
            NotebookOrder.groupedIds(movedGroup, unpinnedIds)
        } else {
            NotebookOrder.groupedIds(pinnedIds, movedGroup)
        }
        rewriteNotebookOrder(active, ordered)
    }

    suspend fun pinNotebook(uuid: String, pinned: Boolean) {
        val item = db.notebooks().get(uuid) ?: return
        if (item.deletedAt != null) return
        val now = System.currentTimeMillis()
        db.notebooks().upsert(
            item.copy(
                pinnedAt = if (pinned) now else null,
                updatedAt = now,
                revision = item.revision + 1,
                dirty = true,
            ),
        )
        val active = db.notebooks().allActive()
        val pinnedIds = active.filter { it.pinnedAt != null }.map { it.uuid }
        val unpinnedIds = active.filter { it.pinnedAt == null }.map { it.uuid }
        rewriteNotebookOrder(active, NotebookOrder.groupedIds(pinnedIds, unpinnedIds))
    }

    private suspend fun rewriteNotebookOrder(
        active: List<NotebookEntity>,
        ordered: List<String>,
    ) {
        val byId = active.associateBy { it.uuid }
        val now = System.currentTimeMillis()
        ordered.forEachIndexed { index, id ->
            val notebook = byId[id] ?: return@forEachIndexed
            if (notebook.sortOrder != index) {
                db.notebooks().upsert(
                    notebook.copy(
                        sortOrder = index,
                        updatedAt = now,
                        revision = notebook.revision + 1,
                        dirty = true,
                    ),
                )
            }
        }
        changed()
    }

    suspend fun deleteNotebook(uuid: String): List<Int> {
        val notes = db.notes().all().filter { it.notebookUuid == uuid && it.deletedAt == null }
        val codes = notes.mapNotNull { moveToTrash(it.uuid) }
        val item = db.notebooks().get(uuid) ?: return codes
        db.notebooks().upsert(item.copy(deletedAt = System.currentTimeMillis(), dirty = true))
        session.lockNotebook(uuid)
        changed()
        return codes
    }

    suspend fun encryptNotebook(uuid: String, password: CharArray): String {
        val item = db.notebooks().get(uuid) ?: error("笔记本不存在")
        if (item.encrypted) error("笔记本已经加密")
        val notes = db.notes().all().filter { it.notebookUuid == uuid }
        notes.forEach { note ->
            db.attachments().forNote(note.uuid).forEach { att ->
                if (!files.fileFor(att.relativePath).exists()) error("附件缺失，无法加密：${att.relativePath}")
            }
            note.backgroundPath?.let { path ->
                if (!java.io.File(path).exists()) error("笔记背景缺失，无法加密")
            }
        }
        val decoded = notes.map { note ->
            val doc = if (note.encrypted) {
                val key = note.notebookUuid?.let { session.notebookKey(it) } ?: error("请先解锁笔记本")
                val plain = CryptoEngine.decrypt(android.util.Base64.decode(note.bodyJson, android.util.Base64.NO_WRAP), key)
                NoteDocument.parse(plain.decodeToString())
            } else {
                NoteDocument.parse(note.bodyJson)
            }
            note to doc
        }
        val salt = CryptoEngine.newSalt()
        val kek = CryptoEngine.deriveKey(password, salt)
        val dekRaw = CryptoEngine.newDek()
        val dek = CryptoEngine.aesKey(dekRaw)
        val wrapped = CryptoEngine.wrapKey(dekRaw, kek)
        val recoveryRaw = RecoveryKeys.generateRaw()
        val recoverySalt = CryptoEngine.newSalt()
        val recoveryWrapped = CryptoEngine.wrapKey(dekRaw, RecoveryKeys.derive(recoveryRaw, recoverySalt))
        val recoveryDisplay = RecoveryKeys.format(recoveryRaw)
        recoveryRaw.fill(0)
        decoded.forEach { (note, doc) ->
            val bodyCipher = CryptoEngine.encrypt(NoteDocument.stringify(doc).encodeToByteArray(), dek)
            val titleCipher = CryptoEngine.encrypt(doc.titleFromFirstLine().encodeToByteArray(), dek)
            db.notes().upsert(
                note.copy(
                    title = android.util.Base64.encodeToString(titleCipher, android.util.Base64.NO_WRAP),
                    bodyJson = android.util.Base64.encodeToString(bodyCipher, android.util.Base64.NO_WRAP),
                    encrypted = true,
                    dirty = true,
                )
            )
            encryptAttachments(note.uuid, dek)
            encryptBackground(note.uuid, dek)
            encryptHistory(note.uuid, dek)
        }
        db.notebooks().upsert(
            item.copy(
                encrypted = true,
                kdfSalt = salt,
                wrappedDek = wrapped,
                kdfIterations = CryptoEngine.PBKDF2_ITERATIONS,
                recoverySalt = recoverySalt,
                recoveryWrappedDek = recoveryWrapped,
                recoveryKdfIterations = CryptoEngine.PBKDF2_ITERATIONS,
                updatedAt = System.currentTimeMillis(),
                dirty = true,
            )
        )
        session.unlockNotebook(uuid, dek)
        dekRaw.fill(0)
        return recoveryDisplay
    }

    suspend fun unlockNotebook(uuid: String, password: CharArray): Boolean {
        val item = db.notebooks().get(uuid) ?: return false
        if (!item.encrypted) {
            return true
        }
        val salt = item.kdfSalt ?: return false
        val wrapped = item.wrappedDek ?: return false
        return try {
            val kek = CryptoEngine.deriveKey(password, salt, item.kdfIterations)
            val dek = CryptoEngine.unwrapKey(wrapped, kek)
            session.unlockNotebook(uuid, dek)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun unlockNotebookWithRecovery(uuid: String, recoveryKey: String): Boolean {
        val item = db.notebooks().get(uuid) ?: return false
        if (!item.encrypted) return true
        val salt = item.recoverySalt ?: return false
        val wrapped = item.recoveryWrappedDek ?: return false
        val raw = RecoveryKeys.parse(recoveryKey) ?: return false
        return try {
            val iterations = item.recoveryKdfIterations.takeIf { it > 0 } ?: CryptoEngine.PBKDF2_ITERATIONS
            val kek = RecoveryKeys.derive(raw, salt, iterations)
            val dek = CryptoEngine.unwrapKey(wrapped, kek)
            session.unlockNotebook(uuid, dek)
            true
        } catch (_: Exception) {
            false
        } finally {
            raw.fill(0)
        }
    }

    suspend fun notebookHasRecoveryKey(uuid: String): Boolean {
        val item = db.notebooks().get(uuid) ?: return false
        return item.encrypted && item.recoverySalt != null && item.recoveryWrappedDek != null
    }

    suspend fun generateRecoveryKeyForUnlockedNotebook(uuid: String): String {
        val item = db.notebooks().get(uuid) ?: error("笔记本不存在")
        if (!item.encrypted) error("请先加密笔记本")
        if (item.recoveryWrappedDek != null) error("这个笔记本已经有恢复密钥")
        val dek = session.notebookKey(uuid) ?: error("请先解锁笔记本")
        val dekRaw = dek.encoded
        val recoveryRaw = RecoveryKeys.generateRaw()
        val recoverySalt = CryptoEngine.newSalt()
        val recoveryWrapped = CryptoEngine.wrapKey(dekRaw, RecoveryKeys.derive(recoveryRaw, recoverySalt))
        val display = RecoveryKeys.format(recoveryRaw)
        recoveryRaw.fill(0)
        db.notebooks().upsert(
            item.copy(
                recoverySalt = recoverySalt,
                recoveryWrappedDek = recoveryWrapped,
                recoveryKdfIterations = CryptoEngine.PBKDF2_ITERATIONS,
                updatedAt = System.currentTimeMillis(),
                dirty = true,
            ),
        )
        changed()
        return display
    }

    suspend fun removeNotebookEncryption(uuid: String, password: CharArray): Boolean {
        if (!unlockNotebook(uuid, password)) return false
        val key = session.notebookKey(uuid) ?: return false
        db.notes().all().filter { it.notebookUuid == uuid }.forEach { note ->
            db.attachments().forNote(note.uuid).forEach { att ->
                if (!files.fileFor(att.relativePath).exists()) error("附件缺失，无法解除加密：${att.relativePath}")
            }
            note.backgroundPath?.let { path ->
                if (!java.io.File(path).exists()) error("笔记背景缺失，无法解除加密")
            }
        }
        val decoded = db.notes().all().filter { it.notebookUuid == uuid }.map { note ->
            val doc = if (!note.encrypted) {
                NoteDocument.parse(note.bodyJson)
            } else {
                val plain = CryptoEngine.decrypt(android.util.Base64.decode(note.bodyJson, android.util.Base64.NO_WRAP), key)
                NoteDocument.parse(plain.decodeToString())
            }
            note to doc
        }
        decoded.forEach { (note, doc) ->
            db.notes().upsert(
                note.copy(
                    title = doc.titleFromFirstLine(),
                    bodyJson = NoteDocument.stringify(doc),
                    encrypted = false,
                    dirty = true,
                )
            )
            decryptAttachments(note.uuid, key)
            decryptBackground(note.uuid, key)
            decryptHistory(note.uuid, key)
        }
        val item = db.notebooks().get(uuid) ?: return false
        db.notebooks().upsert(
            item.copy(
                encrypted = false,
                kdfSalt = null,
                wrappedDek = null,
                recoverySalt = null,
                recoveryWrappedDek = null,
                recoveryKdfIterations = 0,
                updatedAt = System.currentTimeMillis(),
                dirty = true,
            ),
        )
        session.lockNotebook(uuid)
        return true
    }

    suspend fun addAttachment(
        noteUuid: String,
        kind: AttachmentKind,
        ext: String,
        mime: String,
        bytes: ByteArray,
    ): AttachmentEntity = withContext(Dispatchers.IO) {
        if (bytes.size > Limits.LARGE_VIDEO_BYTES) error("附件不能超过 ${Limits.LARGE_VIDEO_BYTES / (1024 * 1024)} MB")
        storeAttachment(noteUuid, kind, ext, mime) { id, key ->
            files.importStream(noteUuid, id, ext, bytes.inputStream(), key)
        }
    }

    suspend fun addAttachmentUri(
        noteUuid: String,
        kind: AttachmentKind,
        ext: String,
        mime: String,
        uri: Uri,
    ): AttachmentEntity = withContext(Dispatchers.IO) {
        val length = files.lengthOf(uri)
        if (length > Limits.LARGE_VIDEO_BYTES) error("附件不能超过 ${Limits.LARGE_VIDEO_BYTES / (1024 * 1024)} MB")
        storeAttachment(noteUuid, kind, ext, mime) { id, key ->
            files.importUri(noteUuid, id, ext, uri, key)
        }
    }

    private suspend fun storeAttachment(
        noteUuid: String,
        kind: AttachmentKind,
        ext: String,
        mime: String,
        write: (id: String, key: SecretKey?) -> Pair<String, Long>,
    ): AttachmentEntity {
        val note = db.notes().get(noteUuid) ?: error("笔记不存在")
        require(note.deletedAt == null) { "这条笔记在回收站里，请先恢复再编辑" }
        require(note.attachmentCount < Limits.MAX_ATTACHMENTS) { "附件不能超过 ${Limits.MAX_ATTACHMENTS} 个" }
        val id = UUID.randomUUID().toString()
        val key = note.notebookUuid?.let { session.notebookKey(it) }
        val encrypt = note.encrypted
        if (encrypt) requireNotNull(key) { "请先解锁笔记本" }
        val (path, size) = write(id, if (encrypt) key else null)
        val entity = AttachmentEntity(
            uuid = id,
            noteUuid = noteUuid,
            kind = kind.name,
            relativePath = path,
            mimeType = mime,
            sizeBytes = size,
            createdAt = System.currentTimeMillis(),
            encrypted = encrypt,
        )
        db.attachments().upsert(entity)
        db.notes().upsert(note.copy(attachmentCount = note.attachmentCount + 1, updatedAt = System.currentTimeMillis(), dirty = true))
        changed()
        return entity
    }

    suspend fun upsertReminder(reminder: ReminderEntity) = db.reminders().upsert(reminder)
    suspend fun deleteReminder(uuid: String) = db.reminders().delete(uuid)
    suspend fun importTemplates(items: List<app.superbook.notes.domain.TemplateImportItem>): Int {
        items.forEach { item ->
            val body = item.body.trim()
            val document = if (body.isBlank()) {
                NoteDocument(listOf(app.superbook.notes.domain.model.NoteBlock.Paragraph(text = item.name)))
            } else {
                app.superbook.notes.domain.MarkdownCodec.importAsNewDocument(body)
            }
            createTemplate(item.name, document)
        }
        return items.size
    }

    suspend fun importCountdownDays(items: List<app.superbook.notes.domain.CountdownImportItem>): Int {
        val now = System.currentTimeMillis()
        items.forEachIndexed { index, item ->
            upsertCountdown(
                CountdownEntity(
                    uuid = UUID.randomUUID().toString(),
                    title = item.title.trim().ifBlank { "未命名日子" },
                    eventAt = item.eventAt,
                    countDown = true,
                    repeatYearly = item.repeatYearly,
                    backgroundPath = null,
                    createdAt = now + index,
                    updatedAt = now + index,
                    pinned = item.pinned,
                ),
            )
        }
        return items.size
    }

    suspend fun upsertCountdown(item: CountdownEntity) {
        val previous = db.countdowns().get(item.uuid)?.backgroundPath
        db.countdowns().upsert(item)
        if (!previous.isNullOrBlank() && previous != item.backgroundPath) {
            val file = java.io.File(previous)
            if (file.absolutePath.startsWith(files.countdownBg.absolutePath)) file.delete()
        }
        changed()
    }

    suspend fun setCountdownReminder(item: CountdownEntity, enabled: Boolean): ReminderEntity? {
        val uuid = app.superbook.notes.domain.CountdownReminderMath.reminderUuid(item.uuid)
        if (!enabled) {
            db.reminders().delete(uuid)
            return null
        }
        val now = System.currentTimeMillis()
        val fireAt = app.superbook.notes.domain.CountdownReminderMath.nextFireAt(item, now) ?: run {
            db.reminders().delete(uuid)
            return null
        }
        val reminder = ReminderEntity(
            uuid = uuid,
            noteUuid = null,
            type = ReminderTypes.COUNTDOWN,
            eventAt = fireAt,
            leadTimeMinutes = 0,
            repeatRule = app.superbook.notes.domain.CountdownReminderMath.repeatRule(item.repeatYearly),
            enabled = true,
            requestCode = app.superbook.notes.domain.CountdownReminderMath.requestCode(item.uuid),
            updatedAt = now,
        )
        db.reminders().upsert(reminder)
        return reminder
    }

    suspend fun duplicateCountdown(uuid: String): app.superbook.notes.domain.CountdownDuplicateResult {
        val source = db.countdowns().get(uuid) ?: error("倒数日不存在")
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val copiedBg = source.backgroundPath?.let { path ->
            val src = java.io.File(path)
            if (!src.isFile) {
                null
            } else {
                val dest = java.io.File(files.countdownBg, "$newId.jpg")
                src.copyTo(dest, overwrite = true)
                dest.absolutePath
            }
        }
        val copy = CountdownEntity(
            uuid = newId,
            title = app.superbook.notes.domain.CountdownDuplicate.copyTitle(source.title),
            eventAt = source.eventAt,
            countDown = source.countDown,
            repeatYearly = source.repeatYearly,
            backgroundPath = copiedBg,
            createdAt = now,
            updatedAt = now,
            pinned = source.pinned,
        )
        upsertCountdown(copy)
        val originalHadReminder = countdownReminder(source.uuid)?.enabled == true
        var reminderCopied = false
        if (originalHadReminder) {
            reminderCopied = setCountdownReminder(copy, true) != null
        }
        return app.superbook.notes.domain.CountdownDuplicateResult(
            copy = copy,
            reminderCopied = reminderCopied,
            originalHadReminder = originalHadReminder,
        )
    }

    suspend fun deleteCountdown(uuid: String) {
        val item = db.countdowns().get(uuid)
        db.countdowns().delete(uuid)
        db.reminders().delete(app.superbook.notes.domain.CountdownReminderMath.reminderUuid(uuid))
        item?.backgroundPath?.let { path ->
            val file = java.io.File(path)
            if (file.absolutePath.startsWith(files.countdownBg.absolutePath)) file.delete()
        }
        changed()
    }
    suspend fun getCountdown(uuid: String) = db.countdowns().get(uuid)

    suspend fun replaceAllFromBackup(
        notes: List<NoteEntity>,
        notebooks: List<NotebookEntity>,
        attachments: List<AttachmentEntity>,
        reminders: List<ReminderEntity>,
        countdowns: List<CountdownEntity>,
    ) {
        notebooks.forEach { db.notebooks().upsert(it) }
        notes.forEach { db.notes().upsert(it) }
        attachments.forEach { db.attachments().upsert(it) }
        reminders.forEach { db.reminders().upsert(it) }
        countdowns.forEach { db.countdowns().upsert(it) }
    }

    suspend fun upsertTagEntity(tag: TagEntity) = db.tags().upsert(tag)
    suspend fun upsertNoteTag(link: NoteTagEntity) = db.noteTags().upsert(link)
    suspend fun upsertTemplateEntity(item: TemplateEntity) = db.templates().upsert(item)
    suspend fun getTag(uuid: String) = db.tags().get(uuid)
    suspend fun getTemplate(uuid: String) = db.templates().get(uuid)

    suspend fun upsertNoteEntity(note: NoteEntity) = db.notes().upsert(note)

    private suspend fun recordHistorySnapshot(previous: NoteEntity) {
        if (previous.encrypted) {
            val notebookId = previous.notebookUuid ?: return
            if (session.notebookKey(notebookId) == null) return
        }
        val decoded = runCatching { decodeDocument(previous) }.getOrNull() ?: return
        val plain = NoteDocument.stringify(decoded)
        if (decoded.charCount() == 0 && decoded.attachmentCount() == 0 && !decoded.hasDivider()) return
        val latest = db.noteHistory().forNote(previous.uuid).firstOrNull()
        val latestPlain = latest?.let { item ->
            decodeHistory(item, previous)?.let { NoteDocument.stringify(it) }
        }
        if (!NoteHistory.shouldKeepSnapshot(plain, latestPlain)) return
        db.noteHistory().upsert(
            NoteHistoryEntity(
                uuid = UUID.randomUUID().toString(),
                noteUuid = previous.uuid,
                title = previous.title,
                bodyJson = previous.bodyJson,
                savedAt = previous.updatedAt,
                encrypted = previous.encrypted,
            ),
        )
        trimHistory(previous.uuid)
    }

    private suspend fun trimHistory(noteUuid: String) {
        val items = db.noteHistory().forNote(noteUuid)
        val extra = NoteHistory.trimToLimit(items.size)
        items.takeLast(extra).forEach { db.noteHistory().delete(it.uuid) }
    }

    private suspend fun canDecodeHistory(item: NoteHistoryEntity, note: NoteEntity): Boolean =
        decodeHistory(item, note) != null

    private suspend fun decodeHistory(item: NoteHistoryEntity, note: NoteEntity): NoteDocument? {
        if (!item.encrypted) return NoteDocument.parse(item.bodyJson)
        val notebookId = note.notebookUuid ?: return null
        val key = session.notebookKey(notebookId) ?: return null
        return runCatching {
            val plain = CryptoEngine.decrypt(android.util.Base64.decode(item.bodyJson, android.util.Base64.NO_WRAP), key)
            NoteDocument.parse(plain.decodeToString())
        }.getOrNull()
    }

    private suspend fun encryptHistory(noteUuid: String, dek: SecretKey) {
        db.noteHistory().forNote(noteUuid).forEach { item ->
            if (item.encrypted) return@forEach
            val bodyCipher = CryptoEngine.encrypt(item.bodyJson.encodeToByteArray(), dek)
            val titleCipher = CryptoEngine.encrypt(item.title.encodeToByteArray(), dek)
            db.noteHistory().upsert(
                item.copy(
                    title = android.util.Base64.encodeToString(titleCipher, android.util.Base64.NO_WRAP),
                    bodyJson = android.util.Base64.encodeToString(bodyCipher, android.util.Base64.NO_WRAP),
                    encrypted = true,
                ),
            )
        }
    }

    private suspend fun decryptHistory(noteUuid: String, key: SecretKey) {
        db.noteHistory().forNote(noteUuid).forEach { item ->
            if (!item.encrypted) return@forEach
            val decoded = runCatching {
                val body = CryptoEngine.decrypt(android.util.Base64.decode(item.bodyJson, android.util.Base64.NO_WRAP), key).decodeToString()
                val title = CryptoEngine.decrypt(android.util.Base64.decode(item.title, android.util.Base64.NO_WRAP), key).decodeToString()
                item.copy(title = title, bodyJson = body, encrypted = false)
            }.getOrNull()
            if (decoded == null) {
                db.noteHistory().delete(item.uuid)
            } else {
                db.noteHistory().upsert(decoded)
            }
        }
    }

    private suspend fun reprotectHistory(
        noteUuid: String,
        oldNotebook: String?,
        wasEncrypted: Boolean,
        newNotebook: String?,
        nowEncrypted: Boolean,
    ) {
        val oldKey = if (wasEncrypted) oldNotebook?.let { session.notebookKey(it) } else null
        val newKey = if (nowEncrypted) newNotebook?.let { session.notebookKey(it) } else null
        if (wasEncrypted && oldKey == null) {
            db.noteHistory().deleteForNote(noteUuid)
            return
        }
        db.noteHistory().forNote(noteUuid).forEach { item ->
            val plainBody = if (item.encrypted) {
                val key = oldKey ?: return@forEach
                runCatching {
                    CryptoEngine.decrypt(android.util.Base64.decode(item.bodyJson, android.util.Base64.NO_WRAP), key).decodeToString()
                }.getOrNull() ?: run {
                    db.noteHistory().delete(item.uuid)
                    return@forEach
                }
            } else {
                item.bodyJson
            }
            val plainTitle = if (item.encrypted) {
                val key = oldKey ?: return@forEach
                runCatching {
                    CryptoEngine.decrypt(android.util.Base64.decode(item.title, android.util.Base64.NO_WRAP), key).decodeToString()
                }.getOrDefault("")
            } else {
                item.title
            }
            if (nowEncrypted) {
                val key = newKey ?: error("请先解锁笔记本")
                val bodyCipher = CryptoEngine.encrypt(plainBody.encodeToByteArray(), key)
                val titleCipher = CryptoEngine.encrypt(plainTitle.encodeToByteArray(), key)
                db.noteHistory().upsert(
                    item.copy(
                        title = android.util.Base64.encodeToString(titleCipher, android.util.Base64.NO_WRAP),
                        bodyJson = android.util.Base64.encodeToString(bodyCipher, android.util.Base64.NO_WRAP),
                        encrypted = true,
                    ),
                )
            } else {
                db.noteHistory().upsert(item.copy(title = plainTitle, bodyJson = plainBody, encrypted = false))
            }
        }
    }
    suspend fun upsertNotebookEntity(item: NotebookEntity) = db.notebooks().upsert(item)
    suspend fun upsertAttachmentEntity(item: AttachmentEntity) = db.attachments().upsert(item)

    fun unlockedIds(): List<String> {
        val ids = session.unlockedNotebookIds().toList()
        return ids.ifEmpty { listOf("__none__") }
    }

    private suspend fun List<NoteEntity>.filterVisible(): List<NoteEntity> {
        val encryptedIds = db.notebooks().allActive().filter { it.encrypted }.map { it.uuid }.toSet()
        val unlocked = session.unlockedNotebookIds()
        return filter { note ->
            val nb = note.notebookUuid
            nb == null || nb !in encryptedIds || nb in unlocked
        }
    }

    private suspend fun visibleActiveNotes(): List<NoteEntity> =
        db.notes().all().filter { it.deletedAt == null && it.archivedAt == null }.filterVisible()

    private suspend fun List<NoteEntity>.filterVisibleIncludingLockedNotebooks(): List<NoteEntity> {
        val encryptedIds = db.notebooks().all().filter { it.encrypted }.map { it.uuid }.toSet()
        val unlocked = session.unlockedNotebookIds()
        return filter { note ->
            val nb = note.notebookUuid
            nb == null || nb !in encryptedIds || nb in unlocked
        }
    }

    private suspend fun isNoteVisible(note: NoteEntity): Boolean {
        val notebookId = note.notebookUuid ?: return true
        val notebook = db.notebooks().get(notebookId) ?: return true
        if (!notebook.encrypted) return true
        return session.isNotebookUnlocked(notebookId)
    }

    private suspend fun protectForStorage(document: NoteDocument, notebookUuid: String?): StoredBody {
        val notebook = notebookUuid?.let { db.notebooks().get(it) }
        val title = document.titleFromFirstLine()
        if (notebook?.encrypted != true) {
            return StoredBody(title, NoteDocument.stringify(document), false)
        }
        val key = session.notebookKey(notebook.uuid) ?: error("请先解锁笔记本")
        val body = CryptoEngine.encrypt(NoteDocument.stringify(document).encodeToByteArray(), key)
        val titleCipher = CryptoEngine.encrypt(title.encodeToByteArray(), key)
        return StoredBody(
            title = android.util.Base64.encodeToString(titleCipher, android.util.Base64.NO_WRAP),
            bodyJson = android.util.Base64.encodeToString(body, android.util.Base64.NO_WRAP),
            encrypted = true,
        )
    }

    private suspend fun reprotectAttachments(
        noteUuid: String,
        oldNotebook: String?,
        wasEncrypted: Boolean,
        newNotebook: String?,
        nowEncrypted: Boolean,
    ) {
        val oldKey = if (wasEncrypted) {
            val id = oldNotebook ?: error("请先解锁原笔记本")
            session.notebookKey(id) ?: error("请先解锁原笔记本")
        } else {
            null
        }
        val newKey = if (nowEncrypted) {
            val id = newNotebook ?: error("请先解锁笔记本")
            session.notebookKey(id) ?: error("请先解锁笔记本")
        } else {
            null
        }
        if (oldKey == null && newKey == null) return
        val plains = db.attachments().forNote(noteUuid).map { att ->
            val file = files.fileFor(att.relativePath)
            if (!file.exists()) error("附件缺失，无法移动笔记：${att.relativePath}")
            val plain = when {
                att.encrypted -> CryptoEngine.decrypt(file.readBytes(), oldKey ?: error("请先解锁原笔记本"))
                else -> file.readBytes()
            }
            att to plain
        }
        val staged = plains.map { (att, plain) ->
            val fileName = att.relativePath.substringAfterLast('/').removeSuffix(".sbx")
            val storedName = if (newKey != null) "$fileName.sbx" else fileName
            val newPath = "$noteUuid/$storedName"
            val bytes = if (newKey != null) CryptoEngine.encrypt(plain, newKey) else plain
            Triple(att, newPath, bytes)
        }
        staged.forEach { (_, newPath, bytes) ->
            files.fileFor(newPath).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        }
        staged.forEach { (att, newPath, _) ->
            db.attachments().upsert(att.copy(relativePath = newPath, encrypted = newKey != null))
            if (newPath != att.relativePath) files.delete(att.relativePath)
        }
    }

    private suspend fun encryptAttachments(noteUuid: String, key: SecretKey) {
        db.attachments().forNote(noteUuid).forEach { att ->
            if (att.encrypted) return@forEach
            val source = files.fileFor(att.relativePath)
            if (!source.exists()) error("附件缺失，无法加密：${att.relativePath}")
            val plain = source.readBytes()
            val newPath = att.relativePath + ".sbx"
            files.fileFor(newPath).apply { parentFile?.mkdirs() }.writeBytes(CryptoEngine.encrypt(plain, key))
            files.delete(att.relativePath)
            db.attachments().upsert(att.copy(relativePath = newPath, encrypted = true))
        }
    }

    private suspend fun reprotectBackground(
        noteUuid: String,
        path: String?,
        oldNotebook: String?,
        wasEncrypted: Boolean,
        newNotebook: String?,
        nowEncrypted: Boolean,
    ): String? {
        if (path.isNullOrBlank()) return null
        val source = java.io.File(path)
        if (!source.exists()) error("笔记背景缺失，无法移动笔记")
        val oldKey = if (wasEncrypted) {
            val id = oldNotebook ?: error("请先解锁原笔记本")
            session.notebookKey(id) ?: error("请先解锁原笔记本")
        } else {
            null
        }
        val newKey = if (nowEncrypted) {
            val id = newNotebook ?: error("请先解锁笔记本")
            session.notebookKey(id) ?: error("请先解锁笔记本")
        } else {
            null
        }
        val plain = files.readNoteBackground(path, oldKey)
        return files.writeNoteBackground(noteUuid, plain, newKey)
    }

    private suspend fun encryptBackground(noteUuid: String, key: SecretKey) {
        val note = db.notes().get(noteUuid) ?: return
        val path = note.backgroundPath ?: return
        if (path.endsWith(".sbx")) return
        val source = java.io.File(path)
        if (!source.exists()) error("笔记背景缺失，无法加密")
        val stored = files.writeNoteBackground(noteUuid, source.readBytes(), key)
        db.notes().upsert(note.copy(backgroundPath = stored, encrypted = true, dirty = true))
    }

    private suspend fun decryptBackground(noteUuid: String, key: SecretKey) {
        val note = db.notes().get(noteUuid) ?: return
        val path = note.backgroundPath ?: return
        if (!path.endsWith(".sbx")) return
        val source = java.io.File(path)
        if (!source.exists()) error("笔记背景缺失，无法解除加密")
        val stored = files.writeNoteBackground(noteUuid, files.readNoteBackground(path, key), null)
        db.notes().upsert(note.copy(backgroundPath = stored, encrypted = false, dirty = true))
    }

    private suspend fun decryptAttachments(noteUuid: String, key: SecretKey) {
        db.attachments().forNote(noteUuid).forEach { att ->
            if (!att.encrypted) return@forEach
            val source = files.fileFor(att.relativePath)
            if (!source.exists()) error("附件缺失，无法解除加密：${att.relativePath}")
            val plain = CryptoEngine.decrypt(source.readBytes(), key)
            val newPath = att.relativePath.removeSuffix(".sbx")
            files.fileFor(newPath).writeBytes(plain)
            files.delete(att.relativePath)
            db.attachments().upsert(att.copy(relativePath = newPath, encrypted = false))
        }
    }

    private data class StoredBody(val title: String, val bodyJson: String, val encrypted: Boolean)
}

internal fun escapeLike(raw: String): String {
    return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}

object ReminderTypes {
    const val NOTE = "NOTE"
    const val DAILY_WRITE = "DAILY_WRITE"
    const val TEST = "TEST"
    const val COUNTDOWN = "COUNTDOWN"
}

object RepeatRules {
    const val NONE = "NONE"
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val YEARLY = "YEARLY"
}
