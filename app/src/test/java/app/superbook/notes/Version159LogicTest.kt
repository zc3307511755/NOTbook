package app.superbook.notes

import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.domain.DefaultNewNoteNotebook
import app.superbook.notes.domain.LastMainTab
import app.superbook.notes.domain.NotebookNameSearch
import app.superbook.notes.domain.SettingsSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version159LogicTest {
    @Test
    fun notebookNameSearchIsLocalCaseInsensitiveAndKeepsLockedNames() {
        val diary = notebook("diary", "日记本")
        val work = notebook("work", "Work Notes")
        val locked = notebook("locked", "私密日记", encrypted = true)
        val deleted = notebook("gone", "日记旧本", deletedAt = 9)
        val all = listOf(diary, work, locked, deleted)

        assertEquals("搜索笔记本名称", NotebookNameSearch.PLACEHOLDER)
        assertTrue(NotebookNameSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(NotebookNameSearch.EMPTY_BODY.contains("清除搜索"))
        assertTrue(NotebookNameSearch.EMPTY_BODY.contains("不会搜索笔记"))
        assertEquals(NotebookNameSearch.CLEAR, "清除搜索")

        assertEquals(listOf(diary, work, locked), NotebookNameSearch.filter(all, ""))
        assertEquals(listOf(diary, locked), NotebookNameSearch.filter(all, "日记"))
        assertEquals(listOf(work), NotebookNameSearch.filter(all, "work"))
        assertEquals(listOf(work), NotebookNameSearch.filter(all, "WORK"))
        assertTrue(NotebookNameSearch.filter(all, "不存在").isEmpty())
        assertFalse(NotebookNameSearch.filter(all, "日记").any { it.uuid == "gone" })
        assertTrue(NotebookNameSearch.matches("私密日记", "私密"))
        assertFalse(NotebookNameSearch.visibleOnList(deleted))
    }

    @Test
    fun defaultNewNoteFallsBackWhenDeletedAndAsksWhenLocked() {
        val open = notebook("open", "日记")
        val locked = notebook("locked", "秘密", encrypted = true)
        val deleted = notebook("gone", "旧本", deletedAt = 3)

        assertEquals(DefaultNewNoteNotebook.TITLE, "新建笔记默认笔记本")
        assertEquals(
            DefaultNewNoteNotebook.Destination.Uncategorized,
            DefaultNewNoteNotebook.resolve("", listOf(open), emptySet()),
        )
        assertEquals(
            DefaultNewNoteNotebook.Destination.Ready("open"),
            DefaultNewNoteNotebook.resolve("open", listOf(open, locked), emptySet()),
        )
        assertEquals(
            DefaultNewNoteNotebook.Destination.Uncategorized,
            DefaultNewNoteNotebook.resolve("gone", listOf(open, deleted), emptySet()),
        )
        assertEquals(
            DefaultNewNoteNotebook.Destination.Uncategorized,
            DefaultNewNoteNotebook.resolve("missing", listOf(open), emptySet()),
        )
        val needsUnlock = DefaultNewNoteNotebook.resolve("locked", listOf(open, locked), emptySet())
        assertTrue(needsUnlock is DefaultNewNoteNotebook.Destination.NeedsUnlock)
        assertEquals("locked", (needsUnlock as DefaultNewNoteNotebook.Destination.NeedsUnlock).uuid)
        assertEquals(
            DefaultNewNoteNotebook.Destination.Ready("locked"),
            DefaultNewNoteNotebook.resolve("locked", listOf(open, locked), setOf("locked")),
        )
        assertEquals("open", DefaultNewNoteNotebook.notebookUuidOrNull(DefaultNewNoteNotebook.Destination.Ready("open")))
        assertEquals(null, DefaultNewNoteNotebook.notebookUuidOrNull(needsUnlock))
        assertTrue(DefaultNewNoteNotebook.ASK_UNLOCK_BODY.contains("解锁"))
        assertTrue(DefaultNewNoteNotebook.FALLBACK_UNCATEGORIZED.contains("未分类"))
        assertEquals("gone".let { DefaultNewNoteNotebook.selectedChoice(it, listOf(open, deleted)) }, "")
        assertTrue(SettingsSearch.search("新建笔记默认笔记本").any { it.id == "default-new-note-notebook" })
        assertTrue(SettingsSearch.search("默认笔记本").any { it.id == "default-new-note-notebook" })
        assertTrue(SettingsSearch.search("未分类").any { it.id == "default-new-note-notebook" })
    }

    @Test
    fun lastMainTabRemembersTimelineOrNotebooksOnly() {
        assertEquals(null, LastMainTab.normalize(null))
        assertEquals(null, LastMainTab.normalize(""))
        assertEquals(LastMainTab.TIMELINE, LastMainTab.normalize("timeline"))
        assertEquals(LastMainTab.NOTEBOOKS, LastMainTab.normalize("notebooks"))
        assertEquals(null, LastMainTab.normalize("countdown"))
        assertTrue(LastMainTab.shouldRemember("timeline"))
        assertTrue(LastMainTab.shouldRemember("notebooks"))
        assertFalse(LastMainTab.shouldRemember("countdown"))
        assertEquals("timeline", LastMainTab.resolve(null, listOf("timeline", "notebooks")))
        assertEquals("notebooks", LastMainTab.resolve("notebooks", listOf("timeline", "notebooks")))
        assertEquals("notebooks", LastMainTab.resolve("timeline", listOf("notebooks")))
        assertEquals("timeline", LastMainTab.resolve("countdown", listOf("timeline", "notebooks")))
        assertEquals("timeline", LastMainTab.resolve("notebooks", listOf("timeline")))
    }

    private fun notebook(
        id: String,
        name: String,
        encrypted: Boolean = false,
        deletedAt: Long? = null,
    ) = NotebookEntity(
        uuid = id,
        name = name,
        sortOrder = 0,
        createdAt = 1,
        updatedAt = 1,
        deletedAt = deletedAt,
        encrypted = encrypted,
        kdfSalt = null,
        wrappedDek = null,
        kdfIterations = 1,
        revision = 1,
        dirty = false,
    )
}
