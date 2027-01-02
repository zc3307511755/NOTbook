package app.superbook.notes

import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.RecentOpenSearch
import app.superbook.notes.domain.RecentOpenSort
import app.superbook.notes.domain.RecentOpenVisible
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagListSortItem
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TemplateListSortItem
import app.superbook.notes.domain.TemplateNameSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version169LogicTest {
    @Test
    fun tagListSortKeepsNameDefaultShowsCountsAndWorksWithSearch() {
        assertEquals(TagListSort.NAME, TagListSort.normalize(null))
        assertEquals(TagListSort.NAME, TagListSort.normalize("unknown"))
        assertEquals(TagListSort.COUNT, TagListSort.normalize(TagListSort.COUNT))
        assertEquals("名称", TagListSort.label(TagListSort.DEFAULT))
        assertEquals("笔记数量", TagListSort.label(TagListSort.COUNT))
        assertEquals("3 条笔记", TagListSort.countLabel(3))
        assertEquals("0 条笔记", TagListSort.countLabel(0))
        assertTrue(SettingsSearch.search("标签排序").any { it.id == "tags" })

        val inbox = TagListSortItem("t-inbox", "Inbox", 1)
        val work = TagListSortItem("t-work", "工作会议", 4)
        val zebra = TagListSortItem("t-zebra", "Zebra", 4)
        val apple = TagListSortItem("t-apple", "apple", 2)
        val unused = TagListSortItem("t-unused", "未使用", 0)
        val items = listOf(inbox, work, zebra, apple, unused)

        assertEquals(
            listOf("t-apple", "t-inbox", "t-zebra", "t-work", "t-unused"),
            TagListSort.arrange(items, TagListSort.NAME).map { it.uuid },
        )
        assertEquals(
            listOf("t-zebra", "t-work", "t-apple", "t-inbox", "t-unused"),
            TagListSort.arrange(items, TagListSort.COUNT).map { it.uuid },
        )

        val searched = TagNameSearch.filter(items, "会") { it.name }
        assertEquals(listOf("t-work"), TagListSort.arrange(searched, TagListSort.COUNT).map { it.uuid })
        assertEquals(listOf("t-work"), TagListSort.arrange(searched, TagListSort.NAME).map { it.uuid })
        assertTrue(TagNameSearch.filter(items, "没有这个标签") { it.name }.isEmpty())
    }

    @Test
    fun templateListSortKeepsDefaultOrderAndNameSortIgnoresBuiltInFirst() {
        assertEquals(TemplateListSort.SAVED, TemplateListSort.normalize(null))
        assertEquals(TemplateListSort.SAVED, TemplateListSort.normalize("unknown"))
        assertEquals(TemplateListSort.NAME, TemplateListSort.normalize(TemplateListSort.NAME))
        assertEquals("默认顺序", TemplateListSort.label(TemplateListSort.DEFAULT))
        assertEquals("名称", TemplateListSort.label(TemplateListSort.NAME))
        assertTrue(SettingsSearch.search("模板排序").any { it.id == "templates" })

        val diary = TemplateListSortItem("tpl-diary", "日记", builtIn = true, savedIndex = 0)
        val week = TemplateListSortItem("tpl-week", "周计划", builtIn = true, savedIndex = 1)
        val zebra = TemplateListSortItem("tpl-zebra", "Zebra 草稿", builtIn = false, savedIndex = 2)
        val apple = TemplateListSortItem("tpl-apple", "apple 清单", builtIn = false, savedIndex = 3)
        val items = listOf(diary, week, zebra, apple)

        assertEquals(
            listOf("tpl-diary", "tpl-week", "tpl-zebra", "tpl-apple"),
            TemplateListSort.arrange(items, TemplateListSort.SAVED).map { it.uuid },
        )
        val byName = TemplateListSort.arrange(items, TemplateListSort.NAME).map { it.uuid }
        assertEquals(listOf("tpl-apple", "tpl-zebra", "tpl-diary", "tpl-week"), byName)
        assertFalse(byName.take(2).all { it == "tpl-diary" || it == "tpl-week" })

        val searched = TemplateNameSearch.filter(items, "计划") { it.name }
        assertEquals(listOf("tpl-week"), TemplateListSort.arrange(searched, TemplateListSort.NAME).map { it.uuid })
        assertEquals(listOf("tpl-week"), TemplateListSort.arrange(searched, TemplateListSort.SAVED).map { it.uuid })
        assertTrue(TemplateNameSearch.matches("日记", "日"))
    }

    @Test
    fun recentOpenSortKeepsTimeDefaultAndDoesNotUseHiddenTitles() {
        assertEquals(RecentOpenSort.TIME, RecentOpenSort.normalize(null))
        assertEquals(RecentOpenSort.TIME, RecentOpenSort.normalize("unknown"))
        assertEquals(RecentOpenSort.TITLE, RecentOpenSort.normalize(RecentOpenSort.TITLE))
        assertEquals("打开时间", RecentOpenSort.label(RecentOpenSort.DEFAULT))
        assertEquals("标题", RecentOpenSort.label(RecentOpenSort.TITLE))

        val zebra = RecentOpenVisible("z", "Zebra 购物", locked = false, openedAt = 10)
        val apple = RecentOpenVisible("a", "apple 日记", locked = false, openedAt = 30)
        val banana = RecentOpenVisible("b", "Banana 考试", locked = false, openedAt = 20)
        val hiddenLater = RecentOpenVisible("h2", RecentOpenMath.LOCKED_TITLE, locked = true, openedAt = 25)
        val hiddenSoon = RecentOpenVisible("h1", RecentOpenMath.LOCKED_TITLE, locked = true, openedAt = 15)
        val items = listOf(apple, hiddenLater, banana, hiddenSoon, zebra)

        assertEquals(
            listOf("a", "h2", "b", "h1", "z"),
            RecentOpenSort.arrange(items, RecentOpenSort.TIME).map { it.uuid },
        )
        val titleSorted = RecentOpenSort.arrange(items, RecentOpenSort.TITLE)
        val visibleTitleIds = titleSorted.filter { !it.locked }.map { it.uuid }
        assertEquals(setOf("a", "b", "z"), visibleTitleIds.toSet())
        assertTrue(visibleTitleIds.indexOf("a") < visibleTitleIds.indexOf("b"))
        assertTrue(visibleTitleIds.indexOf("b") < visibleTitleIds.indexOf("z"))
        assertEquals(listOf("h2", "h1"), titleSorted.filter { it.locked }.map { it.uuid })
        assertTrue(titleSorted.takeLast(2).all { it.locked })
        assertFalse(titleSorted.any { it.locked && it.title.contains("秘密") })
        assertEquals(titleSorted.filter { !it.locked }.map { it.uuid } + listOf("h2", "h1"), titleSorted.map { it.uuid })

        val searched = items.filter { !it.locked && RecentOpenSearch.matches(it.title, "", "日记") }
        assertEquals(listOf("a"), RecentOpenSort.arrange(searched, RecentOpenSort.TITLE).map { it.uuid })
        assertEquals(listOf("a"), RecentOpenSort.arrange(searched, RecentOpenSort.TIME).map { it.uuid })

        val hidden = RecentOpenMath.visible(
            listOf(app.superbook.notes.domain.RecentOpenEntry("locked", 2)),
        ) { RecentOpenCandidate(title = "秘密标题", locked = true, deleted = false) }
        assertEquals(RecentOpenMath.LOCKED_TITLE, hidden.single().title)
        assertFalse(hidden.single().title.contains("秘密"))
        assertEquals("清除最近打开", RecentOpenSearch.CLEAR_HISTORY)
        assertTrue(RecentOpenSearch.CONFIRM_BODY.contains("不会删除"))
    }
}
