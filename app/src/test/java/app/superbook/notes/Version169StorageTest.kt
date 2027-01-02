package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.RecentOpenSearch
import app.superbook.notes.domain.RecentOpenSort
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagListSortItem
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TemplateListSortItem
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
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
class Version169StorageTest {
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
            settings.clearRecentOpens()
            settings.setTagListSort(TagListSort.DEFAULT)
            settings.setTemplateListSort(TemplateListSort.DEFAULT)
            settings.setRecentOpenSort(RecentOpenSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.clearRecentOpens()
            settings.setTagListSort(TagListSort.DEFAULT)
            settings.setTemplateListSort(TemplateListSort.DEFAULT)
            settings.setRecentOpenSort(RecentOpenSort.DEFAULT)
        }
    }

    @Test
    fun tagListSortRemembersChoiceCountsVisibleNotesAndHidesLockedOnlyTags() = runBlocking {
        assertEquals(TagListSort.DEFAULT, settings.current().tagListSort)
        settings.setTagListSort(TagListSort.COUNT)
        assertEquals(TagListSort.COUNT, settings.current().tagListSort)
        settings.setTagListSort("nope")
        assertEquals(TagListSort.DEFAULT, settings.current().tagListSort)
        settings.setTagListSort(TagListSort.COUNT)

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

        val visible = repo.visibleTags()
        val counts = repo.visibleTagNoteCounts()
        assertTrue(visible.any { it.uuid == work.uuid })
        assertTrue(visible.any { it.uuid == unused.uuid })
        assertTrue(visible.none { it.name == "秘密标签" })
        assertEquals(2, counts[work.uuid])
        assertEquals(1, counts[inbox.uuid])
        assertEquals(null, counts[unused.uuid])
        val secretTag = repo.allTags().first { it.name == "秘密标签" }
        assertFalse(counts.containsKey(secretTag.uuid))
        assertTrue(visible.none { it.uuid == secretTag.uuid })

        val items = visible.map { tag ->
            TagListSortItem(tag.uuid, tag.name, counts[tag.uuid] ?: 0)
        }
        val byCount = TagListSort.arrange(items, TagListSort.COUNT)
        assertEquals(work.uuid, byCount.first().uuid)
        assertEquals(2, byCount.first().visibleCount)
        assertTrue(byCount.none { it.name == "秘密标签" })
        val byName = TagListSort.arrange(items, TagListSort.NAME)
        assertEquals(TagListSort.arrange(items, TagListSort.DEFAULT).map { it.uuid }, byName.map { it.uuid })
        assertTrue(byName.indexOfFirst { it.uuid == inbox.uuid } < byName.indexOfFirst { it.uuid == work.uuid })

        val searched = TagNameSearch.filter(visible, "会议") { it.name }
        assertEquals(listOf(work.uuid), searched.map { it.uuid })
        assertEquals(
            listOf(work.uuid),
            TagListSort.arrange(
                searched.map { TagListSortItem(it.uuid, it.name, counts[it.uuid] ?: 0) },
                TagListSort.COUNT,
            ).map { it.uuid },
        )

        repo.renameTag(work.uuid, "例会")
        repo.setTagColor(work.uuid, "blue")
        assertEquals("例会", repo.getTag(work.uuid)!!.name)
        val noteStillThere = repo.getNote(first.uuid)
        repo.deleteTag(unused.uuid)
        assertTrue(repo.visibleTags().none { it.uuid == unused.uuid })
        assertTrue(repo.getNote(first.uuid)!!.deletedAt == null)
        assertEquals(noteStillThere!!.uuid, repo.getNote(first.uuid)!!.uuid)
        assertTrue(repo.liveNotesForTag(work.uuid).any { it.uuid == first.uuid })

        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.visibleTags().any { it.name == "秘密标签" })
        assertEquals(3, repo.visibleTagNoteCounts()[work.uuid])
        assertEquals(1, repo.visibleTagNoteCounts()[repo.visibleTags().first { it.name == "秘密标签" }.uuid])
    }

    @Test
    fun templateListSortRemembersChoiceAndKeepsCreateRenameDuplicateExportImport() = runBlocking {
        assertEquals(TemplateListSort.DEFAULT, settings.current().templateListSort)
        settings.setTemplateListSort(TemplateListSort.NAME)
        assertEquals(TemplateListSort.NAME, settings.current().templateListSort)
        settings.setTemplateListSort("nope")
        assertEquals(TemplateListSort.DEFAULT, settings.current().templateListSort)
        settings.setTemplateListSort(TemplateListSort.NAME)

        repo.seedTemplatesIfNeeded()
        val customZebra = repo.createTemplate(
            "Zebra 草稿",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "斑马正文"))),
        )
        val customApple = repo.createTemplate(
            "apple 清单",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "苹果正文"))),
        )
        val all = repo.allTemplates()
        val items = all.mapIndexed { index, item ->
            TemplateListSortItem(item.uuid, item.name, item.builtIn, index)
        }
        val defaultOrder = TemplateListSort.arrange(items, TemplateListSort.SAVED)
        assertEquals(all.map { it.uuid }, defaultOrder.map { it.uuid })
        assertTrue(defaultOrder.takeWhile { it.builtIn }.isNotEmpty())
        assertTrue(defaultOrder.dropWhile { it.builtIn }.none { it.builtIn })

        val byName = TemplateListSort.arrange(items, TemplateListSort.NAME)
        val names = byName.map { it.name }
        assertTrue(names.indexOfFirst { it.contains("apple", ignoreCase = true) } < names.indexOfFirst { it.contains("Zebra", ignoreCase = true) })
        assertTrue(byName.any { it.builtIn })
        assertTrue(byName.any { !it.builtIn })

        val searched = TemplateNameSearch.filter(all, "apple") { it.name }
        assertEquals(listOf(customApple.uuid), searched.map { it.uuid })
        assertEquals(
            listOf(customApple.uuid),
            TemplateListSort.arrange(
                searched.mapIndexed { index, item -> TemplateListSortItem(item.uuid, item.name, item.builtIn, index) },
                TemplateListSort.NAME,
            ).map { it.uuid },
        )

        val copy = repo.duplicateTemplate(customZebra.uuid)
        assertEquals("Zebra 草稿 副本", copy.name)
        assertEquals(TemplateDuplicate.ACTION, "复制模板")
        repo.renameTemplate(copy.uuid, "改过的副本")
        assertEquals("改过的副本", repo.getTemplate(copy.uuid)!!.name)
        val note = repo.createNote(templateUuid = customApple.uuid)
        assertTrue(repo.decodeDocument(note).plainText().contains("苹果正文"))
        assertTrue(TemplateExport.ACTION.contains("导出"))
        assertTrue(TemplateImport.ACTION.contains("导入"))
        assertTrue(TemplateExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(TemplateExport.LOCKED_APP.contains("日记"))
        assertFalse(TemplateImport.LOCKED_APP.contains("日记"))
        assertTrue(repo.getTemplate(customZebra.uuid) != null)
    }

    @Test
    fun recentOpenSortRemembersChoiceKeepsSearchClearAndHiddenTitlesStable() = runBlocking {
        assertEquals(RecentOpenSort.DEFAULT, settings.current().recentOpenSort)
        settings.setRecentOpenSort(RecentOpenSort.TITLE)
        assertEquals(RecentOpenSort.TITLE, settings.current().recentOpenSort)
        settings.setRecentOpenSort("nope")
        assertEquals(RecentOpenSort.DEFAULT, settings.current().recentOpenSort)
        settings.setRecentOpenSort(RecentOpenSort.TITLE)

        val diary = repo.createNotebook("日记")
        val zebra = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Zebra 购物"))),
        )
        val apple = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "apple 日记"))),
        )
        settings.rememberRecentOpen(zebra.uuid, 10)

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        settings.rememberRecentOpen(secret.uuid, 20)
        settings.rememberRecentOpen(apple.uuid, 30)
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val notesById = settings.current().recentOpens.mapNotNull { repo.getNote(it.uuid) }.associateBy { it.uuid }
        val visible = RecentOpenMath.visible(settings.current().recentOpens) { uuid ->
            val note = notesById[uuid] ?: return@visible null
            val notebookId = note.notebookUuid
            val lockedNote = note.encrypted && (notebookId == null || !repo.session.isNotebookUnlocked(notebookId))
            RecentOpenCandidate(
                title = if (lockedNote) "" else repo.displayTitle(note),
                locked = lockedNote,
                deleted = note.deletedAt != null,
                archived = note.archivedAt != null,
            )
        }
        assertEquals(listOf(apple.uuid, secret.uuid, zebra.uuid), visible.map { it.uuid })
        assertEquals(RecentOpenMath.LOCKED_TITLE, visible.first { it.uuid == secret.uuid }.title)
        assertFalse(visible.any { it.title.contains("秘密") })

        val byTime = RecentOpenSort.arrange(visible, RecentOpenSort.TIME)
        assertEquals(listOf(apple.uuid, secret.uuid, zebra.uuid), byTime.map { it.uuid })
        val byTitle = RecentOpenSort.arrange(visible, RecentOpenSort.TITLE)
        assertEquals(listOf(apple.uuid, zebra.uuid, secret.uuid), byTitle.map { it.uuid })
        assertTrue(byTitle.last().locked)
        assertEquals(RecentOpenMath.LOCKED_TITLE, byTitle.last().title)

        val searched = repo.searchRecentOpens("日记")
        assertEquals(listOf(apple.uuid), searched.map { it.uuid })
        assertTrue(repo.searchRecentOpens("秘密").isEmpty())
        val searchedVisible = searched.mapNotNull { note -> visible.firstOrNull { it.uuid == note.uuid && !it.locked } }
        assertEquals(listOf(apple.uuid), RecentOpenSort.arrange(searchedVisible, RecentOpenSort.TITLE).map { it.uuid })

        settings.clearRecentOpens()
        assertTrue(settings.current().recentOpens.isEmpty())
        assertTrue(repo.getNote(apple.uuid)!!.deletedAt == null)
        assertTrue(repo.getNote(secret.uuid) != null)

        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        settings.rememberRecentOpen(secret.uuid, 40)
        val unlockedNotes = settings.current().recentOpens.mapNotNull { repo.getNote(it.uuid) }.associateBy { it.uuid }
        val unlockedVisible = RecentOpenMath.visible(settings.current().recentOpens) { uuid ->
            val note = unlockedNotes[uuid] ?: return@visible null
            val notebookId = note.notebookUuid
            val lockedNote = note.encrypted && (notebookId == null || !repo.session.isNotebookUnlocked(notebookId))
            RecentOpenCandidate(
                title = if (lockedNote) "" else repo.displayTitle(note),
                locked = lockedNote,
                deleted = note.deletedAt != null,
                archived = note.archivedAt != null,
            )
        }
        assertEquals("秘密标题", unlockedVisible.single().title)
        assertFalse(unlockedVisible.single().locked)
        assertEquals(RecentOpenSearch.CLEAR_HISTORY, "清除最近打开")
    }
}
