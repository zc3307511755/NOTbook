package app.superbook.notes

import app.superbook.notes.domain.AllNotesMarkdownExport
import app.superbook.notes.domain.NoteMerge
import app.superbook.notes.domain.NoteMergeSource
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.UnfinishedTodos
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version154LogicTest {
    @Test
    fun mergeKeepsListOrderAndOriginalTitlesAsHeadings() {
        assertEquals("合并", NoteMerge.ACTION)
        assertTrue(NoteMerge.NEED_TWO.contains("两条"))
        assertTrue(NoteMerge.LOCKED.contains("解锁"))
        assertTrue(NoteMerge.PRIVACY.contains("不会上传"))
        val ordered = NoteMerge.orderedSelection(listOf("b", "a", "c"), setOf("c", "a"))
        assertEquals(listOf("a", "c"), ordered)
        val merged = NoteMerge.combine(
            listOf(
                NoteMergeSource("购物", NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶")))),
                NoteMergeSource("会议", NoteDocument(listOf(NoteBlock.Todo(text = "发纪要", checked = false)))),
            ),
        )
        assertEquals("购物", merged.blocks[0].plainText())
        assertTrue((merged.blocks[0] as NoteBlock.Paragraph).heading)
        assertEquals("买牛奶", merged.blocks[1].plainText())
        assertEquals("会议", merged.blocks[2].plainText())
        assertTrue((merged.blocks[2] as NoteBlock.Paragraph).heading)
        assertEquals("发纪要", merged.blocks[3].plainText())
        assertEquals("work", NoteMerge.sharedNotebook(listOf("work", "work")))
        assertEquals(null, NoteMerge.sharedNotebook(listOf("work", null)))
    }

    @Test
    fun exportAllMarkdownExplainsLiveNotesLockedSkipAndNotBackup() {
        assertEquals("导出全部笔记为 Markdown", AllNotesMarkdownExport.ACTION)
        assertTrue(AllNotesMarkdownExport.LIVE_ONLY.contains("未归档"))
        assertTrue(AllNotesMarkdownExport.LIVE_ONLY.contains("回收站"))
        assertTrue(AllNotesMarkdownExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(AllNotesMarkdownExport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(AllNotesMarkdownExport.EXISTING_STAY.contains("仍然可用"))
        assertEquals("未分类", AllNotesMarkdownExport.folderName(null))
        assertEquals("日记", AllNotesMarkdownExport.folderName("日记"))
        val used = mutableSetOf<String>()
        assertEquals("计划.md", AllNotesMarkdownExport.fileName("计划", used))
        assertEquals("计划-2.md", AllNotesMarkdownExport.fileName("计划", used))
        assertTrue(AllNotesMarkdownExport.skippedMessage(2).contains("2"))
        assertTrue(AllNotesMarkdownExport.resultMessage(3, 1).contains("不是加密备份"))
        assertTrue(AllNotesMarkdownExport.confirmBody(2).contains("跳过"))
        assertTrue(SettingsSearch.search("导出全部").any { it.id == "export-all-markdown" })
        assertTrue(SettingsSearch.search("Markdown").any { it.id == "export-all-markdown" })
    }

    @Test
    fun unfinishedTodosIgnoreArchivedTrashAndLockedNotes() {
        assertEquals("未完成待办", UnfinishedTodos.TITLE)
        val open = NoteDocument(listOf(NoteBlock.Todo(text = "未做", checked = false), NoteBlock.Todo(text = "已做", checked = true)))
        val done = NoteDocument(listOf(NoteBlock.Todo(text = "已做", checked = true)))
        assertEquals(1, UnfinishedTodos.uncheckedCount(open))
        assertEquals(0, UnfinishedTodos.uncheckedCount(done))
        assertTrue(UnfinishedTodos.shouldList(null, null, locked = false, unchecked = 1))
        assertFalse(UnfinishedTodos.shouldList(null, null, locked = false, unchecked = 0))
        assertFalse(UnfinishedTodos.shouldList(1L, null, locked = false, unchecked = 1))
        assertFalse(UnfinishedTodos.shouldList(null, 1L, locked = false, unchecked = 1))
        assertFalse(UnfinishedTodos.shouldList(null, null, locked = true, unchecked = 1))
        assertTrue(UnfinishedTodos.LOCKED_HINT.contains("解锁"))
        assertTrue(SettingsSearch.search("未完成待办").any { it.id == "unfinished-todos" })
        assertTrue(SettingsSearch.search("待办").any { it.id == "unfinished-todos" })
        assertEquals("还有 2 项未完成", UnfinishedTodos.uncheckedLabel(2))
    }
}
