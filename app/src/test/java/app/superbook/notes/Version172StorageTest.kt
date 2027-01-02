package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.BatchRemoveTag
import app.superbook.notes.domain.BatchUnfavorite
import app.superbook.notes.domain.FavoriteExport
import app.superbook.notes.domain.FavoriteSearch
import app.superbook.notes.domain.FavoriteSort
import app.superbook.notes.domain.TagNotesSearch
import app.superbook.notes.domain.TagNotesSort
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version172StorageTest {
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
            settings.setFavoritesSort(FavoriteSort.DEFAULT)
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setFavoritesSort(FavoriteSort.DEFAULT)
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
        }
    }

    @Test
    fun batchUnfavoriteKeepsNotesInNotebooksAndHonorsSearchSortAndLocks() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val first = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "收藏一"))),
        )
        val second = repo.createNote(
            notebookUuid = work.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "收藏二"))),
        )
        val stay = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "仍收藏"))),
        )
        repo.favorite(first.uuid, true)
        repo.favorite(second.uuid, true)
        repo.favorite(stay.uuid, true)

        val lockedNotebook = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = lockedNotebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密收藏"))),
        )
        repo.favorite(secret.uuid, true)
        repo.encryptNotebook(lockedNotebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedNotebook.uuid)
        assertTrue(repo.isNoteLocked(repo.getNote(secret.uuid)!!))
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val empty = repo.unfavoriteSelected(emptyList())
        assertEquals(0, empty.unfavoritedCount)
        assertNotNull(repo.getNote(first.uuid)?.favoritedAt)

        val visible = repo.observeFavorites().first()
        assertTrue(visible.any { it.uuid == first.uuid })
        assertTrue(visible.none { it.uuid == secret.uuid })
        val lockedIds = visible.filter { repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        val selectable = BatchUnfavorite.selectableIds(visible.map { it.uuid }, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertTrue(selectable.contains(second.uuid))
        assertFalse(selectable.contains(secret.uuid))

        val searched = repo.searchFavorites("收藏一")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setFavoritesSort(FavoriteSort.TITLE)
        assertEquals(FavoriteSort.TITLE, settings.current().favoritesSort)
        assertTrue(FavoriteSearch.PLACEHOLDER.isNotBlank())

        val batch = repo.unfavoriteSelected(listOf(first.uuid, second.uuid, secret.uuid))
        assertEquals(2, batch.unfavoritedCount)
        assertEquals(1, batch.skippedLocked)
        assertNull(repo.getNote(first.uuid)?.favoritedAt)
        assertEquals(diary.uuid, repo.getNote(first.uuid)?.notebookUuid)
        assertNull(repo.getNote(first.uuid)?.deletedAt)
        assertNull(repo.getNote(second.uuid)?.favoritedAt)
        assertEquals(work.uuid, repo.getNote(second.uuid)?.notebookUuid)
        assertNotNull(repo.getNote(secret.uuid)?.favoritedAt)
        assertNotNull(repo.getNote(stay.uuid)?.favoritedAt)
        assertTrue(repo.observeTimeline().first().any { it.uuid == first.uuid })
        assertTrue(repo.observeFavorites().first().any { it.uuid == stay.uuid })

        repo.favorite(stay.uuid, false)
        assertNull(repo.getNote(stay.uuid)?.favoritedAt)
        assertEquals(diary.uuid, repo.getNote(stay.uuid)?.notebookUuid)

        assertTrue(repo.unlockNotebook(lockedNotebook.uuid, "secret-pass".toCharArray()))
        repo.favorite(secret.uuid, false)
        assertNull(repo.getNote(secret.uuid)?.favoritedAt)
        assertEquals(lockedNotebook.uuid, repo.getNote(secret.uuid)?.notebookUuid)
    }

    @Test
    fun favoriteExportWritesVisibleTitlesAndBodiesAndSkipsLockedNotes() = runBlocking {
        val open = repo.createNotebook("公开")
        val first = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "可见收藏标题"), NoteBlock.Paragraph(text = "可见收藏正文"))),
        )
        val second = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "另一条收藏"), NoteBlock.Paragraph(text = "第二段正文"))),
        )
        val plain = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "未收藏笔记"))),
        )
        repo.favorite(first.uuid, true)
        repo.favorite(second.uuid, true)

        val locked = repo.createNotebook("锁着")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密收藏标题"), NoteBlock.Paragraph(text = "秘密收藏正文"))),
        )
        repo.favorite(secret.uuid, true)
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val plan = repo.favoriteExportPlan()
        assertEquals(2, plan.exported)
        assertEquals(1, plan.skippedLocked)
        val markdown = FavoriteExport.markdown(plan.items)
        assertTrue(markdown.contains("可见收藏标题") || markdown.contains(repo.displayTitle(repo.getNote(first.uuid)!!)))
        assertTrue(markdown.contains("可见收藏正文"))
        assertTrue(markdown.contains("第二段正文"))
        assertFalse(markdown.contains("秘密收藏标题"))
        assertFalse(markdown.contains("秘密收藏正文"))
        assertFalse(markdown.contains("未收藏笔记"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(repo.visibleFavoriteNotes().none { it.uuid == secret.uuid })
        assertTrue(repo.visibleFavoriteNotes().none { it.uuid == plain.uuid })

        repo.favorite(first.uuid, false)
        repo.favorite(second.uuid, false)
        val empty = repo.favoriteExportPlan()
        assertEquals(0, empty.exported)
        assertEquals(1, empty.skippedLocked)
        assertEquals(FavoriteExport.EMPTY, FavoriteExport.resultMessage(0, 0))
        assertTrue(FavoriteExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(FavoriteExport.LOCKED_APP.contains("秘密收藏标题"))

        assertTrue(repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.favoriteExportPlan()
        assertEquals(1, unlocked.exported)
        assertEquals(0, unlocked.skippedLocked)
        assertTrue(FavoriteExport.markdown(unlocked.items).contains("秘密收藏正文"))
    }

    @Test
    fun removeTagFromSelectedNotesKeepsNotesOtherTagsAndDeleteTagStillKeepsNotes() = runBlocking {
        val open = repo.createNotebook("公开")
        val first = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "标签笔记一"))),
        )
        val second = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "标签笔记二"))),
        )
        val stay = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "仍带标签"))),
        )
        val work = repo.addTagToNote(first.uuid, "工作")
        repo.addTagToNote(second.uuid, "工作")
        repo.addTagToNote(stay.uuid, "工作")
        val extra = repo.addTagToNote(first.uuid, "重要")
        repo.addTagToNote(second.uuid, "重要")

        val locked = repo.createNotebook("锁着")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定标签笔记"))),
        )
        repo.addTagToNote(secret.uuid, "工作")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val empty = repo.removeTagFromSelected(work.uuid, emptyList())
        assertEquals(0, empty.changedCount)
        assertTrue(repo.tagsForNote(first.uuid).any { it.uuid == work.uuid })

        val visible = repo.liveNotesForTag(work.uuid)
        assertTrue(visible.any { it.uuid == first.uuid })
        assertTrue(visible.none { it.uuid == secret.uuid })
        val lockedIds = visible.filter { repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        val selectable = BatchRemoveTag.selectableIds(visible.map { it.uuid }, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertFalse(selectable.contains(secret.uuid))

        val searched = repo.searchLiveNotesForTag(work.uuid, "标签笔记一")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setTagNotesSort(TagNotesSort.TITLE)
        assertEquals(TagNotesSort.TITLE, settings.current().tagNotesSort)
        assertTrue(TagNotesSearch.PLACEHOLDER.isNotBlank())

        val batch = repo.removeTagFromSelected(work.uuid, listOf(first.uuid, second.uuid, secret.uuid))
        assertEquals(2, batch.changedCount)
        assertEquals(1, batch.skippedLocked)
        assertEquals("工作", batch.tagName)
        assertTrue(repo.tagsForNote(first.uuid).none { it.uuid == work.uuid })
        assertTrue(repo.tagsForNote(first.uuid).any { it.uuid == extra.uuid })
        assertTrue(repo.tagsForNote(second.uuid).none { it.uuid == work.uuid })
        assertTrue(repo.tagsForNote(second.uuid).any { it.uuid == extra.uuid })
        assertNotNull(repo.getNote(first.uuid))
        assertNull(repo.getNote(first.uuid)?.deletedAt)
        assertNotNull(repo.getNote(second.uuid))
        assertTrue(repo.tagsForNote(stay.uuid).any { it.uuid == work.uuid })
        assertTrue(repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray()))
        assertTrue(repo.tagsForNote(secret.uuid).any { it.uuid == work.uuid })
        repo.session.lockNotebook(locked.uuid)

        repo.deleteTag(work.uuid)
        assertNull(repo.getTag(work.uuid))
        assertNotNull(repo.getNote(stay.uuid))
        assertNull(repo.getNote(stay.uuid)?.deletedAt)
        assertTrue(repo.tagsForNote(stay.uuid).none { it.uuid == work.uuid })
        assertTrue(repo.tagsForNote(first.uuid).any { it.uuid == extra.uuid })
        assertTrue(repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray()))
        assertNotNull(repo.getNote(secret.uuid))
        assertTrue(repo.tagsForNote(secret.uuid).none { it.uuid == work.uuid })
    }
}
