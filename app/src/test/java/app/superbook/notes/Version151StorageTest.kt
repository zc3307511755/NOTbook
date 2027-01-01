package app.superbook.notes

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.BlockOrder
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.NotesWidgetMath
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Version151StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var files: AttachmentStore
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        files = AttachmentStore(context)
        repo = NotesRepository(db, files, settings, UnlockSession())
        runBlocking { settings.setKeepScreenOnWhileWriting(false) }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking { settings.setKeepScreenOnWhileWriting(false) }
    }

    @Test
    fun batchArchiveLeavesLiveListsAndUndoRestoresNotes() = runBlocking {
        val notebook = repo.createNotebook("工作")
        val first = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第一条"))),
        )
        val second = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第二条"))),
        )
        repo.favorite(first.uuid, true)
        settings.rememberRecentOpen(first.uuid, 1)
        val result = repo.archiveMany(listOf(first.uuid, second.uuid))
        assertEquals(listOf(first.uuid, second.uuid), result.archivedIds)
        assertEquals(0, result.skippedLocked)
        assertNotNull(repo.getNote(first.uuid)?.archivedAt)
        assertNull(repo.getNote(first.uuid)?.deletedAt)
        assertTrue(repo.observeTimeline().first().none { it.uuid == first.uuid || it.uuid == second.uuid })
        assertTrue(repo.notesInNotebook(notebook.uuid).first().none { it.uuid == first.uuid || it.uuid == second.uuid })
        assertTrue(repo.observeFavorites().first().none { it.uuid == first.uuid })
        assertTrue(repo.search("第一条").none { it.uuid == first.uuid })
        val cal = Calendar.getInstance()
        assertTrue(
            repo.notesOnCalendarDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                CalendarTimeMode.UPDATED,
            ).none { it.uuid == first.uuid || it.uuid == second.uuid },
        )
        assertTrue(repo.observeArchived().first().any { it.uuid == first.uuid })
        assertTrue(repo.trash().first().none { it.uuid == first.uuid })
        val widgetNotes = NotesWidgetMath.notesForWidget(
            notes = repo.allNotes(),
            notebooks = repo.allNotebooks(),
            selectedUuid = null,
            unlockedIds = emptySet(),
            appLocked = false,
        )
        assertTrue(widgetNotes.none { it.uuid == first.uuid || it.uuid == second.uuid })
        repo.unarchiveMany(result.archivedIds)
        assertNull(repo.getNote(first.uuid)?.archivedAt)
        assertTrue(repo.observeTimeline().first().any { it.uuid == first.uuid })
        assertTrue(repo.notesInNotebook(notebook.uuid).first().any { it.uuid == second.uuid })
    }

    @Test
    fun batchArchiveSkipsLockedNotesAndArchivesTheRest() = runBlocking {
        val open = repo.createNotebook("公开")
        val secret = repo.createNotebook("私密")
        val visible = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "可以归档"))),
        )
        val hidden = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.encryptNotebook(secret.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        val result = repo.archiveMany(listOf(visible.uuid, hidden.uuid))
        assertEquals(listOf(visible.uuid), result.archivedIds)
        assertEquals(1, result.skippedLocked)
        assertNotNull(repo.getNote(visible.uuid)?.archivedAt)
        assertNull(repo.getNote(hidden.uuid)?.archivedAt)
        assertTrue(repo.isNoteLocked(repo.getNote(hidden.uuid)!!))
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(hidden.uuid)!!))
        assertFalse(repo.displayTitle(repo.getNote(hidden.uuid)!!).contains("秘密"))
        assertTrue(repo.unlockNotebook(secret.uuid, "secret-pass".toCharArray()))
        repo.archive(hidden.uuid)
        assertNotNull(repo.getNote(hidden.uuid)?.archivedAt)
    }

    @Test
    fun reorderedBlocksPersistAndOldNotesStillOpen() = runBlocking {
        val original = NoteDocument(
            listOf(
                NoteBlock.Paragraph(id = "p", text = "段落"),
                NoteBlock.Todo(id = "t", text = "待办"),
                NoteBlock.Bullet(id = "b", text = "列表"),
                NoteBlock.Quote(id = "q", text = "引用"),
                NoteBlock.Code(id = "c", text = "code"),
                NoteBlock.Table(id = "tb", rows = listOf(listOf("表头"), listOf("格子"))),
                NoteBlock.Attachment(id = "at", attachmentId = "file-1", kind = AttachmentKind.IMAGE),
            ),
        )
        val note = repo.createNote(document = original)
        val moved = original.copy(blocks = BlockOrder.move(original.blocks, "at", -1))
        repo.saveNote(note.uuid, moved, note.notebookUuid, note.paperId)
        val saved = repo.decodeDocument(repo.getNote(note.uuid)!!)
        assertEquals(listOf("p", "t", "b", "q", "c", "at", "tb"), saved.blocks.map { it.id })
        val markdown = MarkdownCodec.exportDocument(saved)
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        val imageIndex = imported.blocks.indexOfFirst { it.plainText() == "[图片]" }
        val tableIndex = imported.blocks.indexOfFirst { it is NoteBlock.Table }
        assertTrue(imageIndex >= 0 && tableIndex > imageIndex)
        val legacy = repo.createNote(document = NoteDocument.parse("""{"blocks":[{"type":"paragraph","id":"old","text":"旧笔记"}]}"""))
        assertEquals("旧笔记", repo.decodeDocument(repo.getNote(legacy.uuid)!!).plainText())
    }

    @Test
    fun keepScreenOnWhileWritingDefaultsOffAndStaysOnThisDevice() = runBlocking {
        assertFalse(settings.current().keepScreenOnWhileWriting)
        settings.setKeepScreenOnWhileWriting(true)
        assertTrue(settings.current().keepScreenOnWhileWriting)
        settings.setKeepScreenOnWhileWriting(false)
        assertFalse(settings.current().keepScreenOnWhileWriting)
    }
}
