package app.superbook.notes

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.FileOpenIntake
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.NotePlainCopy
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.share.FileOpenImporter
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version152StorageTest {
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
    fun archivedSearchFindsOnlyArchivedVisibleNotesAndLeavesOtherSearchAlone() = runBlocking {
        val live = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还在用的季度计划"))))
        val archived = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "归档季度计划"))))
        val trashed = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站季度计划"))))
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        assertTrue(repo.search("季度").any { it.uuid == live.uuid })
        assertTrue(repo.search("季度").none { it.uuid == archived.uuid })
        assertTrue(repo.searchTrash("季度").any { it.uuid == trashed.uuid })
        assertTrue(repo.searchTrash("季度").none { it.uuid == archived.uuid })
        assertTrue(repo.searchArchived("季度").any { it.uuid == archived.uuid })
        assertTrue(repo.searchArchived("季度").none { it.uuid == live.uuid })
        assertTrue(repo.searchArchived("季度").none { it.uuid == trashed.uuid })
        assertTrue(repo.searchArchived("没有这个词").isEmpty())
        assertTrue(repo.observeArchived().first().any { it.uuid == archived.uuid })

        val secret = repo.createNotebook("锁着")
        val hidden = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁着的归档标题"))),
        )
        repo.encryptNotebook(secret.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        assertTrue(runCatching { repo.archive(hidden.uuid) }.isFailure)
        assertTrue(repo.unlockNotebook(secret.uuid, "secret-pass".toCharArray()))
        repo.archive(hidden.uuid)
        repo.session.lockNotebook(secret.uuid)
        assertTrue(repo.searchArchived("锁着的").isEmpty())
        assertTrue(repo.observeArchived().first().any { it.uuid == hidden.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(hidden.uuid)!!))
        assertTrue(repo.unlockNotebook(secret.uuid, "secret-pass".toCharArray()))
        assertTrue(repo.searchArchived("锁着的").any { it.uuid == hidden.uuid })
    }

    @Test
    fun copyFullTextUsesVisibleTitleAndBodyAndRejectsLockedNotes() = runBlocking {
        val note = repo.createNote(
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "出行清单"),
                    NoteBlock.Bullet(text = "带伞"),
                    NoteBlock.Table(rows = listOf(listOf("物品", "数量"), listOf("伞", "1"))),
                ),
            ),
        )
        val copied = repo.plainTextForCopy(note.uuid)
        assertTrue(copied.contains("出行清单"))
        assertTrue(copied.contains("• 带伞"))
        assertTrue(copied.contains("物品\t数量"))
        assertEquals(copied, NotePlainCopy.fromDocument(repo.decodeDocument(repo.getNote(note.uuid)!!)))

        val notebook = repo.createNotebook("私密")
        val locked = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "不该复制的正文"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.plainTextForCopy(locked.uuid) }
        assertTrue(refused.isFailure)
        assertEquals(NotePlainCopy.LOCKED, refused.exceptionOrNull()?.message)
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        assertTrue(repo.plainTextForCopy(locked.uuid).contains("不该复制的正文"))
    }

    @Test
    fun openingMarkdownOrTextCreatesNewNoteWithoutOverwriting() = runBlocking {
        val existing = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        val markdownFile = File(context.cacheDir, "opened-note.md").apply { writeText("# 打开标题\n\n打开正文") }
        val markdownIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(markdownFile), "text/markdown")
        }
        val fromMarkdown = importFile(markdownIntent)
        assertNotEquals(existing.uuid, fromMarkdown.uuid)
        assertEquals("原来的笔记", repo.decodeDocument(repo.getNote(existing.uuid)!!).plainText())
        val imported = repo.decodeDocument(repo.getNote(fromMarkdown.uuid)!!)
        assertEquals("打开标题", imported.titleFromFirstLine())
        assertTrue(imported.plainText().contains("打开正文"))

        val textFile = File(context.cacheDir, "opened-note.txt").apply { writeText("纯文本第一行\n第二行") }
        val textIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(textFile), "text/plain")
        }
        val fromText = importFile(textIntent)
        assertTrue(repo.decodeDocument(fromText).plainText().contains("纯文本第一行"))
        assertEquals(3, repo.allNotes().count { it.deletedAt == null })
    }

    @Test
    fun oversizedOrUnreadableOpenDoesNotLeaveBrokenNoteAndLocksAreHonored() = runBlocking {
        val before = repo.allNotes().size
        val missing = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://missing/open/note.md"), "text/markdown")
        }
        val unreadable = runCatching { importFile(missing) }
        assertTrue(unreadable.isFailure)
        assertEquals(FileOpenIntake.UNREADABLE, unreadable.exceptionOrNull()?.message)
        assertEquals(before, repo.allNotes().size)

        val huge = File(context.cacheDir, "huge-open.txt").apply {
            writeText("字".repeat(Limits.MAX_NOTE_CHARS + 20))
        }
        val hugeIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(huge), "text/plain")
        }
        val tooLong = runCatching { importFile(hugeIntent) }
        assertTrue(tooLong.isFailure)
        assertEquals(before, repo.allNotes().size)

        val pdf = File(context.cacheDir, "skip.pdf").apply { writeText("%PDF") }
        val pdfIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(pdf), "application/pdf")
        }
        val unsupported = runCatching { importFile(pdfIntent) }
        assertTrue(unsupported.isFailure)
        assertEquals(FileOpenIntake.UNSUPPORTED, unsupported.exceptionOrNull()?.message)
        assertEquals(before, repo.allNotes().size)

        val notebook = repo.createNotebook("未解锁")
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val textFile = File(context.cacheDir, "locked-target.txt").apply { writeText("不该写入锁本") }
        val lockedOpen = runCatching {
            FileOpenImporter.importFromIntent(
                context,
                repo,
                files,
                settings,
                session,
                Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.fromFile(textFile), "text/plain") },
                notebookUuid = notebook.uuid,
            )
        }
        assertTrue(lockedOpen.isFailure)
        assertTrue(lockedOpen.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertTrue(repo.notesSnapshotInNotebook(notebook.uuid).isEmpty())
    }

    @Test
    fun appLockBlocksFileOpenUntilUnlocked() = runBlocking {
        settings.saveLock("c2FsdA==", "aGFzaA==")
        session.lockApp()
        val textFile = File(context.cacheDir, "locked-open.txt").apply { writeText("锁着时不能打开") }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(textFile), "text/plain")
        }
        val refused = runCatching { importFile(intent) }
        assertTrue(refused.isFailure)
        assertEquals(FileOpenIntake.LOCKED_APP, refused.exceptionOrNull()?.message)
        assertTrue(
            repo.allNotes().none {
                runCatching { repo.decodeDocument(it).plainText() }.getOrDefault("").contains("锁着时不能打开")
            },
        )
        session.unlockApp()
        val saved = importFile(intent)
        assertTrue(repo.decodeDocument(saved).plainText().contains("锁着时不能打开"))
    }

    private suspend fun importFile(intent: Intent) = FileOpenImporter.importFromIntent(
        context,
        repo,
        files,
        settings,
        session,
        intent,
    )
}
