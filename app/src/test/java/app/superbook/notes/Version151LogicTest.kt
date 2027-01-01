package app.superbook.notes

import app.superbook.notes.domain.BatchArchive
import app.superbook.notes.domain.BatchArchiveResult
import app.superbook.notes.domain.BlockOrder
import app.superbook.notes.domain.KeepScreenOn
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version151LogicTest {
    @Test
    fun batchArchiveCopyExplainsSkippedLockedNotesAndUndo() {
        assertEquals("归档", BatchArchive.ACTION)
        assertEquals("撤销", BatchArchive.UNDO)
        assertTrue(BatchArchive.CONFIRM_BODY.contains("不是删除"))
        assertEquals("归档 3 条笔记", BatchArchive.confirmTitle(3))
        val mixed = BatchArchive.snackbarMessage(BatchArchiveResult(listOf("a", "b"), skippedLocked = 1))
        assertTrue(mixed.contains("已归档 2 条"))
        assertTrue(mixed.contains("锁定"))
        assertTrue(mixed.contains("解锁"))
        val allLocked = BatchArchive.snackbarMessage(BatchArchiveResult(emptyList(), skippedLocked = 2))
        assertTrue(allLocked.contains("锁定"))
        assertTrue(allLocked.contains("解锁"))
        val one = BatchArchive.snackbarMessage(BatchArchiveResult(listOf("a"), skippedLocked = 0))
        assertTrue(one.contains("已归档"))
        assertTrue(one.contains("已归档里找回"))
    }

    @Test
    fun blockOrderMovesEveryVisibleBlockTypeAndKeepsEndsStill() {
        val paragraph = NoteBlock.Paragraph(id = "p", text = "段落")
        val todo = NoteBlock.Todo(id = "t", text = "待办")
        val bullet = NoteBlock.Bullet(id = "b", text = "列表")
        val quote = NoteBlock.Quote(id = "q", text = "引用")
        val code = NoteBlock.Code(id = "c", text = "code")
        val table = NoteBlock.Table(id = "tb", rows = listOf(listOf("表", "格"), listOf("a", "b")))
        val attachment = NoteBlock.Attachment(id = "at", attachmentId = "file-1", kind = AttachmentKind.IMAGE)
        val blocks = listOf(paragraph, todo, bullet, quote, code, table, attachment)

        assertEquals(listOf("t", "p", "b", "q", "c", "tb", "at"), BlockOrder.move(blocks, "t", -1).map { it.id })
        assertEquals(listOf("p", "b", "t", "q", "c", "tb", "at"), BlockOrder.move(blocks, "t", 1).map { it.id })
        assertEquals(blocks.map { it.id }, BlockOrder.move(blocks, "p", -1).map { it.id })
        assertEquals(blocks.map { it.id }, BlockOrder.move(blocks, "at", 1).map { it.id })
        assertEquals(listOf("p", "t", "b", "q", "c", "at", "tb"), BlockOrder.move(blocks, "at", -1).map { it.id })
        assertEquals(listOf("tb", "p", "t", "b", "q", "c", "at"), BlockOrder.move(blocks, "tb", -1).let { moved ->
            BlockOrder.move(moved, "tb", -1).let { again ->
                BlockOrder.move(again, "tb", -1).let { third ->
                    BlockOrder.move(third, "tb", -1).let { fourth ->
                        BlockOrder.move(fourth, "tb", -1)
                    }
                }
            }
        }.map { it.id })
        assertTrue(BlockOrder.canMoveUp(blocks, "t"))
        assertFalse(BlockOrder.canMoveUp(blocks, "p"))
        assertTrue(BlockOrder.canMoveDown(blocks, "tb"))
        assertFalse(BlockOrder.canMoveDown(blocks, "at"))
        assertEquals("上移", BlockOrder.UP)
        assertEquals("下移", BlockOrder.DOWN)
        assertTrue(BlockOrder.LOCKED.contains("解锁"))
    }

    @Test
    fun markdownExportAndImportKeepReorderedVisibleBlocks() {
        val original = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "先写这段"),
                NoteBlock.Todo(text = "再写待办", checked = false),
                NoteBlock.Bullet(text = "然后列表"),
                NoteBlock.Quote(text = "引用一句"),
                NoteBlock.Code(text = "println(1)"),
                NoteBlock.Table(rows = listOf(listOf("列1", "列2"), listOf("甲", "乙"))),
                NoteBlock.Attachment(attachmentId = "img-1", kind = AttachmentKind.IMAGE),
            ),
        )
        val moved = original.copy(blocks = BlockOrder.move(original.blocks, original.blocks.last().id, -1))
        val markdown = MarkdownCodec.exportDocument(moved)
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        val visible = imported.blocks.map { block ->
            when (block) {
                is NoteBlock.Table -> block.rows.first().joinToString("|")
                else -> block.plainText()
            }
        }
        assertEquals(listOf("先写这段", "再写待办", "然后列表", "引用一句", "println(1)", "[图片]", "列1|列2"), visible)
        val imageAt = markdown.indexOf("[图片]")
        val tableAt = markdown.indexOf("列1")
        val codeAt = markdown.indexOf("println(1)")
        assertTrue(codeAt >= 0 && imageAt > codeAt && tableAt > imageAt)
    }

    @Test
    fun keepScreenOnDefaultsOffAndIgnoresLockScreenAndLockedNotes() {
        assertFalse(KeepScreenOn.shouldKeepAwake(false, true, true, false, false, false))
        assertTrue(KeepScreenOn.shouldKeepAwake(true, true, true, false, false, false))
        assertFalse(KeepScreenOn.shouldKeepAwake(true, false, true, false, false, false))
        assertFalse(KeepScreenOn.shouldKeepAwake(true, true, true, true, false, false))
        assertFalse(KeepScreenOn.shouldKeepAwake(true, true, true, false, true, false))
        assertFalse(KeepScreenOn.shouldKeepAwake(true, true, true, false, false, true))
        assertFalse(KeepScreenOn.shouldKeepAwake(true, true, false, false, false, false))
        assertEquals("写笔记时保持屏幕常亮", KeepScreenOn.TITLE)
        assertTrue(KeepScreenOn.HINT.contains("默认关闭"))
        assertTrue(SettingsSearch.search("常亮").any { it.id == "keep-screen-on" })
        assertTrue(SettingsSearch.search("写笔记").any { it.title.contains("常亮") })
        assertTrue(SettingsSearch.search("屏幕").any { it.id == "keep-screen-on" })
    }
}
