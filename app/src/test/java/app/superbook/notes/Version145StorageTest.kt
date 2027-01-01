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
import app.superbook.notes.domain.TimelineSort
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.MarkdownCodec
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
class Version145StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        repo = NotesRepository(db, AttachmentStore(context), settings, UnlockSession())
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.setTimelineSort(TimelineSort.UPDATED)
            settings.clearRecentOpens()
        }
    }

    @Test
    fun timelineSortChoiceIsRemembered() = runBlocking {
        settings.setTimelineSort(TimelineSort.UPDATED)
        assertEquals(TimelineSort.UPDATED, settings.current().timelineSort)
        settings.setTimelineSort(TimelineSort.CREATED)
        assertEquals(TimelineSort.CREATED, settings.current().timelineSort)
        settings.setTimelineSort(TimelineSort.TITLE)
        assertEquals(TimelineSort.TITLE, settings.current().timelineSort)
        settings.setTimelineSort("nope")
        assertEquals(TimelineSort.UPDATED, settings.current().timelineSort)
    }

    @Test
    fun recentOpenRetentionStaysOnDeviceAndHonorsLimit() = runBlocking {
        settings.clearRecentOpens()
        settings.rememberRecentOpen("one", 1)
        settings.rememberRecentOpen("two", 2)
        settings.rememberRecentOpen("one", 3)
        assertEquals(listOf("one", "two"), settings.current().recentOpens.map { it.uuid })
        repeat(25) { index ->
            settings.rememberRecentOpen("id$index", 10L + index)
        }
        assertEquals(RecentOpenMath.MAX_ITEMS, settings.current().recentOpens.size)
        assertEquals("id24", settings.current().recentOpens.first().uuid)
        settings.clearRecentOpens()
        assertTrue(settings.current().recentOpens.isEmpty())
    }

    @Test
    fun lockedNotesDoNotExposeTitlesInRecentOpen() = runBlocking {
        val notebook = repo.createNotebook("锁住的本")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "不该出现的标题"))),
        )
        settings.rememberRecentOpen(note.uuid, 1)
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val stored = repo.getNote(note.uuid)!!
        val locked = stored.encrypted && !repo.session.isNotebookUnlocked(notebook.uuid)
        val visible = RecentOpenMath.visible(settings.current().recentOpens) { uuid ->
            val current = if (uuid == stored.uuid) stored else return@visible null
            RecentOpenCandidate(
                title = if (locked) current.title else repo.displayTitle(current),
                locked = locked,
                deleted = current.deletedAt != null,
            )
        }
        assertEquals(1, visible.size)
        assertTrue(visible.single().locked)
        assertEquals(RecentOpenMath.LOCKED_TITLE, visible.single().title)
        assertFalse(visible.single().title.contains("不该出现"))
        assertFalse(repo.displayTitle(stored).contains("不该出现"))
    }

    @Test
    fun importedMarkdownTableSurvivesSaveExportAndOldNotesStillOpen() = runBlocking {
        val markdown = """
            | 项目 | 数量 |
            | --- | --- |
            | 铅笔 | 2 |
        """.trimIndent()
        val imported = repo.createNote(document = MarkdownCodec.importAsNewDocument(markdown))
        val opened = repo.decodeDocument(repo.getNote(imported.uuid)!!)
        val table = opened.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals(listOf("项目", "数量"), table.rows[0])
        assertEquals(listOf("铅笔", "2"), table.rows[1])
        val exported = MarkdownCodec.exportDocument(opened)
        val again = MarkdownCodec.importAsNewDocument(exported)
        assertEquals(table.rows, again.blocks.filterIsInstance<NoteBlock.Table>().single().rows)
        val old = repo.createNote(document = NoteDocument.parse("""{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记仍可打开"}]}"""))
        assertEquals("旧笔记仍可打开", repo.decodeDocument(repo.getNote(old.uuid)!!).plainText())
        assertTrue(repo.getNote(imported.uuid) != null)
    }
}
