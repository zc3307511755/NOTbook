package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CalendarDayExport
import app.superbook.notes.domain.CalendarMonthExport
import app.superbook.notes.domain.CalendarMonthJump
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.SearchResultsExport
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TemplateListSortItem
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.TemplatePin
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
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
import java.io.File
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version175StorageTest {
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
            settings.setTemplateListSort(TemplateListSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setTemplateListSort(TemplateListSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @Test
    fun templatePinKeepsLocalStateAndExistingTemplateActions() = runBlocking {
        repo.seedTemplatesIfNeeded()
        val diary = repo.allTemplates().first { it.uuid == "builtin-diary" }
        val custom = repo.createTemplate(
            "周末采购",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "采购正文"))),
        )
        assertNull(diary.pinnedAt)
        repo.pinTemplate(diary.uuid, true)
        repo.pinTemplate(custom.uuid, true)
        assertNotNull(repo.getTemplate(diary.uuid)!!.pinnedAt)
        assertNotNull(repo.getTemplate(custom.uuid)!!.pinnedAt)

        val all = repo.allTemplates()
        val items = all.mapIndexed { index, item ->
            TemplateListSortItem(item.uuid, item.name, item.builtIn, index, item.pinnedAt != null)
        }
        val defaultOrder = TemplateListSort.arrange(items, TemplateListSort.SAVED)
        assertTrue(defaultOrder.takeWhile { it.pinned }.map { it.uuid }.containsAll(listOf(diary.uuid, custom.uuid)))
        assertTrue(defaultOrder.dropWhile { it.pinned }.none { it.pinned })
        val pinnedDefault = defaultOrder.filter { it.pinned }
        assertEquals(
            TemplateListSort.arrange(pinnedDefault, TemplateListSort.SAVED).map { it.uuid },
            pinnedDefault.map { it.uuid },
        )

        settings.setTemplateListSort(TemplateListSort.NAME)
        val byName = TemplateListSort.arrange(items, TemplateListSort.NAME)
        assertTrue(byName.takeWhile { it.pinned }.isNotEmpty())
        assertTrue(byName.dropWhile { it.pinned }.none { it.pinned })
        val pinnedNames = byName.filter { it.pinned }.map { it.name }
        val nameSortedPinned = TemplateListSort.arrange(byName.filter { it.pinned }, TemplateListSort.NAME).map { it.name }
        assertEquals(nameSortedPinned, pinnedNames)

        val searched = TemplateNameSearch.filter(all, "日记") { it.name }
        assertTrue(searched.any { it.uuid == diary.uuid })
        repo.renameTemplate(custom.uuid, "周末清单")
        assertEquals("周末清单", repo.getTemplate(custom.uuid)!!.name)
        assertNotNull(repo.getTemplate(custom.uuid)!!.pinnedAt)
        val copy = repo.duplicateTemplate(custom.uuid)
        assertEquals("周末清单 副本", copy.name)
        assertNull(copy.pinnedAt)
        val note = repo.createNote(templateUuid = custom.uuid)
        assertTrue(repo.decodeDocument(note).plainText().contains("采购正文"))
        assertEquals(TemplateDuplicate.ACTION, "复制模板")
        assertTrue(TemplateExport.ACTION.contains("导出"))
        assertTrue(TemplateImport.ACTION.contains("导入"))
        assertTrue(TemplatePin.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(TemplatePin.LOCKED_APP.contains("日记"))
        assertFalse(TemplateExport.LOCKED_APP.contains("日记"))

        val backup = BackupService(
            repo,
            files,
            { db.restoreTxns().upsert(it) },
            { db.restoreTxns().get(it) },
        )
        val dest = File(files.backupDir, "v175.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.pinTemplate(diary.uuid, false)
        assertNull(repo.getTemplate(diary.uuid)!!.pinnedAt)
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            emptyMap(),
            defaultChoice = ConflictChoice.OVERWRITE,
        )
        assertNull(repo.getTemplate(diary.uuid)!!.pinnedAt)
        assertNotNull(repo.getTemplate(custom.uuid)!!.pinnedAt)
        assertNotNull(repo.getNote(note.uuid))

        repo.pinTemplate(custom.uuid, false)
        assertNull(repo.getTemplate(custom.uuid)!!.pinnedAt)
        repo.deleteTemplate(copy.uuid)
        assertNull(repo.getTemplate(copy.uuid))
        assertNotNull(repo.getTemplate(custom.uuid))
    }

    @Test
    fun searchResultsExportWritesVisibleResultsAndKeepsSearchFilters() = runBlocking {
        val notebook = repo.createNotebook("生活")
        val milk = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "周末采购"), NoteBlock.Paragraph(text = "买牛奶"))),
        )
        val bread = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "面包笔记"), NoteBlock.Paragraph(text = "买面包"))),
        )
        repo.pin(milk.uuid, true)
        val lockedBook = repo.createNotebook("私密本")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密牛奶"), NoteBlock.Paragraph(text = "秘密正文"))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val queryPlan = repo.searchExportPlan("牛奶")
        assertEquals(1, queryPlan.exported)
        assertFalse(queryPlan.filteredOnly)
        val queryMarkdown = SearchResultsExport.markdown(queryPlan.items, queryPlan.query, queryPlan.filteredOnly)
        assertTrue(queryMarkdown.contains("买牛奶") || queryMarkdown.contains(repo.displayTitle(repo.getNote(milk.uuid)!!)))
        assertFalse(queryMarkdown.contains("秘密牛奶"))
        assertFalse(queryMarkdown.contains("秘密正文"))
        assertFalse(queryMarkdown.contains("买面包"))
        assertTrue(queryMarkdown.contains("不是加密备份"))

        val filtered = repo.searchExportPlan("", SearchFilters(pinnedOnly = true))
        assertTrue(filtered.filteredOnly)
        assertEquals(1, filtered.exported)
        val filteredMarkdown = SearchResultsExport.markdown(filtered.items, filtered.query, filtered.filteredOnly)
        assertTrue(filteredMarkdown.contains("筛选"))
        assertTrue(filteredMarkdown.contains("买牛奶") || filteredMarkdown.contains("周末采购"))
        assertTrue(SearchResultsExport.confirmBody(filtered.exported, "", filteredOnly = true).contains("筛选"))

        val visibleSearch = repo.search("牛奶")
        assertEquals(listOf(milk.uuid), visibleSearch.map { it.uuid })
        assertTrue(repo.search("面包").any { it.uuid == bread.uuid })
        settings.rememberRecentSearch("牛奶", emptyList())
        assertTrue(settings.current().recentSearches.contains("牛奶"))

        val empty = repo.searchExportPlan("没有这个词")
        assertEquals(0, empty.exported)
        assertEquals(SearchResultsExport.EMPTY, SearchResultsExport.resultMessage(0, 0, filteredOnly = false))
        val blank = repo.searchExportPlan("")
        assertEquals(0, blank.exported)
        assertTrue(SearchResultsExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(SearchResultsExport.LOCKED_APP.contains("秘密牛奶"))

        assertTrue(repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.searchExportPlan("牛奶")
        assertTrue(unlocked.exported >= 2)
        assertTrue(SearchResultsExport.markdown(unlocked.items, "牛奶", false).contains("秘密正文"))
        assertNotNull(repo.getNote(secret.uuid))
    }

    @Test
    fun calendarMonthExportGroupsVisibleNotesAndKeepsCalendarActions() = runBlocking {
        val zone = TimeZone.getDefault()
        val today = CalendarNotes.today(zone = zone)
        val notebook = repo.createNotebook("日记")
        val createdToday = repo.createNoteForDay(today.year, today.month, today.day, notebook.uuid)
        repo.saveNote(
            createdToday.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "当天可见标题"), NoteBlock.Paragraph(text = "当天可见正文"))),
            notebook.uuid,
            createdToday.paperId,
        )
        val otherDay = if (today.day == 1) 2 else 1
        val other = repo.createNoteForDay(today.year, today.month, otherDay, notebook.uuid)
        repo.saveNote(
            other.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "另一天标题"), NoteBlock.Paragraph(text = "另一天正文"))),
            notebook.uuid,
            other.paperId,
        )
        val lockedBook = repo.createNotebook("锁日历")
        val secret = repo.createNoteForDay(today.year, today.month, today.day, lockedBook.uuid)
        repo.saveNote(
            secret.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密当月标题"), NoteBlock.Paragraph(text = "秘密当月正文"))),
            lockedBook.uuid,
            secret.paperId,
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val createdPlan = repo.calendarMonthExportPlan(today.year, today.month, CalendarTimeMode.CREATED, zone)
        assertEquals(2, createdPlan.exported)
        assertEquals(1, createdPlan.skippedLocked)
        val createdMarkdown = CalendarMonthExport.markdown(
            createdPlan.items,
            createdPlan.year,
            createdPlan.month,
            createdPlan.mode,
        )
        assertTrue(createdMarkdown.contains("当天可见正文"))
        assertTrue(createdMarkdown.contains("另一天正文"))
        assertTrue(createdMarkdown.contains("## ${today.month}月${today.day}日"))
        assertTrue(createdMarkdown.contains("## ${today.month}月${otherDay}日"))
        assertTrue(createdMarkdown.contains("日历方式：创建时间"))
        assertFalse(createdMarkdown.contains("秘密当月标题"))
        assertFalse(createdMarkdown.contains("秘密当月正文"))
        assertTrue(createdMarkdown.contains("不是加密备份"))

        val updatedPlan = repo.calendarMonthExportPlan(today.year, today.month, CalendarTimeMode.UPDATED, zone)
        assertTrue(updatedPlan.items.any { it.body.contains("当天可见正文") })
        assertTrue(
            CalendarMonthExport.markdown(updatedPlan.items, today.year, today.month, CalendarTimeMode.UPDATED)
                .contains("日历方式：更新时间"),
        )

        val dayPlan = repo.calendarDayExportPlan(today.year, today.month, today.day, CalendarTimeMode.CREATED, zone)
        assertEquals(1, dayPlan.exported)
        assertTrue(CalendarDayExport.markdown(dayPlan.items, today.year, today.month, today.day, CalendarTimeMode.CREATED).contains("当天可见正文"))

        val jumped = CalendarMonthJump.apply(today.year.toString(), today.month.toString(), today)
        assertNotNull(jumped)
        settings.setCalendarWeekStart(CalendarWeekStart.SUNDAY)
        assertEquals(CalendarWeekStart.SUNDAY, settings.current().calendarWeekStart)
        assertEquals(CalendarNotes.TODAY, "今天")
        val created = repo.createNoteForDay(today.year, today.month, today.day, notebook.uuid)
        assertNotNull(repo.getNote(created.uuid))

        val emptyMonth = if (today.month == 1) 2 else 1
        val emptyYear = if (today.month == 1) today.year else today.year
        val empty = repo.calendarMonthExportPlan(emptyYear, emptyMonth, CalendarTimeMode.CREATED, zone)
        if (empty.exported == 0 && empty.skippedLocked == 0) {
            assertEquals(CalendarMonthExport.EMPTY, CalendarMonthExport.resultMessage(0, 0))
        }
        assertTrue(CalendarMonthExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(CalendarMonthExport.LOCKED_APP.contains("秘密当月标题"))

        assertTrue(repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.calendarMonthExportPlan(today.year, today.month, CalendarTimeMode.CREATED, zone)
        assertTrue(unlocked.exported >= 3)
        assertEquals(0, unlocked.skippedLocked)
        assertTrue(
            CalendarMonthExport.markdown(unlocked.items, today.year, today.month, CalendarTimeMode.CREATED)
                .contains("秘密当月正文"),
        )
    }
}
