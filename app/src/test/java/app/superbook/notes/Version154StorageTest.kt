package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.AllNotesMarkdownExport
import app.superbook.notes.domain.NoteMerge
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class Version154StorageTest {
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
        runBlocking { settings.clearLock() }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking { settings.clearLock() }
    }

    @Test
    fun mergeCreatesNewNoteCopiesAttachmentsAndLeavesOriginals() = runBlocking {
        val first = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第一条正文"))))
        val second = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第二条正文"))))
        val payload = "merge-bytes".encodeToByteArray()
        val attachment = repo.addAttachment(first.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", payload)
        val withAttachment = repo.decodeDocument(repo.getNote(first.uuid)!!).let { doc ->
            NoteDocument(doc.blocks + NoteBlock.Attachment(attachmentId = attachment.uuid, kind = AttachmentKind.IMAGE))
        }
        repo.saveNote(first.uuid, withAttachment, first.notebookUuid, first.paperId)
        repo.pin(first.uuid, true)
        repo.favorite(first.uuid, true)
        repo.upsertReminder(
            ReminderEntity(
                uuid = "merge-rem",
                noteUuid = first.uuid,
                type = ReminderTypes.NOTE,
                eventAt = System.currentTimeMillis() + 60_000,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 21,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        val originalPath = repo.attachmentsFor(first.uuid).single().relativePath
        val originalBytes = files.readBytes(originalPath, null)

        val merged = repo.mergeNotes(listOf(first.uuid, second.uuid))
        assertNotEquals(first.uuid, merged.uuid)
        assertNotEquals(second.uuid, merged.uuid)
        assertNull(merged.pinnedAt)
        assertNull(merged.favoritedAt)
        assertNull(repo.reminderFor(merged.uuid))
        val mergedDoc = repo.decodeDocument(merged)
        assertTrue(mergedDoc.plainText().contains("第一条正文"))
        assertTrue(mergedDoc.plainText().contains("第二条正文"))
        assertTrue(mergedDoc.blocks.any { it is NoteBlock.Paragraph && it.heading && it.text.contains("第一条") })
        val copied = repo.attachmentsFor(merged.uuid).single()
        assertNotEquals(attachment.uuid, copied.uuid)
        assertArrayEquals(payload, files.readBytes(copied.relativePath, null))
        assertEquals(copied.uuid, mergedDoc.attachmentIds().single())
        assertTrue(files.fileFor(originalPath).exists())
        assertArrayEquals(originalBytes, files.readBytes(originalPath, null))
        assertEquals("第一条正文", repo.displayTitle(repo.getNote(first.uuid)!!))
        assertNotNull(repo.getNote(first.uuid)!!.pinnedAt)
        assertNotNull(repo.reminderFor(first.uuid))
        assertTrue(repo.observeTimeline().first().any { it.uuid == first.uuid })
        assertTrue(repo.observeTimeline().first().any { it.uuid == second.uuid })
        assertTrue(repo.observeTimeline().first().any { it.uuid == merged.uuid })
    }

    @Test
    fun mergeRefusesFewerThanTwoAndLockedNotes() = runBlocking {
        val only = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "单独一条"))))
        val tooFew = runCatching { repo.mergeNotes(listOf(only.uuid)) }
        assertTrue(tooFew.isFailure)
        assertEquals(NoteMerge.NEED_TWO, tooFew.exceptionOrNull()?.message)

        val notebook = repo.createNotebook("锁住的本")
        val locked = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))),
        )
        val open = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开"))))
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.mergeNotes(listOf(open.uuid, locked.uuid)) }
        assertTrue(refused.isFailure)
        assertEquals(NoteMerge.LOCKED, refused.exceptionOrNull()?.message)
        assertTrue(refused.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertEquals(2, repo.allNotes().count { it.deletedAt == null && it.archivedAt == null && it.uuid != only.uuid })
    }

    @Test
    fun exportAllMarkdownWritesLiveNotesAndSkipsLockedArchivedTrash() = runBlocking {
        val live = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "未分类笔记"))))
        val notebook = repo.createNotebook("日记")
        val inBook = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "日记正文"))),
        )
        val archived = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "已归档笔记"))))
        repo.archive(archived.uuid)
        val trashed = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站笔记"))))
        repo.moveToTrash(trashed.uuid)
        val lockedBook = repo.createNotebook("锁本")
        val lockedNote = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定正文"))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val zip = File(files.exportDir, "all-notes-test.zip")
        val exported = writeZipWithRepo(zip)
        assertEquals(2, exported.first)
        assertEquals(1, exported.second)
        ZipFile(zip).use { zipFile ->
            val names = zipFile.entries().toList().map { it.name }
            assertTrue(names.any { it.startsWith("${AllNotesMarkdownExport.UNCATEGORIZED}/") })
            assertTrue(names.any { it.startsWith("日记/") })
            assertFalse(names.any { it.contains("已归档") || it.contains("回收站") || it.contains("锁定") })
            val uncategorized = names.first { it.startsWith("${AllNotesMarkdownExport.UNCATEGORIZED}/") }
            val text = zipFile.getInputStream(zipFile.getEntry(uncategorized)).bufferedReader().readText()
            assertTrue(text.contains("未分类笔记"))
        }
        assertEquals("未分类笔记", repo.decodeDocument(repo.getNote(live.uuid)!!).plainText())
        assertEquals("日记正文", repo.decodeDocument(repo.getNote(inBook.uuid)!!).plainText())
        assertNotNull(repo.getNote(lockedNote.uuid))
    }

    @Test
    fun unfinishedTodosDropNoteAfterLastTodoIsChecked() = runBlocking {
        val notebook = repo.createNotebook("待办本")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "周末"),
                    NoteBlock.Todo(text = "买菜", checked = false),
                    NoteBlock.Todo(text = "打扫", checked = true),
                ),
            ),
        )
        val archived = repo.createNote(
            document = NoteDocument(listOf(NoteBlock.Todo(text = "归档待办", checked = false))),
        )
        repo.archive(archived.uuid)
        val trashed = repo.createNote(
            document = NoteDocument(listOf(NoteBlock.Todo(text = "回收站待办", checked = false))),
        )
        repo.moveToTrash(trashed.uuid)
        val lockedBook = repo.createNotebook("锁待办")
        val locked = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "秘密待办", checked = false))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val listed = repo.unfinishedTodos()
        assertEquals(1, listed.size)
        assertEquals(note.uuid, listed.single().uuid)
        assertEquals("周末", listed.single().title)
        assertEquals("待办本", listed.single().notebookName)
        assertEquals(1, listed.single().unchecked)
        assertTrue(listed.none { it.title.contains("秘密") || it.uuid == locked.uuid })
        assertTrue(repo.lockedLiveNoteCount() >= 1)

        val current = repo.decodeDocument(repo.getNote(note.uuid)!!)
        val todoId = current.blocks.filterIsInstance<NoteBlock.Todo>().first { !it.checked }.id
        repo.saveNote(note.uuid, current.withToggledTodo(todoId), notebook.uuid, note.paperId)
        assertTrue(repo.unfinishedTodos().none { it.uuid == note.uuid })
    }

    private suspend fun writeZipWithRepo(target: File): Pair<Int, Int> {
        val notebooks = repo.allNotebooks().associateBy { it.uuid }
        val notes = repo.allNotes()
            .filter { it.deletedAt == null && it.archivedAt == null }
            .sortedWith(compareBy({ it.notebookUuid ?: "" }, { it.title }, { it.createdAt }))
        val usedByFolder = mutableMapOf<String, MutableSet<String>>()
        var exported = 0
        var skippedLocked = 0
        target.parentFile?.mkdirs()
        java.util.zip.ZipOutputStream(target.outputStream()).use { zip ->
            notes.forEach { note ->
                if (repo.isNoteLocked(note)) {
                    skippedLocked++
                    return@forEach
                }
                val notebook = note.notebookUuid?.let { notebooks[it] }
                if (notebook?.deletedAt != null) return@forEach
                val folder = AllNotesMarkdownExport.folderName(notebook?.name)
                val used = usedByFolder.getOrPut(folder) { mutableSetOf() }
                val title = repo.displayTitle(note)
                val fileName = AllNotesMarkdownExport.fileName(title, used)
                val doc = repo.decodeDocument(note)
                zip.putNextEntry(java.util.zip.ZipEntry(AllNotesMarkdownExport.zipPath(folder, fileName)))
                zip.write(app.superbook.notes.domain.MarkdownCodec.exportDocument(doc).encodeToByteArray())
                zip.closeEntry()
                exported++
            }
        }
        return exported to skippedLocked
    }
}
