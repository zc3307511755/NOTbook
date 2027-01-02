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
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateExportItem
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminderSort
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version168StorageTest {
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
            settings.setUpcomingReminderSort(UpcomingReminderSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setUpcomingReminderSort(UpcomingReminderSort.DEFAULT)
        }
    }

    @Test
    fun templateImportAddsUserTemplatesWithoutChangingExisting() = runBlocking {
        repo.seedTemplatesIfNeeded()
        val builtIn = repo.allTemplates().first { it.builtIn }
        val custom = repo.createTemplate(
            "原来的模板",
            NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的正文"))),
        )
        val before = repo.allTemplates()
        val markdown = TemplateExport.markdown(
            repo.allTemplates().map { item ->
                TemplateExportItem(
                    name = item.name,
                    body = MarkdownCodec.exportDocument(NoteDocument.parse(item.bodyJson)),
                    builtIn = item.builtIn,
                )
            } + TemplateExportItem("新的旅行", "带上水杯", builtIn = true),
        )
        val parsed = TemplateImport.parse(markdown)
        assertTrue(parsed.items.any { it.name == "新的旅行" && it.markedBuiltIn })
        val imported = repo.importTemplates(parsed.items.filter { it.name == "新的旅行" })
        assertEquals(1, imported)
        val after = repo.allTemplates()
        assertEquals(before.size + 1, after.size)
        assertEquals(builtIn.name, repo.getTemplate(builtIn.uuid)!!.name)
        assertEquals(builtIn.bodyJson, repo.getTemplate(builtIn.uuid)!!.bodyJson)
        assertTrue(repo.getTemplate(builtIn.uuid)!!.builtIn)
        assertEquals("原来的模板", repo.getTemplate(custom.uuid)!!.name)
        assertEquals(custom.bodyJson, repo.getTemplate(custom.uuid)!!.bodyJson)
        val created = after.first { it.uuid != builtIn.uuid && it.uuid != custom.uuid && before.none { old -> old.uuid == it.uuid } }
        assertEquals("新的旅行", created.name)
        assertFalse(created.builtIn)
        assertTrue(NoteDocument.parse(created.bodyJson).plainText().contains("带上水杯"))
        assertNotEquals(builtIn.uuid, created.uuid)

        val empty = TemplateImport.parse("没有模板")
        assertTrue(empty.items.isEmpty())
        assertEquals(after.size, repo.allTemplates().size)
        assertTrue(TemplateImport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(TemplateImport.LOCAL_ONLY.contains("上传到云"))

        val searched = TemplateNameSearch.filter(repo.allTemplates(), "原来") { it.name }
        assertEquals(listOf(custom.uuid), searched.map { it.uuid })
        val copy = repo.duplicateTemplate(custom.uuid)
        assertEquals("原来的模板 副本", copy.name)
        assertEquals(TemplateDuplicate.ACTION, "复制模板")
        repo.renameTemplate(copy.uuid, "改过的副本")
        assertEquals("改过的副本", repo.getTemplate(copy.uuid)!!.name)
        val note = repo.createNote(templateUuid = custom.uuid)
        assertTrue(repo.decodeDocument(note).plainText().contains("原来的正文"))
    }

    @Test
    fun upcomingReminderSortRemembersChoiceAndKeepsHiddenTitlesStable() = runBlocking {
        assertEquals(UpcomingReminderSort.DEFAULT, settings.current().upcomingReminderSort)
        settings.setUpcomingReminderSort(UpcomingReminderSort.TITLE)
        assertEquals(UpcomingReminderSort.TITLE, settings.current().upcomingReminderSort)
        settings.setUpcomingReminderSort("nope")
        assertEquals(UpcomingReminderSort.DEFAULT, settings.current().upcomingReminderSort)
        settings.setUpcomingReminderSort(UpcomingReminderSort.TITLE)

        val now = System.currentTimeMillis()
        val zebra = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Zebra 购物"))))
        val apple = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "apple 日记"))))
        repo.upsertReminder(
            ReminderEntity(
                uuid = "r-zebra",
                noteUuid = zebra.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 3_600_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 11,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            ReminderEntity(
                uuid = "r-apple",
                noteUuid = apple.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 1_800_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 12,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            ReminderEntity(
                uuid = "daily",
                noteUuid = null,
                type = ReminderTypes.DAILY_WRITE,
                eventAt = now + 900_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.DAILY,
                enabled = true,
                requestCode = 13,
                updatedAt = now,
            ),
        )
        val lockedBook = repo.createNotebook("私密本")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.upsertReminder(
            ReminderEntity(
                uuid = "r-secret",
                noteUuid = secret.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 2_400_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 14,
                updatedAt = now,
            ),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val listed = repo.upcomingReminders(now)
        assertTrue(listed.any { it.kind == UpcomingReminderKind.DAILY })
        val hidden = listed.first { it.id == "r-secret" }
        assertEquals(UpcomingReminders.GENERIC_NOTE, hidden.title)
        assertTrue(hidden.titleHidden)
        assertFalse(hidden.canOpen)
        assertFalse(listed.any { it.title.contains("秘密") })

        val byTime = UpcomingReminderSort.arrange(listed, UpcomingReminderSort.TIME)
        assertEquals(listed.sortedBy { it.fireAt }.map { it.id }, byTime.map { it.id })
        val byTitle = UpcomingReminderSort.arrange(listed, UpcomingReminderSort.TITLE)
        assertTrue(byTitle.any { it.kind == UpcomingReminderKind.DAILY })
        assertEquals("r-secret", byTitle.last { it.titleHidden }.id)
        assertTrue(byTitle.takeWhile { !it.titleHidden }.none { it.title.contains("秘密") })
        val visibleTitles = byTitle.filter { !it.titleHidden }.map { it.title }
        assertTrue(visibleTitles.indexOfFirst { it.contains("apple", ignoreCase = true) } < visibleTitles.indexOfFirst { it.contains("Zebra", ignoreCase = true) })
        assertEquals(byTitle.filter { !it.titleHidden } + byTitle.filter { it.titleHidden }, byTitle)

        val searched = UpcomingReminderSearch.filter(listed, "日记")
        assertEquals(listOf("r-apple"), UpcomingReminderSort.arrange(searched, UpcomingReminderSort.TITLE).map { it.id })
        assertTrue(UpcomingReminderSearch.filter(listed, "秘密").isEmpty())
        assertTrue(repo.searchUpcomingReminders("秘密", now).isEmpty())

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        val unlocked = repo.upcomingReminders(now)
        assertEquals("秘密标题", unlocked.first { it.id == "r-secret" }.title)
        assertTrue(unlocked.first { it.id == "r-secret" }.canOpen)
    }
}
