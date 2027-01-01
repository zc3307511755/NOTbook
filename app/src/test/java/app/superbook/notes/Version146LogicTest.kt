package app.superbook.notes

import app.superbook.notes.data.db.AttachmentEntity
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.domain.AttachmentExportPlan
import app.superbook.notes.domain.CountdownWidgetMath
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.MarkdownTable
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Version146LogicTest {
    @Test
    fun tableCanAddAndRemoveRowsAndColumnsWhileKeepingCellEdits() {
        var table = NoteBlock.Table(
            rows = listOf(
                listOf("事项", "负责人"),
                listOf("核对", "林"),
            ),
        )
        table = table.withCell(1, 1, "周")
        assertEquals("周", table.rows[1][1])
        table = table.addRow().withCell(2, 0, "发出")
        table = table.addColumn().withCell(0, 2, "日期")
        assertEquals(3, table.rows.size)
        assertEquals(3, table.rows[0].size)
        assertEquals(listOf("事项", "负责人", "日期"), table.rows[0])
        assertEquals("发出", table.rows[2][0])
        table = table.removeRow(1)
        assertEquals(2, table.rows.size)
        assertEquals("发出", table.rows[1][0])
        table = table.removeColumn(2)
        assertEquals(2, table.rows[0].size)
        assertEquals(listOf("事项", "负责人"), table.rows[0])
        val kept = table.removeRow(0).removeColumn(0)
        assertEquals(1, kept.rows.size)
        assertEquals(1, kept.rows[0].size)
        val blocked = kept.removeRow(0).removeColumn(0)
        assertEquals(kept.rows, blocked.rows)
        assertTrue(MarkdownTable.EDIT_NOTICE.contains("增删行列"))
        val manyRows = (1..MarkdownTable.MAX_ROWS).fold(listOf(listOf("a"))) { rows, _ -> MarkdownTable.addRow(rows) }
        assertEquals(MarkdownTable.MAX_ROWS, manyRows.size)
        val manyCols = (1..MarkdownTable.MAX_COLUMNS).fold(listOf(listOf("a"))) { rows, _ -> MarkdownTable.addColumn(rows) }
        assertEquals(MarkdownTable.MAX_COLUMNS, manyCols.first().size)
    }

    @Test
    fun editedTableSurvivesMarkdownExportImportAndOldNotesStillOpen() {
        val edited = NoteBlock.Table(
            rows = listOf(
                listOf("项目", "数量", "备注"),
                listOf("铅笔", "2", "HB"),
                listOf("橡皮", "1", ""),
            ),
        ).withCell(1, 1, "3").addRow().withCell(3, 0, "尺子")
        val doc = NoteDocument(listOf(NoteBlock.Paragraph(text = "采购"), edited))
        val exported = MarkdownCodec.exportDocument(doc)
        assertTrue(exported.contains("| 项目 | 数量 | 备注 |"))
        assertTrue(exported.contains("| 铅笔 | 3 | HB |"))
        assertTrue(exported.contains("| 尺子 |  |  |") || exported.contains("| 尺子 |"))
        val imported = MarkdownCodec.importAsNewDocument(exported)
        val roundTrip = imported.blocks.filterIsInstance<NoteBlock.Table>().single()
        assertEquals(MarkdownTable.normalize(edited.rows), roundTrip.rows)
        val stored = NoteDocument.stringify(doc)
        val opened = NoteDocument.parse(stored)
        assertEquals(edited.rows, opened.blocks.filterIsInstance<NoteBlock.Table>().single().rows)
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        assertEquals("旧笔记", NoteDocument.parse(old).blocks.single().plainText())
        val previousTable = NoteDocument.parse(
            """{"blocks":[{"type":"table","id":"t1","rows":[["A","B"],["1","2"]]}]}""",
        )
        assertEquals(listOf("A", "B"), previousTable.blocks.filterIsInstance<NoteBlock.Table>().single().rows[0])
    }

    @Test
    fun countdownWidgetUsesChosenItemThenPinnedThenNearestUpcoming() {
        val now = day(2027, 1, 2)
        val pinnedLater = countdown("pin-later", "置顶较晚", day(2027, 1, 20), pinned = true)
        val pinnedSoon = countdown("pin-soon", "置顶较早", day(2027, 1, 5), pinned = true)
        val upcoming = countdown("soon", "未置顶更近", day(2027, 1, 3), pinned = false)
        val past = countdown("past", "已过去", day(2026, 12, 1), pinned = false)
        val items = listOf(pinnedLater, upcoming, past, pinnedSoon)
        assertEquals("soon-choice", CountdownWidgetMath.pick(items + countdown("soon-choice", "指定", day(2027, 2, 1), pinned = false), "soon-choice", now)?.uuid)
        assertEquals("pin-soon", CountdownWidgetMath.pick(items, null, now)?.uuid)
        assertEquals("pin-soon", CountdownWidgetMath.pick(items, "", now)?.uuid)
        assertEquals("pin-soon", CountdownWidgetMath.pick(items, "missing", now)?.uuid)
        val unpinned = listOf(upcoming, past)
        assertEquals("soon", CountdownWidgetMath.pick(unpinned, null, now)?.uuid)
        val onlyPastPinned = listOf(countdown("old-pin", "过去置顶", day(2026, 11, 1), pinned = true), past)
        assertEquals("old-pin", CountdownWidgetMath.pick(onlyPastPinned, null, now)?.uuid)
        assertNull(CountdownWidgetMath.pick(emptyList(), "anything", now))
        assertEquals("chosen", CountdownWidgetMath.choiceForWidget("chosen", "fallback"))
        assertEquals("fallback", CountdownWidgetMath.choiceForWidget("", "fallback"))
        assertEquals("", CountdownWidgetMath.choiceForWidget(null, null))
    }

    @Test
    fun attachmentExportKeepsOriginalBytesNoticeAndRefusesLockedNotes() {
        assertTrue(AttachmentExportPlan.PRIVACY_NOTICE.contains("不是加密备份"))
        assertTrue(AttachmentExportPlan.PRIVACY_NOTICE.contains("原始文件"))
        assertEquals(AttachmentExportPlan.LOCKED_NOTE, AttachmentExportPlan.refuseIfLocked(appLocked = true, noteLocked = false))
        assertEquals(AttachmentExportPlan.LOCKED_NOTE, AttachmentExportPlan.refuseIfLocked(appLocked = false, noteLocked = true))
        assertNull(AttachmentExportPlan.refuseIfLocked(appLocked = false, noteLocked = false))
        val used = mutableSetOf<String>()
        val image = attachment("img-12345678", "IMAGE", "note/img-12345678.jpg", "image/jpeg")
        val encrypted = attachment("sig-abcdef12", "SIGNATURE", "note/sig-abcdef12.png.sbx", "image/png")
        assertEquals("图片-img-1234.jpg", AttachmentExportPlan.originalFileName(image, used))
        assertEquals("签名-sig-abcd.png", AttachmentExportPlan.originalFileName(encrypted, used))
        val duplicate = AttachmentExportPlan.originalFileName(image, used)
        assertEquals("图片-img-1234-2.jpg", duplicate)
        assertFalse(duplicate.contains("sbx"))
    }

    private fun countdown(
        id: String,
        title: String,
        eventAt: Long,
        pinned: Boolean,
    ) = CountdownEntity(
        uuid = id,
        title = title,
        eventAt = eventAt,
        countDown = true,
        repeatYearly = false,
        backgroundPath = null,
        createdAt = 1L,
        updatedAt = 1L,
        pinned = pinned,
    )

    private fun attachment(
        id: String,
        kind: String,
        path: String,
        mime: String,
    ) = AttachmentEntity(
        uuid = id,
        noteUuid = "note",
        kind = kind,
        relativePath = path,
        mimeType = mime,
        sizeBytes = 4,
        createdAt = 1L,
        encrypted = path.endsWith(".sbx"),
    )

    private fun day(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
