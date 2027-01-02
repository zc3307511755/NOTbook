package app.superbook.notes.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.domain.BlockOrder
import app.superbook.notes.domain.CompletedTodoMove
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.MarkdownLinks
import app.superbook.notes.domain.NoteFindReplace
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ocr.OcrScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class EditorState(
    val note: NoteEntity? = null,
    val document: NoteDocument = NoteDocument.empty(),
    val paperId: String = "sand",
    val backgroundPath: String? = null,
    val notebookUuid: String? = null,
    val saving: Boolean = false,
    val savedAt: Long? = null,
    val message: String? = null,
    val query: String = "",
    val replaceWith: String = "",
    val matchIndex: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val locked: Boolean = false,
    val missing: Boolean = false,
)

class EditorViewModel(
    private val container: AppContainer,
    private val noteId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state
    private val undo = ArrayDeque<NoteDocument>()
    private val redo = ArrayDeque<NoteDocument>()
    private var saveJob: Job? = null
    private var appearanceJob: Job? = null
    private var applyingHistory = false
    private val saveMutex = Mutex()
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var savedFingerprint: String? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val note = container.repo.getNote(noteId)
        if (note == null) {
            _state.value = EditorState(missing = true, message = "笔记不存在或已被删除")
            return
        }
        if (note.deletedAt != null) {
            _state.value = EditorState(note = note, missing = true, message = "这条笔记在回收站里，请先恢复再编辑")
            return
        }
        if (note.encrypted) {
            val notebookId = note.notebookUuid
            if (notebookId == null || container.session.notebookKey(notebookId) == null) {
                _state.value = EditorState(note = note, locked = true, message = "请先解锁笔记本后再编辑")
                return
            }
        }
        val doc = container.repo.decodeDocument(note)
        if (note.archivedAt == null) {
            container.settings.rememberRecentOpen(note.uuid)
        }
        val loaded = EditorState(
            note = note,
            document = doc,
            paperId = note.paperId,
            backgroundPath = note.backgroundPath,
            notebookUuid = note.notebookUuid,
        )
        savedFingerprint = fingerprint(loaded)
        _state.value = loaded
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(query = q, matchIndex = 0)
    }

    fun setReplaceWith(value: String) {
        _state.value = _state.value.copy(replaceWith = value)
    }

    fun matchCount(): Int = NoteFindReplace.matches(_state.value.document, _state.value.query).size

    fun currentMatchBlockId(): String? {
        val found = NoteFindReplace.matches(_state.value.document, _state.value.query)
        if (found.isEmpty()) return null
        return found[_state.value.matchIndex.coerceIn(0, found.lastIndex)].blockId
    }

    fun nextMatch() {
        val count = matchCount()
        if (count <= 0) return
        _state.value = _state.value.copy(matchIndex = (_state.value.matchIndex + 1) % count)
    }

    fun previousMatch() {
        val count = matchCount()
        if (count <= 0) return
        _state.value = _state.value.copy(matchIndex = (_state.value.matchIndex - 1 + count) % count)
    }

    fun replaceCurrentMatch() {
        val current = _state.value
        if (current.locked || current.missing) {
            _state.value = current.copy(message = NoteFindReplace.LOCKED)
            return
        }
        val result = NoteFindReplace.replaceCurrent(
            document = current.document,
            query = current.query,
            replacement = current.replaceWith,
            currentIndex = current.matchIndex,
        )
        if (result.replaced > 0) {
            commit(result.document)
            val remaining = NoteFindReplace.matches(result.document, current.query).size
            _state.value = _state.value.copy(
                message = result.message,
                matchIndex = if (remaining == 0) 0 else current.matchIndex.coerceAtMost(remaining - 1),
            )
        } else {
            _state.value = current.copy(message = result.message)
        }
    }

    fun replaceAllMatches() {
        val current = _state.value
        if (current.locked || current.missing) {
            _state.value = current.copy(message = NoteFindReplace.LOCKED)
            return
        }
        val result = NoteFindReplace.replaceAll(
            document = current.document,
            query = current.query,
            replacement = current.replaceWith,
        )
        if (result.replaced > 0) {
            commit(result.document)
            _state.value = _state.value.copy(message = result.message, matchIndex = 0)
        } else {
            _state.value = current.copy(message = result.message)
        }
    }

    suspend fun restoreHistoryVersion(historyUuid: String) {
        val current = _state.value
        if (current.locked || current.missing) {
            _state.value = current.copy(message = NoteHistory.LOCKED)
            return
        }
        flush()
        runCatching { container.repo.restoreHistory(noteId, historyUuid) }
            .onSuccess {
                val doc = container.repo.decodeDocument(it)
                commit(doc)
                savedFingerprint = fingerprint(_state.value)
                _state.value = _state.value.copy(note = it, message = NoteHistory.RESTORED)
            }
            .onFailure { _state.value = _state.value.copy(message = it.message ?: "无法恢复这个版本") }
    }

    suspend fun clearHistoryVersions(): Int {
        val current = _state.value
        if (current.locked || current.missing) {
            _state.value = current.copy(message = NoteHistory.LOCKED)
            error(NoteHistory.LOCKED)
        }
        flush()
        val cleared = container.repo.clearHistory(noteId)
        if (cleared <= 0) {
            _state.value = _state.value.copy(message = NoteHistory.CLEAR_EMPTY)
        } else {
            _state.value = _state.value.copy(message = NoteHistory.CLEARED)
        }
        return cleared
    }

    fun showMessage(message: String) {
        _state.value = _state.value.copy(message = message)
    }

    fun updateBlock(id: String, transform: (NoteBlock) -> NoteBlock) {
        val current = _state.value.document
        val next = current.copy(blocks = current.blocks.map { if (it.id == id) transform(it) else it })
        commit(next)
    }

    fun toggleTodo(id: String) {
        val current = _state.value
        if (current.locked || current.missing) return
        viewModelScope.launch {
            if (_state.value.locked || _state.value.missing) return@launch
            val enabled = container.settings.current().moveCompletedTodosDown
            val toggled = _state.value.document.withToggledTodo(id)
            val block = toggled.blocks.firstOrNull { it.id == id } as? NoteBlock.Todo
            val next = if (enabled && block?.checked == true) {
                toggled.copy(blocks = CompletedTodoMove.placeAfterLastUnchecked(toggled.blocks, id))
            } else {
                toggled
            }
            commit(next)
        }
    }

    fun addParagraph() = insert(NoteBlock.Paragraph(firstLineIndent = false))
    fun addTodo() = insert(NoteBlock.Todo())
    fun addBullet(indent: Boolean = false) = insert(NoteBlock.Bullet(indent = indent))
    fun addQuote() = insert(NoteBlock.Quote())
    fun addCode() = insert(NoteBlock.Code())
    fun addDivider() = insert(NoteBlock.Divider())
    fun addTable() = insert(
        NoteBlock.Table(
            rows = listOf(
                listOf("列1", "列2"),
                listOf("", ""),
            ),
        ),
    )

    fun removeBlock(id: String) {
        val current = _state.value
        if (current.locked || current.missing) return
        val block = current.document.blocks.find { it.id == id } ?: return
        val remaining = current.document.blocks.filterNot { it.id == id }
        val nextBlocks = remaining.ifEmpty { listOf(NoteBlock.Paragraph()) }
        commit(current.document.copy(blocks = nextBlocks))
    }

    fun moveBlock(id: String, delta: Int) {
        val current = _state.value
        if (current.locked || current.missing) {
            if (current.locked) {
                _state.value = current.copy(message = BlockOrder.LOCKED)
            }
            return
        }
        val next = BlockOrder.move(current.document.blocks, id, delta)
        if (next == current.document.blocks) return
        commit(current.document.copy(blocks = next))
    }

    fun indentFirstLine() {
        val blocks = _state.value.document.blocks.toMutableList()
        val index = blocks.indexOfFirst { it is NoteBlock.Paragraph }
        if (index < 0) {
            _state.value = _state.value.copy(message = "请先添加一段文字再设置首行缩进")
            return
        }
        val paragraph = blocks[index] as NoteBlock.Paragraph
        blocks[index] = paragraph.copy(firstLineIndent = !paragraph.firstLineIndent)
        commit(_state.value.document.copy(blocks = blocks))
    }

    fun setPaper(id: String) {
        if (_state.value.locked || _state.value.missing) return
        appearanceJob = saveScope.launch {
            flush()
            runCatching { container.repo.setNotePaper(noteId, id) }
                .onSuccess { note ->
                    _state.value = _state.value.copy(note = note, paperId = id, backgroundPath = note.backgroundPath)
                    savedFingerprint = fingerprint(_state.value)
                }
                .onFailure { _state.value = _state.value.copy(message = it.message ?: "无法更换纸张") }
        }
    }

    fun setBackgroundPhoto(bytes: ByteArray) {
        if (_state.value.locked || _state.value.missing) return
        appearanceJob = saveScope.launch {
            flush()
            runCatching { container.repo.setNoteBackground(noteId, bytes) }
                .onSuccess { note ->
                    _state.value = _state.value.copy(note = note, backgroundPath = note.backgroundPath)
                    savedFingerprint = fingerprint(_state.value)
                }
                .onFailure { _state.value = _state.value.copy(message = it.message ?: "无法设置背景") }
        }
    }

    fun clearBackgroundPhoto() {
        if (_state.value.locked || _state.value.missing) return
        appearanceJob = saveScope.launch {
            flush()
            runCatching { container.repo.clearNoteBackground(noteId) }
                .onSuccess { note ->
                    _state.value = _state.value.copy(note = note, backgroundPath = null)
                    savedFingerprint = fingerprint(_state.value)
                }
                .onFailure { _state.value = _state.value.copy(message = it.message ?: "无法去掉背景") }
        }
    }

    fun setNotebook(uuid: String?) {
        if (_state.value.locked || _state.value.missing) return
        val prev = _state.value.notebookUuid
        if (prev == uuid) return
        if (uuid != null) {
            saveScope.launch {
                val notebook = container.repo.getNotebook(uuid)
                if (notebook?.encrypted == true && !container.session.isNotebookUnlocked(uuid)) {
                    _state.value = _state.value.copy(message = "请先解锁该笔记本")
                    return@launch
                }
                moveNotebook(uuid, prev)
            }
            return
        }
        moveNotebook(uuid, prev)
    }

    private fun moveNotebook(uuid: String?, prev: String?) {
        _state.value = _state.value.copy(notebookUuid = uuid)
        saveJob?.cancel()
        saveScope.launch {
            val result = flush()
            if (result.isFailure) {
                _state.value = _state.value.copy(
                    notebookUuid = prev,
                    message = result.exceptionOrNull()?.message ?: "无法移动到该笔记本",
                )
            }
        }
    }

    fun undo() {
        if (undo.isEmpty()) return
        redo.addLast(_state.value.document)
        applyingHistory = true
        _state.value = _state.value.copy(document = undo.removeLast(), canUndo = undo.isNotEmpty(), canRedo = true)
        applyingHistory = false
        scheduleSave()
    }

    fun redo() {
        if (redo.isEmpty()) return
        undo.addLast(_state.value.document)
        applyingHistory = true
        _state.value = _state.value.copy(document = redo.removeLast(), canUndo = true, canRedo = redo.isNotEmpty())
        applyingHistory = false
        scheduleSave()
    }

    fun addAttachment(kind: AttachmentKind, ext: String, mime: String, bytes: ByteArray) {
        saveScope.launch { addAttachmentNow(kind, ext, mime, bytes) }
    }

    suspend fun addAttachmentNow(kind: AttachmentKind, ext: String, mime: String, bytes: ByteArray) {
        val doc = _state.value.document
        if (doc.attachmentCount() >= Limits.MAX_ATTACHMENTS) {
            _state.value = _state.value.copy(message = "附件不能超过 ${Limits.MAX_ATTACHMENTS} 个")
            return
        }
        if (bytes.size > Limits.LARGE_VIDEO_BYTES) {
            _state.value = _state.value.copy(message = "附件不能超过 ${Limits.LARGE_VIDEO_BYTES / (1024 * 1024)} MB")
            return
        }
        saveJob?.cancel()
        val result = saveMutex.withLock {
            val written = writeUnlocked(_state.value)
            if (written.isFailure) return@withLock written
            runCatching {
                val att = container.repo.addAttachment(noteId, kind, ext, mime, bytes)
                commit(documentWithAttachment(att.uuid, kind), schedule = false)
                writeUnlocked(_state.value).getOrThrow()
            }
        }
        result.onFailure { _state.value = _state.value.copy(message = it.message ?: "附件保存失败") }
    }

    fun addAttachmentUri(kind: AttachmentKind, ext: String, mime: String, uri: Uri) {
        saveScope.launch {
            val doc = _state.value.document
            if (doc.attachmentCount() >= Limits.MAX_ATTACHMENTS) {
                _state.value = _state.value.copy(message = "附件不能超过 ${Limits.MAX_ATTACHMENTS} 个")
                return@launch
            }
            val length = container.files.lengthOf(uri)
            if (length > Limits.LARGE_VIDEO_BYTES) {
                _state.value = _state.value.copy(message = "附件不能超过 ${Limits.LARGE_VIDEO_BYTES / (1024 * 1024)} MB")
                return@launch
            }
            saveJob?.cancel()
            val result = saveMutex.withLock {
                val written = writeUnlocked(_state.value)
                if (written.isFailure) return@withLock written
                runCatching {
                    val att = container.repo.addAttachmentUri(noteId, kind, ext, mime, uri)
                    commit(documentWithAttachment(att.uuid, kind), schedule = false)
                    writeUnlocked(_state.value).getOrThrow()
                }
            }
            result.onFailure { _state.value = _state.value.copy(message = it.message ?: "附件保存失败") }
        }
    }

    fun scanBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _state.value = _state.value.copy(message = "正在识别文字…")
            runCatching { OcrScanner.recognize(bitmap) }
                .onSuccess { text ->
                    if (text.isBlank()) {
                        _state.value = _state.value.copy(message = "没有识别到文字")
                    } else {
                        insert(NoteBlock.Paragraph(text = text))
                        _state.value = _state.value.copy(message = "已插入识别结果")
                    }
                }
                .onFailure {
                    _state.value = _state.value.copy(message = "识别失败：${it.message ?: "未知错误"}")
                }
        }
    }

    fun insertSignature(bitmap: Bitmap) {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        addAttachment(AttachmentKind.SIGNATURE, "png", "image/png", out.toByteArray())
    }

    fun pin(pinned: Boolean) {
        if (_state.value.locked || _state.value.missing) return
        saveScope.launch {
            flush()
            runCatching { container.repo.pin(noteId, pinned) }
                .onFailure { _state.value = _state.value.copy(message = it.message) }
            val note = container.repo.getNote(noteId)
            _state.value = _state.value.copy(note = note ?: _state.value.note)
        }
    }

    fun favorite(favorited: Boolean) {
        if (_state.value.locked || _state.value.missing) return
        saveScope.launch {
            flush()
            runCatching { container.repo.favorite(noteId, favorited) }
                .onFailure { _state.value = _state.value.copy(message = it.message) }
            val note = container.repo.getNote(noteId)
            _state.value = _state.value.copy(note = note ?: _state.value.note)
        }
    }

    fun toggleHeading() = commit(_state.value.document.toggleHeadingOnLastTextBlock())
    fun toggleBold() = commit(_state.value.document.toggleBoldOnLastTextBlock())
    fun toggleItalic() = commit(_state.value.document.toggleItalicOnLastTextBlock())
    fun toggleUnderline() = commit(_state.value.document.toggleUnderlineOnLastTextBlock())
    fun toggleStrikethrough() = commit(_state.value.document.toggleStrikethroughOnLastTextBlock())

    fun insertRecognizedText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        insert(NoteBlock.Paragraph(text = trimmed))
    }

    fun insertLink(label: String, url: String) {
        if (!MarkdownLinks.isSafeHttpUrl(url)) {
            _state.value = _state.value.copy(message = MarkdownLinks.unsafeMessage())
            return
        }
        val blocks = _state.value.document.blocks.toMutableList()
        val index = blocks.indexOfLast {
            it is NoteBlock.Paragraph || it is NoteBlock.Todo || it is NoteBlock.Bullet || it is NoteBlock.Quote
        }
        if (index < 0) {
            insert(NoteBlock.Paragraph(text = MarkdownLinks.format(label, url)))
            return
        }
        blocks[index] = when (val block = blocks[index]) {
            is NoteBlock.Paragraph -> block.copy(text = MarkdownLinks.appendToText(block.text, label, url))
            is NoteBlock.Todo -> block.copy(text = MarkdownLinks.appendToText(block.text, label, url))
            is NoteBlock.Bullet -> block.copy(text = MarkdownLinks.appendToText(block.text, label, url))
            is NoteBlock.Quote -> block.copy(text = MarkdownLinks.appendToText(block.text, label, url))
            else -> block
        }
        commit(_state.value.document.copy(blocks = blocks))
    }

    suspend fun deleteAndWait() {
        flush()
        container.trashNote(noteId)
    }

    suspend fun archiveAndWait() {
        flush()
        container.repo.archive(noteId)
        val note = container.repo.getNote(noteId)
        _state.value = _state.value.copy(note = note, message = "已归档。可在设置的已归档里找回。")
    }

    suspend fun unarchiveAndReload() {
        container.repo.unarchive(noteId)
        load()
        _state.value = _state.value.copy(message = "已取消归档，笔记回到原来的笔记本。")
    }

    suspend fun discardIfEmpty() {
        appearanceJob?.join()
        flush()
        val current = _state.value
        if (current.locked || current.missing || current.note == null) return
        val note = container.repo.getNote(noteId) ?: return
        if (current.document.charCount() > 0 || current.document.attachmentCount() > 0 || current.document.hasDivider()) return
        if (note.pinnedAt != null) return
        if (note.favoritedAt != null) return
        if (container.repo.tagsForNote(noteId).isNotEmpty()) return
        if (container.repo.reminderFor(noteId)?.enabled == true) return
        if (!note.backgroundPath.isNullOrBlank()) return
        val defaultPaper = container.settings.current().defaultPaper
        if (note.paperId != defaultPaper) return
        container.permanentlyDelete(noteId)
    }

    fun saveReminder(eventAt: Long, lead: Int, repeat: String) {
        saveScope.launch {
            if (ReminderMath.oneShotExpired(eventAt, lead, repeat, System.currentTimeMillis())) {
                _state.value = _state.value.copy(message = "提醒时间已经过了")
                return@launch
            }
            val reminder = app.superbook.notes.data.db.ReminderEntity(
                uuid = container.repo.reminderFor(noteId)?.uuid ?: UUID.randomUUID().toString(),
                noteUuid = noteId,
                type = ReminderTypes.NOTE,
                eventAt = eventAt,
                leadTimeMinutes = lead,
                repeatRule = repeat,
                enabled = true,
                requestCode = ReminderMath.requestCodeForNote(noteId),
                updatedAt = System.currentTimeMillis(),
            )
            container.repo.upsertReminder(reminder)
            container.scheduler.schedule(reminder)
            val delayNote = if (container.scheduler.exactAlarmsAllowed()) "" else "。系统未允许精确闹钟，提醒可能延迟"
            _state.value = _state.value.copy(message = "已设置提醒$delayNote")
        }
    }

    fun clearReminder() {
        saveScope.launch {
            val existing = container.repo.reminderFor(noteId) ?: return@launch
            container.scheduler.cancelWithSnooze(existing.requestCode)
            container.repo.deleteReminder(existing.uuid)
            _state.value = _state.value.copy(message = "已取消提醒")
        }
    }

    fun enqueueFlush() {
        saveJob?.cancel()
        saveScope.launch { flush() }
    }

    fun persistLeaving(audio: ByteArray?) {
        saveJob?.cancel()
        saveScope.launch {
            if (audio != null) addAttachmentNow(AttachmentKind.AUDIO, "m4a", "audio/mp4", audio)
            flush()
        }
    }

    fun persistLeavingBlocking(audio: ByteArray?) {
        saveJob?.cancel()
        runBlocking {
            if (audio != null) addAttachmentNow(AttachmentKind.AUDIO, "m4a", "audio/mp4", audio)
            flush()
        }
    }

    fun flushBlocking() {
        runBlocking { flush() }
    }

    suspend fun flush(): Result<Unit> {
        saveJob?.cancel()
        return withContext(NonCancellable) {
            saveMutex.withLock { writeUnlocked(_state.value) }
        }
    }

    override fun onCleared() {
        val snapshot = _state.value
        saveJob?.cancel()
        runBlocking {
            withContext(NonCancellable) {
                saveMutex.withLock { writeUnlocked(snapshot) }
            }
        }
        super.onCleared()
    }

    private fun documentWithAttachment(id: String, kind: AttachmentKind): NoteDocument {
        return _state.value.document.copy(blocks = _state.value.document.blocks + NoteBlock.Attachment(attachmentId = id, kind = kind))
    }

    private fun insert(block: NoteBlock) {
        commit(_state.value.document.copy(blocks = _state.value.document.blocks + block))
    }

    private fun commit(next: NoteDocument, schedule: Boolean = true) {
        if (_state.value.locked || _state.value.missing) return
        if (next.charCount() > Limits.MAX_NOTE_CHARS) {
            _state.value = _state.value.copy(message = "正文超过 ${Limits.MAX_NOTE_CHARS} 字")
            return
        }
        if (!applyingHistory) {
            undo.addLast(_state.value.document)
            if (undo.size > 80) undo.removeFirst()
            redo.clear()
        }
        _state.value = _state.value.copy(document = next, canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty(), message = null)
        if (schedule) scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(Limits.AUTOSAVE_DELAY_MS)
            saveMutex.withLock { writeUnlocked(_state.value) }
        }
    }

    private suspend fun writeUnlocked(snapshot: EditorState): Result<Unit> {
        if (snapshot.note == null || snapshot.locked || snapshot.missing) return Result.success(Unit)
        val fp = fingerprint(snapshot)
        if (fp == savedFingerprint) return Result.success(Unit)
        _state.value = _state.value.copy(saving = true)
        return runCatching {
            container.repo.saveNote(noteId, snapshot.document, snapshot.notebookUuid, snapshot.paperId)
        }.onSuccess {
            savedFingerprint = fp
            _state.value = _state.value.copy(note = it, saving = false, savedAt = System.currentTimeMillis())
            val keep = buildSet {
                addAll(snapshot.document.attachmentIds())
                undo.forEach { addAll(it.attachmentIds()) }
                redo.forEach { addAll(it.attachmentIds()) }
            }
            runCatching { container.repo.pruneUnusedAttachments(noteId, keep) }
        }.onFailure {
            _state.value = _state.value.copy(saving = false, message = it.message ?: "保存失败")
        }.map { }
    }

    private fun fingerprint(state: EditorState): String {
        return "${state.notebookUuid}|${state.paperId}|${state.backgroundPath}|${NoteDocument.stringify(state.document)}"
    }

    companion object {
        fun factory(container: AppContainer, noteId: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = EditorViewModel(container, noteId) as T
        }
    }
}

fun decodeBitmap(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
