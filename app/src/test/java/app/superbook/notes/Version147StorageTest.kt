package app.superbook.notes

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.IncomingShare
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.ShareIntake
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.share.ShareImporter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version147StorageTest {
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
    fun duplicateCopiesContentTagsPaperAndAttachmentsWithoutPinFavoriteOrReminder() = runBlocking {
        val source = repo.createNote(
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "原标题", heading = true, bold = true),
                    NoteBlock.Table(rows = listOf(listOf("A", "B"), listOf("1", "2"))),
                ),
            ),
            paperId = "mist",
        )
        val payload = "copy-bytes".encodeToByteArray()
        val attachment = repo.addAttachment(source.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", payload)
        val withAttachment = repo.decodeDocument(repo.getNote(source.uuid)!!).let { doc ->
            NoteDocument(doc.blocks + NoteBlock.Attachment(attachmentId = attachment.uuid, kind = AttachmentKind.IMAGE))
        }
        repo.saveNote(source.uuid, withAttachment, null, "mist")
        repo.setNoteBackground(source.uuid, byteArrayOf(1, 2, 3, 4, 5))
        val tag = repo.createTag("工作")
        repo.setNoteTags(source.uuid, listOf(tag.uuid))
        repo.pin(source.uuid, true)
        repo.favorite(source.uuid, true)
        repo.upsertReminder(
            ReminderEntity(
                uuid = "rem-1",
                noteUuid = source.uuid,
                type = ReminderTypes.NOTE,
                eventAt = System.currentTimeMillis() + 60_000,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 17,
                updatedAt = System.currentTimeMillis(),
            ),
        )

        val copy = repo.duplicateNote(source.uuid)
        assertNotEquals(source.uuid, copy.uuid)
        assertEquals("原标题 副本", repo.displayTitle(copy))
        assertEquals("mist", copy.paperId)
        assertNull(copy.pinnedAt)
        assertNull(copy.favoritedAt)
        assertNull(repo.reminderFor(copy.uuid))
        assertEquals(listOf("工作"), repo.tagsForNote(copy.uuid).map { it.name })
        val copiedDoc = repo.decodeDocument(copy)
        assertTrue((copiedDoc.blocks[0] as NoteBlock.Paragraph).heading)
        assertTrue((copiedDoc.blocks[0] as NoteBlock.Paragraph).bold)
        assertEquals(listOf("A", "B"), (copiedDoc.blocks[1] as NoteBlock.Table).rows[0])
        val copiedAtt = repo.attachmentsFor(copy.uuid).single()
        assertNotEquals(attachment.uuid, copiedAtt.uuid)
        assertArrayEquals(payload, files.readBytes(copiedAtt.relativePath, null))
        assertEquals(copiedAtt.uuid, copiedDoc.attachmentIds().single())
        assertNotNull(copy.backgroundPath)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), files.readNoteBackground(copy.backgroundPath!!, null))
        assertEquals("原标题", repo.displayTitle(repo.getNote(source.uuid)!!))
        assertNotNull(repo.getNote(source.uuid)!!.pinnedAt)
        assertNotNull(repo.reminderFor(source.uuid))
    }

    @Test
    fun lockedNoteCannotBeDuplicatedUntilUnlocked() = runBlocking {
        val notebook = repo.createNotebook("锁住的本")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.duplicateNote(note.uuid) }
        assertTrue(refused.isFailure)
        assertTrue(refused.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertEquals(1, repo.notesSnapshotInNotebook(notebook.uuid).size)
    }

    @Test
    fun sharedTextMarkdownAndImageCreateNewNotesWithoutOverwriting() = runBlocking {
        val existing = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        val textIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "分享来的文字")
            putExtra(Intent.EXTRA_SUBJECT, "分享标题")
        }
        val created = importShare(textIntent)
        assertNotEquals(existing.uuid, created.uuid)
        assertEquals("原来的笔记", repo.decodeDocument(repo.getNote(existing.uuid)!!).plainText())
        val shared = repo.decodeDocument(repo.getNote(created.uuid)!!)
        assertTrue(shared.plainText().contains("分享来的文字"))
        assertTrue(shared.plainText().contains("分享标题"))

        val markdownFile = File(context.cacheDir, "shared-note.md").apply { writeText("# 文件标题\n\n文件正文") }
        val fileIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(markdownFile))
        }
        val fromFile = importShare(fileIntent)
        val imported = repo.decodeDocument(repo.getNote(fromFile.uuid)!!)
        assertEquals("文件标题", imported.titleFromFirstLine())
        assertTrue(imported.plainText().contains("文件正文"))

        val imageFile = File(context.cacheDir, "shared.png").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        val imageIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(imageFile))
        }
        val imageNote = importShare(imageIntent)
        val imageAtt = repo.attachmentsFor(imageNote.uuid).single()
        assertArrayEquals(byteArrayOf(9, 8, 7, 6), files.readBytes(imageAtt.relativePath, null))
        assertEquals(4, repo.allNotes().count { it.deletedAt == null })
    }

    @Test
    fun oversizedOrUnreadableShareDoesNotLeaveBrokenNoteAndLockedNotebookIsRejected() = runBlocking {
        val before = repo.allNotes().size
        val missing = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://missing/share/image"))
        }
        val unreadable = runCatching { importShare(missing) }
        assertTrue(unreadable.isFailure)
        assertEquals(ShareIntake.UNREADABLE, unreadable.exceptionOrNull()?.message)
        assertEquals(before, repo.allNotes().size)

        val huge = File(context.cacheDir, "huge.txt").apply {
            writeText("字".repeat(Limits.MAX_NOTE_CHARS + 20))
        }
        val hugeIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(huge))
        }
        val tooLong = runCatching { importShare(hugeIntent) }
        assertTrue(tooLong.isFailure)
        assertEquals(before, repo.allNotes().size)

        val notebook = repo.createNotebook("未解锁")
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val lockedShare = runCatching {
            ShareImporter.importIncoming(
                context,
                repo,
                files,
                settings,
                session,
                IncomingShare(
                    action = ShareIntake.ACTION_SEND,
                    mimeType = "text/plain",
                    text = "不该写入锁本",
                ),
                notebookUuid = notebook.uuid,
            )
        }
        assertTrue(lockedShare.isFailure)
        assertTrue(lockedShare.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertTrue(repo.notesSnapshotInNotebook(notebook.uuid).isEmpty())
    }

    @Test
    fun appLockBlocksShareUntilUnlocked() = runBlocking {
        settings.saveLock("c2FsdA==", "aGFzaA==")
        session.lockApp()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "锁着时不能保存")
        }
        val refused = runCatching { importShare(intent) }
        assertTrue(refused.isFailure)
        assertEquals(ShareIntake.LOCKED_APP, refused.exceptionOrNull()?.message)
        assertTrue(
            repo.allNotes().none {
                runCatching { repo.decodeDocument(it).plainText() }.getOrDefault("").contains("锁着时不能保存")
            },
        )
        session.unlockApp()
        val saved = importShare(intent)
        assertTrue(repo.decodeDocument(saved).plainText().contains("锁着时不能保存"))
    }

    private suspend fun importShare(intent: Intent) = ShareImporter.importFromIntent(
        context,
        repo,
        files,
        settings,
        session,
        intent,
    )
}
