package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.TagDuplicate
import app.superbook.notes.domain.TagExport
import app.superbook.notes.domain.TagImport
import app.superbook.notes.domain.TagImportItem
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TagNames
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version170StorageTest {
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
            settings.setTagListSort(TagListSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setTagListSort(TagListSort.DEFAULT)
        }
    }

    @Test
    fun tagExportImportAndDuplicateStayLocalAndHideLockedOnlyTags() = runBlocking {
        val open = repo.createNotebook("日记")
        val first = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开一"))),
        )
        val second = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开二"))),
        )
        val work = repo.addTagToNote(first.uuid, "工作会议")
        repo.addTagToNote(second.uuid, "工作会议")
        repo.setTagColor(work.uuid, "blue")
        val inbox = repo.addTagToNote(first.uuid, "Inbox")
        val unused = repo.createTag("未使用")

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定笔记"))),
        )
        repo.addTagToNote(secret.uuid, "秘密标签")
        repo.addTagToNote(secret.uuid, "工作会议")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val exportItems = repo.visibleTagExportItems()
        assertTrue(exportItems.any { it.name == "工作会议" && it.color == "blue" && it.visibleCount == 2 })
        assertTrue(exportItems.any { it.name == "Inbox" && it.visibleCount == 1 })
        assertTrue(exportItems.any { it.name == "未使用" && it.visibleCount == 0 })
        assertTrue(exportItems.none { it.name == "秘密标签" })
        val markdown = TagExport.markdown(exportItems)
        assertTrue(markdown.contains("名称：工作会议"))
        assertTrue(markdown.contains("颜色：蓝"))
        assertTrue(markdown.contains("笔记数量：2"))
        assertFalse(markdown.contains("公开一"))
        assertFalse(markdown.contains("锁定笔记"))
        assertFalse(markdown.contains("秘密标签"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(repo.visibleTagExportItems().isNotEmpty())

        val parsed = TagImport.parse(
            markdown + "\n这一行读不出来\n- 名称：旅行\n  颜色：彩虹\n  笔记数量：4\n- 名称：工作会议\n  颜色：红\n",
        )
        assertTrue(parsed.items.any { it.name == "旅行" && it.color == null })
        assertTrue(parsed.skipped >= 1)
        val beforeImport = repo.allTags()
        val imported = repo.importTags(parsed.items)
        assertTrue(imported.imported >= 1)
        assertTrue(imported.skippedExisting >= 1)
        val travel = repo.allTags().first { it.name == "旅行" }
        assertNull(travel.color)
        assertTrue(repo.tagsForNote(first.uuid).none { it.uuid == travel.uuid })
        assertEquals("工作会议", repo.getTag(work.uuid)!!.name)
        assertEquals("blue", repo.getTag(work.uuid)!!.color)
        assertEquals(beforeImport.size + imported.imported, repo.allTags().size)

        val onlyExisting = repo.importTags(listOf(TagImportItem("inbox", "green")))
        assertEquals(0, onlyExisting.imported)
        assertEquals(1, onlyExisting.skippedExisting)
        assertEquals("Inbox", repo.getTag(inbox.uuid)!!.name)
        assertNull(repo.getTag(inbox.uuid)!!.color)
        assertEquals(TagImport.EMPTY, TagImport.resultMessage(onlyExisting.imported, 0, onlyExisting.skippedExisting))

        val emptyParsed = TagImport.parse("没有标签")
        assertTrue(emptyParsed.items.isEmpty())
        val tagsAfterEmpty = repo.allTags().map { it.uuid }.toSet()

        val copy = repo.duplicateTag(work.uuid)
        assertEquals("工作会议 副本", copy.name)
        assertEquals("blue", copy.color)
        assertNotEquals(work.uuid, copy.uuid)
        assertEquals("工作会议", repo.getTag(work.uuid)!!.name)
        assertEquals("blue", repo.getTag(work.uuid)!!.color)
        val workNotes = repo.allNoteTags().filter { it.tagUuid == work.uuid }.map { it.noteUuid }.toSet()
        val copyNotes = repo.allNoteTags().filter { it.tagUuid == copy.uuid }.map { it.noteUuid }.toSet()
        assertEquals(workNotes, copyNotes)
        assertTrue(copyNotes.contains(secret.uuid))
        assertTrue(repo.visibleTags().any { it.uuid == copy.uuid })
        assertEquals(2, repo.visibleTagNoteCounts()[copy.uuid])
        assertTrue(repo.decodeDocument(secret).plainText().contains("锁定笔记") || repo.getNote(secret.uuid) != null)

        val secondCopy = repo.duplicateTag(work.uuid)
        assertEquals("工作会议 副本 2", secondCopy.name)
        assertEquals(TagDuplicate.ACTION, "复制标签")

        val secretTag = repo.allTags().first { it.name == "秘密标签" }
        val hidden = runCatching { repo.duplicateTag(secretTag.uuid) }
        assertTrue(hidden.isFailure)
        assertTrue(hidden.exceptionOrNull()?.message?.contains("解锁") == true)

        repo.renameTag(inbox.uuid, "收件箱")
        repo.setTagColor(inbox.uuid, "green")
        assertEquals("收件箱", repo.getTag(inbox.uuid)!!.name)
        val searched = TagNameSearch.filter(repo.visibleTags(), "收件") { it.name }
        assertEquals(listOf(inbox.uuid), searched.map { it.uuid })
        settings.setTagListSort(TagListSort.COUNT)
        assertEquals(TagListSort.COUNT, settings.current().tagListSort)
        repo.deleteTag(unused.uuid)
        assertTrue(repo.visibleTags().none { it.uuid == unused.uuid })
        assertTrue(repo.getNote(first.uuid)!!.deletedAt == null)
        assertEquals(tagsAfterEmpty - unused.uuid + setOf(copy.uuid, secondCopy.uuid), repo.allTags().map { it.uuid }.toSet())
        assertTrue(TagExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertTrue(TagImport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(TagExport.LOCAL_ONLY.contains("上传到云"))
        assertTrue(TagNames.key("Inbox") == TagNames.key("inbox"))
    }
}
