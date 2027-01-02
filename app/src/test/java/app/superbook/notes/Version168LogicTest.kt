package app.superbook.notes

import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateExportItem
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.UpcomingReminderItem
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminderSort
import app.superbook.notes.domain.UpcomingReminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version168LogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun templateExportWritesNamesBodiesAndBuiltInMarksWithoutBeingABackup() {
        assertEquals("导出模板", TemplateExport.ACTION)
        assertTrue(TemplateExport.EMPTY.contains("没有写出文件"))
        assertTrue(TemplateExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(TemplateExport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(TemplateExport.notice().contains("不是加密备份"))
        assertTrue(SettingsSearch.search("导出模板").any { it.id == "export-templates" })
        assertNull(TemplateExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(TemplateExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(TemplateExport.LOCKED_APP, TemplateExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(TemplateExport.LOCKED_APP.contains("解锁"))
        assertFalse(TemplateExport.LOCKED_APP.contains("日记"))

        val markdown = TemplateExport.markdown(
            listOf(
                TemplateExportItem("日记", "今天发生了什么", builtIn = true),
                TemplateExportItem("会议草稿", "讨论要点", builtIn = false),
            ),
        )
        assertTrue(markdown.contains("名称：日记"))
        assertTrue(markdown.contains("类型：内置模板"))
        assertTrue(markdown.contains("今天发生了什么"))
        assertTrue(markdown.contains("名称：会议草稿"))
        assertTrue(markdown.contains("类型：自定义模板"))
        assertTrue(markdown.contains("讨论要点"))
        assertTrue(markdown.contains("不是加密备份"))
        assertFalse(markdown.contains("加密备份口令"))
        assertTrue(TemplateExport.confirmBody(2).contains("内置模板"))
        assertTrue(TemplateExport.markdown(emptyList()).contains("还没有模板"))
    }

    @Test
    fun templateImportCreatesUserTemplatesAndSkipsUnreadableBlocks() {
        assertEquals("导入模板", TemplateImport.ACTION)
        assertTrue(TemplateImport.EMPTY.contains("没有可读的模板"))
        assertTrue(TemplateImport.EMPTY.contains("没有改动"))
        assertTrue(TemplateImport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(TemplateImport.NEVER_OVERWRITE.contains("不会覆盖"))
        assertTrue(TemplateImport.NEVER_OVERWRITE.contains("内置模板"))
        assertTrue(TemplateImport.skippedMessage(2).contains("跳过了 2"))
        assertTrue(SettingsSearch.search("导入模板").any { it.id == "import-templates" })
        assertNull(TemplateImport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(TemplateImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(TemplateImport.LOCKED_APP, TemplateImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))

        val markdown = TemplateExport.markdown(
            listOf(
                TemplateExportItem("日记", "今天发生了什么", builtIn = true),
                TemplateExportItem("会议草稿", "讨论要点", builtIn = false),
            ),
        )
        val parsed = TemplateImport.parse(markdown)
        assertEquals(2, parsed.items.size)
        assertEquals(0, parsed.skipped)
        assertEquals("日记", parsed.items[0].name)
        assertTrue(parsed.items[0].markedBuiltIn)
        assertTrue(parsed.items[0].body.contains("今天发生了什么"))
        assertEquals("会议草稿", parsed.items[1].name)
        assertFalse(parsed.items[1].markedBuiltIn)

        val mixed = """
            # Superbook 模板
            - 名称：旅行清单
              类型：内置模板
              正文：
            :::superbook-template
            带上水杯
            :::
            这一行读不出来
            - 名称：
              类型：自定义模板
              正文：
            :::superbook-template
            没有名称
            :::
            ## 读书卡片
            摘录一句
        """.trimIndent()
        val mixedParsed = TemplateImport.parse(mixed)
        assertEquals(listOf("旅行清单", "读书卡片"), mixedParsed.items.map { it.name })
        assertTrue(mixedParsed.items[0].markedBuiltIn)
        assertTrue(mixedParsed.items[0].body.contains("带上水杯"))
        assertTrue(mixedParsed.items[1].body.contains("摘录一句"))
        assertTrue(mixedParsed.skipped >= 2)
        assertTrue(TemplateImport.parse("还没有可读内容").items.isEmpty())
        assertTrue(TemplateImport.resultMessage(2, 1).contains("已导入 2"))
        assertTrue(TemplateImport.resultMessage(2, 1).contains("自定义模板"))
        assertEquals(TemplateImport.EMPTY, TemplateImport.resultMessage(0, 3))
        assertEquals("复制模板", TemplateDuplicate.ACTION)
        assertTrue(TemplateNameSearch.matches("日记", "日"))
    }

    @Test
    fun upcomingReminderSortKeepsTimeDefaultAndDoesNotUseHiddenTitles() {
        assertEquals(UpcomingReminderSort.TIME, UpcomingReminderSort.normalize(null))
        assertEquals(UpcomingReminderSort.TIME, UpcomingReminderSort.normalize("unknown"))
        assertEquals(UpcomingReminderSort.TITLE, UpcomingReminderSort.normalize(UpcomingReminderSort.TITLE))
        assertEquals("提醒时间", UpcomingReminderSort.label(UpcomingReminderSort.DEFAULT))
        assertEquals("标题", UpcomingReminderSort.label(UpcomingReminderSort.TITLE))
        assertTrue(SettingsSearch.search("即将到来").any { it.id == "upcoming-reminders" })
        assertTrue(SettingsSearch.search("提醒排序").any { it.id == "upcoming-reminders" })

        val zebra = UpcomingReminderItem("z", UpcomingReminderKind.NOTE, fireAt = 300, title = "Zebra 购物", titleHidden = false, noteUuid = "n-z", canOpen = true)
        val apple = UpcomingReminderItem("a", UpcomingReminderKind.NOTE, fireAt = 100, title = "apple 日记", titleHidden = false, noteUuid = "n-a", canOpen = true)
        val banana = UpcomingReminderItem("b", UpcomingReminderKind.COUNTDOWN, fireAt = 200, title = "Banana 考试", titleHidden = false, countdownUuid = "c-b", canOpen = true)
        val hiddenLater = UpcomingReminderItem("h2", UpcomingReminderKind.NOTE, fireAt = 250, title = UpcomingReminders.GENERIC_NOTE, titleHidden = true, noteUuid = "n-h2", canOpen = false)
        val hiddenSoon = UpcomingReminderItem("h1", UpcomingReminderKind.NOTE, fireAt = 150, title = UpcomingReminders.GENERIC_NOTE, titleHidden = true, noteUuid = "n-h1", canOpen = false)
        val daily = UpcomingReminderItem("daily", UpcomingReminderKind.DAILY, fireAt = 180, title = UpcomingReminders.DAILY_TITLE, titleHidden = false)
        val items = listOf(zebra, apple, banana, hiddenLater, hiddenSoon, daily)

        assertEquals(
            listOf("a", "h1", "daily", "b", "h2", "z"),
            UpcomingReminderSort.arrange(items, UpcomingReminderSort.TIME).map { it.id },
        )
        val titleSorted = UpcomingReminderSort.arrange(items, UpcomingReminderSort.TITLE)
        val visibleTitleIds = titleSorted.filter { !it.titleHidden }.map { it.id }
        assertEquals(setOf("a", "b", "z", "daily"), visibleTitleIds.toSet())
        assertTrue(visibleTitleIds.indexOf("a") < visibleTitleIds.indexOf("b"))
        assertTrue(visibleTitleIds.indexOf("b") < visibleTitleIds.indexOf("z"))
        assertEquals(listOf("h2", "h1"), titleSorted.filter { it.titleHidden }.map { it.id })
        assertTrue(titleSorted.takeLast(2).all { it.titleHidden })
        assertFalse(titleSorted.any { it.titleHidden && it.title.contains("秘密") })
        assertTrue(titleSorted.any { it.kind == UpcomingReminderKind.DAILY })
        assertEquals(titleSorted.filter { !it.titleHidden }.map { it.id } + listOf("h2", "h1"), titleSorted.map { it.id })

        val searched = UpcomingReminderSearch.filter(items, "日记", shanghai) +
            UpcomingReminderSearch.filter(items, "考试", shanghai)
        assertEquals(
            listOf("a", "b"),
            UpcomingReminderSort.arrange(searched.distinctBy { it.id }, UpcomingReminderSort.TITLE).map { it.id },
        )
        assertEquals(
            listOf("a", "b"),
            UpcomingReminderSort.arrange(searched.distinctBy { it.id }, UpcomingReminderSort.TIME).map { it.id },
        )
        assertTrue(UpcomingReminderSearch.filter(items, "秘密", shanghai).none { it.title.contains("秘密") })
        assertEquals(UpcomingReminders.LOCKED_OPEN, "请先解锁后再打开。")
        assertTrue(UpcomingReminders.GENERIC_NOTE.contains("笔记提醒"))
    }
}
