package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.ListTextSize
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.export.MarkdownExporter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version158StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var files: AttachmentStore
    private lateinit var context: Context
    private lateinit var session: UnlockSession

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        files = AttachmentStore(context)
        session = UnlockSession()
        repo = NotesRepository(db, files, settings, session)
        runBlocking {
            settings.clearLock()
            settings.setListTextSize(ListTextSize.STANDARD)
            settings.setEditorTextSize(EditorTextSize.STANDARD)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setListTextSize(ListTextSize.STANDARD)
            settings.setEditorTextSize(EditorTextSize.STANDARD)
        }
    }

    @Test
    fun listTextSizePersistsAndLeavesEditorTextSizeUnchanged() = runBlocking {
        assertEquals(ListTextSize.STANDARD, settings.current().listTextSize)
        settings.setEditorTextSize(EditorTextSize.LARGE)
        settings.setListTextSize(ListTextSize.SMALL)
        assertEquals(ListTextSize.SMALL, settings.current().listTextSize)
        assertEquals(EditorTextSize.LARGE, settings.current().editorTextSize)
        settings.setListTextSize(ListTextSize.LARGE)
        assertEquals(ListTextSize.LARGE, settings.current().listTextSize)
        settings.setListTextSize("nope")
        assertEquals(ListTextSize.STANDARD, settings.current().listTextSize)
        assertEquals(EditorTextSize.LARGE, settings.current().editorTextSize)
    }

    @Test
    fun selectedMarkdownExportWritesUnlockedNotesAndSkipsLocked() = runBlocking {
        val open = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开笔记"))))
        val other = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "另一条"))))
        val lockedBook = repo.createNotebook("锁本")
        val locked = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定正文"))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val zip = File(files.exportDir, "selected-notes-test.zip")
        val mixed = MarkdownExporter.writeSelectedNotesZip(repo, listOf(open.uuid, locked.uuid, other.uuid), zip)
        assertEquals(2, mixed.exported)
        assertEquals(1, mixed.skippedLocked)
        ZipFile(zip).use { zipFile ->
            val names = zipFile.entries().toList().map { it.name }
            assertEquals(2, names.size)
            assertTrue(names.all { it.endsWith(".md") && !it.contains("/") })
            val texts = names.map { zipFile.getInputStream(zipFile.getEntry(it)).bufferedReader().readText() }
            assertTrue(texts.any { it.contains("公开笔记") })
            assertTrue(texts.any { it.contains("另一条") })
            assertFalse(texts.any { it.contains("锁定正文") })
        }

        val lockedOnly = File(files.exportDir, "selected-locked-only.zip")
        lockedOnly.writeText("should-be-removed")
        val refused = MarkdownExporter.writeSelectedNotesZip(repo, listOf(locked.uuid), lockedOnly)
        assertEquals(0, refused.exported)
        assertEquals(1, refused.skippedLocked)
        assertFalse(lockedOnly.exists())
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(locked.uuid)!!))
        assertEquals("公开笔记", repo.decodeDocument(repo.getNote(open.uuid)!!).plainText())
    }

    @Test
    fun duplicateTemplateCopiesBodyAndLeavesOriginalIncludingBuiltIn() = runBlocking {
        repo.seedTemplatesIfNeeded()
        val builtIn = repo.allTemplates().first { it.builtIn }
        val builtInCopy = repo.duplicateTemplate(builtIn.uuid)
        assertNotEquals(builtIn.uuid, builtInCopy.uuid)
        assertEquals("${builtIn.name} 副本", builtInCopy.name)
        assertEquals(builtIn.bodyJson, builtInCopy.bodyJson)
        assertFalse(builtInCopy.builtIn)
        val originalBuiltIn = repo.getTemplate(builtIn.uuid)!!
        assertEquals(builtIn.name, originalBuiltIn.name)
        assertEquals(builtIn.bodyJson, originalBuiltIn.bodyJson)
        assertTrue(originalBuiltIn.builtIn)

        val custom = repo.createTemplate(
            "会议草稿",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "会议草稿"), NoteBlock.Paragraph(text = "讨论要点"))),
        )
        val customCopy = repo.duplicateTemplate(custom.uuid)
        assertEquals("会议草稿 副本", customCopy.name)
        assertEquals(custom.bodyJson, customCopy.bodyJson)
        assertEquals("会议草稿", repo.getTemplate(custom.uuid)!!.name)
        assertEquals(custom.bodyJson, repo.getTemplate(custom.uuid)!!.bodyJson)
        assertTrue(repo.decodeDocumentForTest(customCopy.bodyJson).contains("讨论要点"))
    }

    private fun NotesRepository.decodeDocumentForTest(bodyJson: String): String =
        NoteDocument.parse(bodyJson).plainText()
}
