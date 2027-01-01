package app.superbook.notes

import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.ListTextSize
import app.superbook.notes.domain.SelectedNotesMarkdownExport
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TemplateDuplicate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version158LogicTest {
    @Test
    fun selectedMarkdownExportExplainsSkipLockAndNotBackup() {
        assertEquals("导出", SelectedNotesMarkdownExport.ACTION)
        assertTrue(SelectedNotesMarkdownExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(SelectedNotesMarkdownExport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(SelectedNotesMarkdownExport.EXISTING_STAY.contains("仍然可用"))
        assertTrue(SelectedNotesMarkdownExport.ALL_LOCKED.contains("没有写出压缩包"))
        assertTrue(SelectedNotesMarkdownExport.skippedMessage(2).contains("2"))
        assertTrue(SelectedNotesMarkdownExport.confirmBody(3, 1).contains("跳过"))
        assertTrue(SelectedNotesMarkdownExport.confirmBody(3, 1).contains("不是加密备份"))
        assertEquals(SelectedNotesMarkdownExport.ALL_LOCKED, SelectedNotesMarkdownExport.resultMessage(0, 2))
        assertTrue(SelectedNotesMarkdownExport.resultMessage(2, 1).contains("不是加密备份"))
        val used = mutableSetOf<String>()
        assertEquals("计划.md", SelectedNotesMarkdownExport.fileName("计划", used))
        assertEquals("计划-2.md", SelectedNotesMarkdownExport.fileName("计划", used))
    }

    @Test
    fun listTextSizeDefaultsToStandardAndDoesNotChangeEditorSize() {
        assertEquals(ListTextSize.STANDARD, ListTextSize.normalize(null))
        assertEquals("标准", ListTextSize.label(null))
        assertEquals(18f, ListTextSize.titleSp(ListTextSize.STANDARD))
        assertEquals(17f, ListTextSize.snippetSp(ListTextSize.STANDARD))
        assertEquals(13f, ListTextSize.metaSp(ListTextSize.STANDARD))
        assertEquals(16f, ListTextSize.titleSp(ListTextSize.SMALL))
        assertEquals(21f, ListTextSize.titleSp(ListTextSize.LARGE))
        assertEquals(ListTextSize.STANDARD, ListTextSize.normalize("huge"))
        assertEquals(17f, EditorTextSize.bodySp(EditorTextSize.STANDARD))
        assertTrue(SettingsSearch.search("列表文字大小").any { it.id == "list-text-size" })
        assertTrue(SettingsSearch.search("列表字号").any { it.id == "list-text-size" })
        assertTrue(SettingsSearch.search("编辑器文字大小").any { it.id == "editor-text-size" })
    }

    @Test
    fun templateCopyNameMakesTheCopyObvious() {
        assertEquals("复制模板", TemplateDuplicate.ACTION)
        assertEquals("日记 副本", TemplateDuplicate.copyName("日记"))
        assertEquals("未命名模板 副本", TemplateDuplicate.copyName("  "))
        assertTrue(TemplateDuplicate.confirmation("日记 副本").contains("日记 副本"))
        assertTrue(TemplateDuplicate.confirmation("日记 副本").contains("原来的模板没有改动"))
        assertTrue(TemplateDuplicate.LOCAL_ONLY.contains("这台手机"))
    }
}
