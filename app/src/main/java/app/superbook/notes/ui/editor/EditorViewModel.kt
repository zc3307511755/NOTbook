package app.superbook.notes.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ocr.OcrScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID

data class EditorState(
    val note: NoteEntity? = null,
    val document: NoteDocument = NoteDocument.empty(),
    val paperId: String = "sand",
    val notebookUuid: String? = null,
    val saving: Boolean = false,
    val savedAt: Long? = null,
    val message: String? = null,
    val query: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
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
    private var applyingHistory = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val note = container.repo.getNote(noteId) ?: return
        val doc = container.repo.decodeDocument(note)
        _state.value = EditorState(note = note, document = doc, paperId = note.paperId, notebookUuid = note.notebookUuid)
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(query = q)
    }

    fun updateBlock(id: String, transform: (NoteBlock) -> NoteBlock) {
        val current = _state.value.document
        val next = current.copy(blocks = current.blocks.map { if (it.id == id) transform(it) else it })
        commit(next)
    }

    fun toggleTodo(id: String) {
        commit(_state.value.document.withToggledTodo(id))
    }

    fun addParagraph() = insert(NoteBlock.Paragraph(firstLineIndent = false))
    fun addTodo() = insert(NoteBlock.Todo())
    fun addBullet(indent: Boolean = false) = insert(NoteBlock.Bullet(indent = indent))

    fun indentFirstLine() {
        val blocks = _state.value.document.blocks.toMutableList()
        val first = blocks.firstOrNull()
        if (first is NoteBlock.Paragraph) {
            blocks[0] = first.copy(firstLineIndent = !first.firstLineIndent)
            commit(_state.value.document.copy(blocks = blocks))
        }
    }

    fun setPaper(id: String) {
        _state.value = _state.value.copy(paperId = id)
        scheduleSave()
    }

    fun setNotebook(uuid: String?) {
        _state.value = _state.value.copy(notebookUuid = uuid)
        scheduleSave()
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
        viewModelScope.launch {
            val doc = _state.value.document
            if (doc.attachmentCount() >= Limits.MAX_ATTACHMENTS) {
                _state.value = _state.value.copy(message = "附件不能超过 ${Limits.MAX_ATTACHMENTS} 个")
                return@launch
            }
            persistNow()
            val att = container.repo.addAttachment(noteId, kind, ext, mime, bytes)
            insert(NoteBlock.Attachment(attachmentId = att.uuid, kind = kind))
            persistNow()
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
        viewModelScope.launch { container.repo.pin(noteId, pinned); load() }
    }

    fun delete() {
        viewModelScope.launch { persistNow(); container.repo.moveToTrash(noteId) }
    }

    fun saveReminder(eventAt: Long, lead: Int, repeat: String) {
        viewModelScope.launch {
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
            _state.value = _state.value.copy(message = "已设置提醒")
        }
    }

    fun persistNowBlocking() {
        viewModelScope.launch { persistNow() }
    }

    private fun insert(block: NoteBlock) {
        commit(_state.value.document.copy(blocks = _state.value.document.blocks + block))
    }

    private fun commit(next: NoteDocument) {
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
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(Limits.AUTOSAVE_DELAY_MS)
            persistNow()
        }
    }

    private suspend fun persistNow() {
        val current = _state.value
        if (current.note == null) return
        _state.value = current.copy(saving = true)
        runCatching {
            container.repo.saveNote(noteId, current.document, current.notebookUuid, current.paperId)
        }.onSuccess {
            _state.value = _state.value.copy(note = it, saving = false, savedAt = System.currentTimeMillis())
        }.onFailure {
            _state.value = _state.value.copy(saving = false, message = it.message)
        }
    }

    companion object {
        fun factory(container: AppContainer, noteId: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = EditorViewModel(container, noteId) as T
        }
    }
}

fun decodeBitmap(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
