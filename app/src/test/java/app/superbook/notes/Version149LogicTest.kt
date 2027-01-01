package app.superbook.notes

import app.superbook.notes.domain.EditorLineSpacing
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.NoteArchive
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TrashSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version149LogicTest {
    @Test
    fun archiveLeavesLiveListsWithoutBecomingTrash() {
        assertTrue(NoteArchive.isArchived(10L))
        assertFalse(NoteArchive.isArchived(null))
        assertTrue(NoteArchive.leavesLiveLists(deletedAt = null, archivedAt = 10L))
        assertTrue(NoteArchive.leavesLiveLists(deletedAt = 10L, archivedAt = null))
        assertFalse(NoteArchive.leavesLiveLists(deletedAt = null, archivedAt = null))
        assertEquals("已锁定的笔记", NoteArchive.LOCKED_TITLE)
        assertTrue(NoteArchive.LOCKED_HINT.contains("解锁"))
        assertFalse(NoteArchive.LOCKED_TITLE.contains("秘密"))
    }

    @Test
    fun editorLineSpacingDefaultsToStandardAndWorksWithTextSize() {
        assertEquals(EditorLineSpacing.STANDARD, EditorLineSpacing.normalize(null))
        assertEquals("标准", EditorLineSpacing.label(null))
        assertEquals("紧凑", EditorLineSpacing.label(EditorLineSpacing.COMPACT))
        assertEquals("宽松", EditorLineSpacing.label(EditorLineSpacing.LOOSE))
        assertNull(EditorLineSpacing.lineHeightSp(EditorTextSize.bodySp(EditorTextSize.STANDARD), EditorLineSpacing.STANDARD))
        assertEquals(17f * 1.15f, EditorLineSpacing.lineHeightSp(17f, EditorLineSpacing.COMPACT))
        assertEquals(20f * 1.7f, EditorLineSpacing.lineHeightSp(EditorTextSize.bodySp(EditorTextSize.LARGE), EditorLineSpacing.LOOSE))
        assertEquals(EditorLineSpacing.STANDARD, EditorLineSpacing.normalize("wide"))
        assertTrue(SettingsSearch.search("行距").any { it.id == "editor-line-spacing" })
        assertTrue(SettingsSearch.search("宽松").any { it.title.contains("行距") })
        assertTrue(SettingsSearch.search("归档").any { it.id == "archive" })
        assertTrue(SettingsSearch.search("搜索回收站").any { it.id == "trash" })
        assertTrue(SettingsSearch.search("文字大小").any { it.id == "editor-text-size" })
    }

    @Test
    fun trashSearchMatchesTitleAndBodyAndEmptyCopyIsChinese() {
        assertTrue(TrashSearch.matches("季度计划", "正文", "季度"))
        assertTrue(TrashSearch.matches("标题", "可见正文", "正文"))
        assertFalse(TrashSearch.matches("标题", "正文", "没有"))
        assertTrue(TrashSearch.matches("标题", "正文", "  "))
        assertEquals("回收站里没有找到匹配的笔记", TrashSearch.EMPTY_TITLE)
        assertEquals("清除搜索", TrashSearch.CLEAR)
        assertTrue(TrashSearch.EMPTY_BODY.contains("清除"))
    }

    @Test
    fun recentOpensHideArchivedNotes() {
        val visible = RecentOpenMath.visible(
            listOf(
                app.superbook.notes.domain.RecentOpenEntry("live", 2),
                app.superbook.notes.domain.RecentOpenEntry("archived", 1),
            ),
        ) { uuid ->
            when (uuid) {
                "live" -> RecentOpenCandidate(title = "还在", locked = false, deleted = false, archived = false)
                "archived" -> RecentOpenCandidate(title = "已归档", locked = false, deleted = false, archived = true)
                else -> null
            }
        }
        assertEquals(listOf("live"), visible.map { it.uuid })
    }
}
