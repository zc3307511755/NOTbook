package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.FavoriteSort
import app.superbook.notes.domain.FavoriteSortNote
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version161StorageTest {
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
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setFavoritesSort(FavoriteSort.DEFAULT)
        }
    }

    @Test
    fun favoriteSearchFindsOnlyLiveVisibleFavoritesAndSortChoiceIsRemembered() = runBlocking {
        assertEquals(FavoriteSort.DEFAULT, settings.current().favoritesSort)
        settings.setFavoritesSort(FavoriteSort.TITLE)
        assertEquals(FavoriteSort.TITLE, settings.current().favoritesSort)
        settings.setFavoritesSort("nope")
        assertEquals(FavoriteSort.DEFAULT, settings.current().favoritesSort)

        val diary = repo.createNotebook("日记")
        val milk = repo.createNote(
            notebookUuid = diary.uuid,
            createdAt = 10,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶"))),
        )
        val apple = repo.createNote(
            notebookUuid = diary.uuid,
            createdAt = 30,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "苹果清单"))),
        )
        val plain = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶但未收藏"))),
        )
        repo.favorite(milk.uuid, true)
        repo.favorite(apple.uuid, true)

        val archived = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已归档"))),
        )
        repo.favorite(archived.uuid, true)
        repo.archive(archived.uuid)
        val trashed = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已删除"))),
        )
        repo.favorite(trashed.uuid, true)
        repo.moveToTrash(trashed.uuid)

        val found = repo.searchFavorites("买牛奶")
        assertEquals(listOf(milk.uuid), found.map { it.uuid })
        assertTrue(repo.searchFavorites("未收藏").isEmpty())
        assertTrue(repo.searchFavorites("没有这个词").isEmpty())
        assertTrue(repo.observeFavorites().first().none { it.uuid == archived.uuid || it.uuid == trashed.uuid || it.uuid == plain.uuid })

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定正文牛奶"))),
        )
        repo.favorite(secret.uuid, true)
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        assertTrue(repo.searchFavorites("牛奶").none { it.uuid == secret.uuid })
        assertTrue(repo.observeFavorites().first().none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertEquals(listOf(secret.uuid), repo.searchFavorites("锁定正文").map { it.uuid })

        val favorites = repo.observeFavorites().first()
        val arranged = FavoriteSort.arrange(
            favorites.map {
                FavoriteSortNote(it.uuid, repo.displayTitle(it), it.createdAt, it.updatedAt, it.favoritedAt)
            },
            FavoriteSort.CREATED,
        )
        val createdOrder = arranged.map { it.uuid }
        assertTrue(createdOrder.indexOf(apple.uuid) < createdOrder.indexOf(milk.uuid))
        settings.setFavoritesSort(FavoriteSort.CREATED)
        assertEquals(FavoriteSort.CREATED, settings.current().favoritesSort)
    }

    @Test
    fun tagNotesListLiveVisibleNotesAndTemplatesFilterByName() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val live = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "带标签的日记"))),
        )
        val other = repo.createNote(
            notebookUuid = work.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "工作笔记"))),
        )
        val archived = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "已归档带标签"))),
        )
        val trashed = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "已删除带标签"))),
        )
        val tag = repo.addTagToNote(live.uuid, "会议")
        repo.addTagToNote(other.uuid, "会议")
        repo.addTagToNote(archived.uuid, "会议")
        repo.addTagToNote(trashed.uuid, "会议")
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        val listed = repo.liveNotesForTag(tag.uuid)
        assertEquals(setOf(live.uuid, other.uuid), listed.map { it.uuid }.toSet())
        assertTrue(listed.none { it.uuid == archived.uuid || it.uuid == trashed.uuid })
        assertEquals("日记", repo.getNote(live.uuid)!!.notebookUuid!!.let { id ->
            repo.notebooks().first().first { it.uuid == id }.name
        })

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定带标签"))),
        )
        repo.addTagToNote(secret.uuid, "会议")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        assertTrue(repo.liveNotesForTag(tag.uuid).none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.liveNotesForTag(tag.uuid).any { it.uuid == secret.uuid })

        repo.seedTemplatesIfNeeded()
        val custom = repo.createTemplate(
            "周末采购",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "采购正文"))),
        )
        val templates = repo.allTemplates()
        assertTrue(TemplateNameSearch.filter(templates, "周末") { it.name }.any { it.uuid == custom.uuid })
        assertTrue(TemplateNameSearch.filter(templates, "会议") { it.name }.any { it.name.contains("会议") })
        assertTrue(TemplateNameSearch.filter(templates, "没有这个模板") { it.name }.isEmpty())
        assertFalse(TemplateNameSearch.filter(templates, "周末采购") { it.name }.isEmpty())
        val weekly = templates.firstOrNull { it.name.contains("周") }
        if (weekly != null) {
            assertTrue(TemplateNameSearch.filter(templates, weekly.name.uppercase()) { it.name }.any { it.uuid == weekly.uuid })
        }
    }
}
