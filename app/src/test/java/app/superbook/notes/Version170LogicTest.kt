package app.superbook.notes

import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TagColors
import app.superbook.notes.domain.TagDuplicate
import app.superbook.notes.domain.TagExport
import app.superbook.notes.domain.TagExportItem
import app.superbook.notes.domain.TagImport
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TagNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version170LogicTest {
    @Test
    fun tagExportWritesVisibleNamesColorsAndCountsWithoutNoteBodies() {
        assertEquals("导出标签", TagExport.ACTION)
        assertTrue(TagExport.EMPTY.contains("没有写出文件"))
        assertTrue(TagExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(TagExport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(TagExport.NO_NOTE_CONTENT.contains("不包含笔记标题"))
        assertTrue(TagExport.notice().contains("不是加密备份"))
        assertTrue(SettingsSearch.search("导出标签").any { it.id == "export-tags" })
        assertNull(TagExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(TagExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(TagExport.LOCKED_APP, TagExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(TagExport.LOCKED_APP.contains("解锁"))
        assertFalse(TagExport.LOCKED_APP.contains("工作会议"))

        val markdown = TagExport.markdown(
            listOf(
                TagExportItem("工作会议", "blue", 2),
                TagExportItem("Inbox", null, 1),
            ),
        )
        assertTrue(markdown.contains("名称：工作会议"))
        assertTrue(markdown.contains("颜色：蓝"))
        assertTrue(markdown.contains("笔记数量：2"))
        assertTrue(markdown.contains("名称：Inbox"))
        assertTrue(markdown.contains("颜色：无颜色"))
        assertTrue(markdown.contains("笔记数量：1"))
        assertTrue(markdown.contains("不是加密备份"))
        assertFalse(markdown.contains("公开一"))
        assertFalse(markdown.contains("锁定笔记"))
        assertFalse(markdown.contains("秘密标签"))
        assertTrue(TagExport.confirmBody(2).contains("可见标签"))
        assertTrue(TagExport.markdown(emptyList()).contains("还没有可见标签"))
        assertEquals("蓝", TagExport.colorLabel("blue"))
        assertEquals(TagColors.NONE_LABEL, TagExport.colorLabel("not-a-color"))
    }

    @Test
    fun tagImportCreatesNewNamesSkipsExistingAndUnknownColors() {
        assertEquals("导入标签", TagImport.ACTION)
        assertTrue(TagImport.EMPTY.contains("没有可读的新标签"))
        assertTrue(TagImport.EMPTY.contains("没有改动"))
        assertTrue(TagImport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(TagImport.NEVER_CHANGE.contains("不会重命名"))
        assertTrue(TagImport.NAMES_ONLY.contains("不会把标签挂到笔记上"))
        assertTrue(TagImport.skippedMessage(2).contains("跳过了 2"))
        assertTrue(SettingsSearch.search("导入标签").any { it.id == "import-tags" })
        assertNull(TagImport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(TagImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(TagImport.LOCKED_APP, TagImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertEquals("blue", TagImport.restoreColor("蓝"))
        assertEquals("blue", TagImport.restoreColor("blue"))
        assertNull(TagImport.restoreColor("彩虹"))
        assertNull(TagImport.restoreColor("无颜色"))

        val markdown = TagExport.markdown(
            listOf(
                TagExportItem("工作会议", "blue", 2),
                TagExportItem("Inbox", null, 1),
            ),
        )
        val parsed = TagImport.parse(markdown)
        assertEquals(2, parsed.items.size)
        assertEquals(0, parsed.skipped)
        assertEquals("工作会议", parsed.items[0].name)
        assertEquals("blue", parsed.items[0].color)
        assertEquals("Inbox", parsed.items[1].name)
        assertNull(parsed.items[1].color)

        val mixed = """
            # Superbook 标签
            - 名称：旅行
              颜色：绿
              笔记数量：9
            这一行读不出来
            - 名称：
              颜色：蓝
            读书, 紫, 3
            - 名称：超长名称超长名称超长名称超长名称超长名称还要再长一点
              颜色：彩虹
        """.trimIndent()
        val mixedParsed = TagImport.parse(mixed)
        assertEquals(listOf("旅行", "读书"), mixedParsed.items.map { it.name })
        assertEquals("green", mixedParsed.items[0].color)
        assertEquals("purple", mixedParsed.items[1].color)
        assertTrue(mixedParsed.skipped >= 2)
        assertTrue(TagImport.parse("还没有可读内容").items.isEmpty())
        assertTrue(TagImport.resultMessage(2, 1, 1).contains("已导入 2"))
        assertTrue(TagImport.resultMessage(2, 1, 1).contains("跳过了 1 行"))
        assertTrue(TagImport.resultMessage(2, 1, 1).contains("已有同名"))
        assertEquals(TagImport.EMPTY, TagImport.resultMessage(0, 3, 2))
        assertTrue(TagNames.isValid("旅行"))
    }

    @Test
    fun tagDuplicateAddsCopySuffixAndKeepsSearchSortRenameAvailable() {
        assertEquals("复制标签", TagDuplicate.ACTION)
        assertEquals("工作会议 副本", TagDuplicate.copyName("工作会议"))
        assertEquals("工作会议 副本 2", TagDuplicate.uniqueCopyName("工作会议", setOf(TagNames.key("工作会议 副本"))))
        assertEquals(
            "工作会议 副本 3",
            TagDuplicate.uniqueCopyName(
                "工作会议",
                setOf(TagNames.key("工作会议 副本"), TagNames.key("工作会议 副本 2")),
            ),
        )
        val longName = "一二三四五六七八九十一二三四五六七八九十甲乙丙丁"
        assertEquals(24, longName.length)
        assertTrue(TagDuplicate.copyName(longName).length <= 24)
        assertTrue(TagDuplicate.copyName(longName).endsWith("副本") || TagDuplicate.copyName(longName).contains("副本"))
        assertTrue(TagDuplicate.confirmation("工作会议 副本").contains("原来的标签没有改动"))
        assertNull(TagDuplicate.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertEquals(TagDuplicate.LOCKED_APP, TagDuplicate.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(TagDuplicate.LOCKED_APP.contains("解锁"))
        assertFalse(TagDuplicate.LOCKED_APP.contains("秘密"))
        assertTrue(TagNameSearch.matches("工作会议", "会议"))
        assertEquals(TagListSort.NAME, TagListSort.DEFAULT)
        assertTrue(SettingsSearch.search("复制标签").any { it.id == "tags" })
        assertTrue(SettingsSearch.search("标签排序").any { it.id == "tags" })
    }
}
