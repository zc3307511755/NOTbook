package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.AttachmentExportPlan
import app.superbook.notes.domain.CountdownWidgetMath
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.TimelineSort
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version146StorageTest {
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
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.setTimelineSort(TimelineSort.UPDATED)
            settings.clearRecentOpens()
            settings.setCountdownWidgetDefault(null)
        }
    }

    @Test
    fun editedTableSurvivesSaveExportImportAndOldNotesStillOpen() = runBlocking {
        val table = NoteBlock.Table(rows = listOf(listOf("项目", "数量"), listOf("铅笔", "2")))
            .withCell(1, 1, "4")
            .addColumn()
            .withCell(0, 2, "备注")
            .addRow()
            .withCell(2, 0, "橡皮")
        val note = repo.createNote(document = NoteDocument(listOf(table)))
        val opened = repo.decodeDocument(repo.getNote(note.uuid)!!)
        val stored = opened.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals("4", stored.rows[1][1])
        assertEquals("备注", stored.rows[0][2])
        assertEquals("橡皮", stored.rows[2][0])
        val exported = MarkdownCodec.exportDocument(opened)
        val again = MarkdownCodec.importAsNewDocument(exported)
        assertEquals(stored.rows, again.blocks.filterIsInstance<NoteBlock.Table>().single().rows)
        val old = repo.createNote(document = NoteDocument.parse("""{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记仍可打开"}]}"""))
        assertEquals("旧笔记仍可打开", repo.decodeDocument(repo.getNote(old.uuid)!!).plainText())
        settings.setTimelineSort(TimelineSort.TITLE)
        assertEquals(TimelineSort.TITLE, settings.current().timelineSort)
        settings.rememberRecentOpen(note.uuid, 9)
        assertEquals(note.uuid, settings.current().recentOpens.first().uuid)
    }

    @Test
    fun countdownWidgetChoicePersistsAndFallsBackWhenUnset() = runBlocking {
        settings.setCountdownWidgetDefault(null)
        assertEquals(CountdownWidgetMath.AUTO, settings.current().countdownWidgetDefault)
        settings.setCountdownWidgetChoice(12, "day-a")
        settings.setCountdownWidgetDefault("day-b")
        val stored = settings.current()
        assertEquals("day-b", stored.countdownWidgetDefault)
        assertEquals("day-b", settings.countdownChoiceFor(stored, 12))
        settings.setCountdownWidgetChoice(12, "day-a")
        val mixed = settings.current()
        assertEquals("day-a", settings.countdownChoiceFor(mixed, 12))
        assertEquals("day-b", settings.countdownChoiceFor(mixed, 99))
        settings.setCountdownWidgetDefault(null)
        assertEquals(CountdownWidgetMath.AUTO, settings.countdownChoiceFor(settings.current(), 12))
    }

    @Test
    fun attachmentExportWritesOriginalBytesAndLockedNotesStayClosed() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "带附件"))))
        val payload = "original-bytes".encodeToByteArray()
        val attachment = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", payload)
        val dest = File(context.cacheDir, "attach-export-146").apply { mkdirs() }
        val used = mutableSetOf<String>()
        val name = AttachmentExportPlan.originalFileName(attachment, used)
        val original = files.readableFile(attachment.relativePath, null, "export-test").readBytes()
        File(dest, name).writeBytes(original)
        assertArrayEquals(payload, File(dest, name).readBytes())
        assertFalse(name.endsWith(".sbx"))
        assertTrue(AttachmentExportPlan.PRIVACY_NOTICE.contains("不是加密备份"))

        val notebook = repo.createNotebook("锁住的本")
        val lockedNote = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密附件"))),
        )
        repo.addAttachment(lockedNote.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "secret".encodeToByteArray())
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.requireOpenNote(lockedNote.uuid) }
        assertTrue(refused.isFailure)
        assertTrue(refused.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertEquals(
            AttachmentExportPlan.LOCKED_NOTE,
            AttachmentExportPlan.refuseIfLocked(appLocked = false, noteLocked = true),
        )
    }
}
