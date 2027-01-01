package app.superbook.notes

import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.MarkdownTable
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.TimelineSort
import app.superbook.notes.domain.TimelineSortNote
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.home.groupTimelineNotes
import app.superbook.notes.data.db.NoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version145LogicTest {
    @Test
    fun timelineSortKeepsPinnedAboveAndHonorsUpdatedCreatedAndTitle() {
        val notes = listOf(
            sortNote("pin", "zeta", createdAt = 10, updatedAt = 10, pinnedAt = 50),
            sortNote("new", "beta", createdAt = 40, updatedAt = 20, pinnedAt = null),
            sortNote("old", "alpha", createdAt = 5, updatedAt = 30, pinnedAt = null),
        )
        val byUpdated = TimelineSort.arrange(notes, TimelineSort.UPDATED).map { it.uuid }
        assertEquals(listOf("pin", "old", "new"), byUpdated)
        val byCreated = TimelineSort.arrange(notes, TimelineSort.CREATED).map { it.uuid }
        assertEquals(listOf("pin", "new", "old"), byCreated)
        val byTitle = TimelineSort.arrange(notes, TimelineSort.TITLE).map { it.uuid }
        assertEquals(listOf("pin", "old", "new"), byTitle)
        assertEquals(TimelineSort.UPDATED, TimelineSort.normalize(null))
        assertEquals("创建时间", TimelineSort.label(TimelineSort.CREATED))
        assertEquals("标题", TimelineSort.label(TimelineSort.TITLE))
        assertEquals("更新时间", TimelineSort.label("unknown"))
    }

    @Test
    fun titleSortGroupsWithoutDateHeadersAndPinnedStayFirst() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val notes = listOf(
            note("pin", title = "zeta", createdAt = 1, updatedAt = 3, pinnedAt = 9),
            note("b", title = "beta", createdAt = 2, updatedAt = 2, pinnedAt = null),
            note("a", title = "alpha", createdAt = 3, updatedAt = 1, pinnedAt = null),
        )
        val sections = groupTimelineNotes(notes, zone, TimelineSort.TITLE)
        assertEquals(listOf("置顶", "按标题"), sections.map { it.label })
        assertEquals(listOf("pin"), sections[0].notes.map { it.uuid })
        assertEquals(listOf("a", "b"), sections[1].notes.map { it.uuid })
    }

    @Test
    fun recentOpenKeepsLatestTwentyAndHidesLockedTitles() {
        var recent = emptyList<app.superbook.notes.domain.RecentOpenEntry>()
        recent = RecentOpenMath.remember(recent, "a", 1)
        recent = RecentOpenMath.remember(recent, "b", 2)
        recent = RecentOpenMath.remember(recent, "a", 3)
        assertEquals(listOf("a", "b"), recent.map { it.uuid })
        repeat(25) { index ->
            recent = RecentOpenMath.remember(recent, "n$index", 10L + index)
        }
        assertEquals(RecentOpenMath.MAX_ITEMS, recent.size)
        assertEquals("n24", recent.first().uuid)
        assertFalse(recent.any { it.uuid == "a" })
        val visible = RecentOpenMath.visible(recent.take(2)) { uuid ->
            when (uuid) {
                "n24" -> RecentOpenCandidate(title = "秘密标题", locked = true, deleted = false)
                "n23" -> RecentOpenCandidate(title = "公开笔记", locked = false, deleted = false)
                else -> null
            }
        }
        assertEquals(RecentOpenMath.LOCKED_TITLE, visible[0].title)
        assertTrue(visible[0].locked)
        assertFalse(visible[0].title.contains("秘密"))
        assertEquals("公开笔记", visible[1].title)
        val withoutDeleted = RecentOpenMath.visible(recent.take(1)) {
            RecentOpenCandidate(title = "已删", locked = false, deleted = true)
        }
        assertTrue(withoutDeleted.isEmpty())
    }

    @Test
    fun markdownTableRoundTripKeepsSimpleCellsAndOldNotesStillOpen() {
        val markdown = """
            会议安排

            | 事项 | 负责人 |
            | --- | --- |
            | 核对清单 | 林 |
            | 发出通知 | 周 |
        """.trimIndent()
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        val table = imported.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals(listOf("事项", "负责人"), table.rows[0])
        assertEquals(listOf("核对清单", "林"), table.rows[1])
        assertEquals(listOf("发出通知", "周"), table.rows[2])
        val exported = MarkdownCodec.exportDocument(imported)
        val again = MarkdownCodec.importAsNewDocument(exported)
        val roundTrip = again.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals(table.rows, roundTrip.rows)
        assertTrue(exported.contains("| 事项 | 负责人 |"))
        val stored = NoteDocument.stringify(imported)
        val opened = NoteDocument.parse(stored)
        assertTrue(opened.blocks.any { it is NoteBlock.Table })
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        assertEquals("旧笔记", NoteDocument.parse(old).blocks.single().plainText())
        assertTrue(MarkdownTable.EDIT_NOTICE.contains("格子里的文字可以改"))
        val piped = MarkdownCodec.importAsNewDocument("| 含\\|竖线 | 值 |\n| --- | --- |\n| a | b |\n")
        val pipedTable = piped.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals("含|竖线", pipedTable.rows[0][0])
    }

    private fun sortNote(
        id: String,
        title: String,
        createdAt: Long,
        updatedAt: Long,
        pinnedAt: Long?,
    ) = TimelineSortNote(id, title, createdAt, updatedAt, pinnedAt)

    private fun note(
        id: String,
        title: String,
        createdAt: Long,
        updatedAt: Long,
        pinnedAt: Long?,
    ) = NoteEntity(
        uuid = id,
        title = title,
        bodyJson = "{}",
        notebookUuid = null,
        createdAt = createdAt,
        updatedAt = updatedAt,
        pinnedAt = pinnedAt,
        deletedAt = null,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = false,
        revision = 1,
        deviceId = "test",
        dirty = false,
    )
}
