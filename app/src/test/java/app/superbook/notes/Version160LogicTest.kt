package app.superbook.notes

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.domain.CompletedTodoMove
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.NotebookLiveCount
import app.superbook.notes.domain.NotebookNoteSearch
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version160LogicTest {
    @Test
    fun completedTodoMovesAfterLastUncheckedAndLeavesOtherBlocks() {
        val first = NoteBlock.Todo(id = "a", text = "买牛奶", checked = true)
        val paragraph = NoteBlock.Paragraph(id = "p", text = "中间段落")
        val second = NoteBlock.Todo(id = "b", text = "未完成", checked = false)
        val quote = NoteBlock.Quote(id = "q", text = "引用")
        val moved = CompletedTodoMove.placeAfterLastUnchecked(listOf(first, paragraph, second, quote), "a")
        assertEquals(listOf("p", "b", "a", "q"), moved.map { it.id })
        assertEquals("中间段落", (moved[0] as NoteBlock.Paragraph).text)
        assertEquals("引用", (moved[3] as NoteBlock.Quote).text)

        val alreadyPlaced = CompletedTodoMove.placeAfterLastUnchecked(listOf(second, first, paragraph), "a")
        assertEquals(listOf("b", "a", "p"), alreadyPlaced.map { it.id })

        val unchecked = first.copy(checked = false)
        assertEquals(
            listOf("a", "p", "b"),
            CompletedTodoMove.placeAfterLastUnchecked(listOf(unchecked, paragraph, second), "a").map { it.id },
        )

        val lastOpen = NoteBlock.Todo(id = "c", text = "最后一项", checked = true)
        assertEquals(
            listOf("c", "p"),
            CompletedTodoMove.placeAfterLastUnchecked(listOf(lastOpen, paragraph), "c").map { it.id },
        )

        val exported = MarkdownCodec.exportDocument(NoteDocument(moved))
        val milk = exported.indexOf("买牛奶")
        val open = exported.indexOf("未完成")
        val mid = exported.indexOf("中间段落")
        assertTrue(mid < open && open < milk)
        assertEquals(CompletedTodoMove.TITLE, "已完成待办移到后面")
        assertTrue(SettingsSearch.search("已完成待办移到后面").any { it.id == "move-completed-todos" })
        assertTrue(SettingsSearch.search("移到后面").any { it.id == "move-completed-todos" })
    }

    @Test
    fun liveNotebookCountsIgnoreTrashAndArchiveAndHideLockedTotals() {
        val diary = notebook("diary", "日记")
        val locked = notebook("locked", "秘密", encrypted = true)
        val liveDiary = note("n1", "diary")
        val archived = note("n2", "diary", archivedAt = 3)
        val trashed = note("n3", "diary", deletedAt = 4)
        val uncategorized = note("n4", null)
        val hidden = note("n5", "locked")
        val notes = listOf(liveDiary, archived, trashed, uncategorized, hidden)

        assertEquals(1, NotebookLiveCount.countForNotebook(notes, "diary"))
        assertEquals(1, NotebookLiveCount.countForNotebook(notes, "locked"))
        assertEquals(1, NotebookLiveCount.uncategorizedCount(notes))
        assertEquals("本地笔记本 · 1 条笔记", NotebookLiveCount.subtitle(diary, unlocked = true, count = 1))
        assertEquals("已加密 · 解锁后可见", NotebookLiveCount.subtitle(locked, unlocked = false, count = 1))
        assertFalse(NotebookLiveCount.subtitle(locked, unlocked = false, count = 1).contains("1 条"))
        assertEquals("已加密 · 1 条笔记", NotebookLiveCount.subtitle(locked, unlocked = true, count = 1))
        assertEquals("1 条笔记", NotebookLiveCount.uncategorizedSubtitle(1))
        assertTrue(NotebookLiveCount.revealsHiddenCount(locked, unlocked = false))
        assertFalse(NotebookLiveCount.revealsHiddenCount(locked, unlocked = true))
    }

    @Test
    fun notebookNoteSearchStaysInsideLiveNotes() {
        assertEquals("搜索这个笔记本里的笔记", NotebookNoteSearch.PLACEHOLDER)
        assertTrue(NotebookNoteSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(NotebookNoteSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", NotebookNoteSearch.CLEAR)
        assertTrue(NotebookNoteSearch.matches("购物清单", "牛奶和面包", "牛奶"))
        assertTrue(NotebookNoteSearch.matches("Work", "body", "work"))
        assertFalse(NotebookNoteSearch.matches("日记", "今天很好", "购物"))
        assertTrue(NotebookNoteSearch.isLiveInNotebook("diary", "diary", null, null))
        assertFalse(NotebookNoteSearch.isLiveInNotebook("work", "diary", null, null))
        assertFalse(NotebookNoteSearch.isLiveInNotebook("diary", "diary", 1, null))
        assertFalse(NotebookNoteSearch.isLiveInNotebook("diary", "diary", null, 2))
        assertTrue(NotebookNoteSearch.isLiveInNotebook(null, null, null, null))
        assertTrue(NotebookNoteSearch.LOCKED.contains("解锁"))
    }

    private fun notebook(
        id: String,
        name: String,
        encrypted: Boolean = false,
    ) = NotebookEntity(
        uuid = id,
        name = name,
        sortOrder = 0,
        createdAt = 1,
        updatedAt = 1,
        deletedAt = null,
        encrypted = encrypted,
        kdfSalt = null,
        wrappedDek = null,
        kdfIterations = 1,
        revision = 1,
        dirty = false,
    )

    private fun note(
        id: String,
        notebookUuid: String?,
        deletedAt: Long? = null,
        archivedAt: Long? = null,
    ) = NoteEntity(
        uuid = id,
        title = id,
        bodyJson = "{}",
        notebookUuid = notebookUuid,
        createdAt = 1,
        updatedAt = 1,
        pinnedAt = null,
        deletedAt = deletedAt,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = false,
        revision = 1,
        deviceId = "test",
        dirty = false,
        archivedAt = archivedAt,
    )
}
