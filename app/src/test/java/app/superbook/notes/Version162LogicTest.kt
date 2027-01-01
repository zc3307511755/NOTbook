package app.superbook.notes

import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.RecentOpenSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version162LogicTest {
    @Test
    fun recentOpenSearchMatchesVisibleTextAndClearCopyIsChinese() {
        assertEquals("搜索最近打开的标题或正文", RecentOpenSearch.PLACEHOLDER)
        assertTrue(RecentOpenSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(RecentOpenSearch.EMPTY_BODY.contains("清除搜索"))
        assertTrue(RecentOpenSearch.EMPTY_BODY.contains("不会代替"))
        assertEquals("清除搜索", RecentOpenSearch.CLEAR)
        assertEquals("清除最近打开", RecentOpenSearch.CLEAR_HISTORY)
        assertTrue(RecentOpenSearch.CONFIRM_BODY.contains("不会删除"))
        assertTrue(RecentOpenSearch.CONFIRM_BODY.contains("归档"))
        assertTrue(RecentOpenSearch.CONFIRM_BODY.contains("回收站"))
        assertTrue(RecentOpenSearch.matches("购物清单", "牛奶和面包", "牛奶"))
        assertTrue(RecentOpenSearch.matches("Work", "body", "work"))
        assertTrue(RecentOpenSearch.matches("日记", "今天很好", "日记"))
        assertFalse(RecentOpenSearch.matches("日记", "今天很好", "购物"))
        assertTrue(RecentOpenSearch.matches("日记", "今天很好", "  "))
        assertTrue(RecentOpenSearch.isLiveRecent(null, null))
        assertFalse(RecentOpenSearch.isLiveRecent(1, null))
        assertFalse(RecentOpenSearch.isLiveRecent(null, 2))

        val visible = RecentOpenMath.visible(
            listOf(
                app.superbook.notes.domain.RecentOpenEntry("locked", 2),
                app.superbook.notes.domain.RecentOpenEntry("live", 1),
            ),
        ) { uuid ->
            when (uuid) {
                "locked" -> RecentOpenCandidate(title = "秘密标题", locked = true, deleted = false)
                "live" -> RecentOpenCandidate(title = "公开笔记", locked = false, deleted = false)
                else -> null
            }
        }
        assertEquals(RecentOpenMath.LOCKED_TITLE, visible[0].title)
        assertFalse(visible[0].title.contains("秘密"))
        assertFalse(RecentOpenSearch.matches(visible[0].title, "", "秘密"))
        assertTrue(RecentOpenSearch.matches(visible[1].title, "正文牛奶", "牛奶"))
    }

    @Test
    fun countdownNameSearchIsCaseInsensitiveAndHidesLockedWidgetNames() {
        assertEquals("搜索倒数日名称", CountdownNameSearch.PLACEHOLDER)
        assertTrue(CountdownNameSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(CountdownNameSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", CountdownNameSearch.CLEAR)
        assertTrue(CountdownNameSearch.matches("生日", "生"))
        assertTrue(CountdownNameSearch.matches("Exam Day", "exam"))
        assertFalse(CountdownNameSearch.matches("纪念日", "考试"))
        assertTrue(CountdownNameSearch.matches("纪念日", "  "))
        assertEquals(
            listOf("考试"),
            CountdownNameSearch.filter(listOf("生日", "考试", "纪念日"), "考") { it },
        )
        assertEquals("已锁定", CountdownNameSearch.widgetTitle(true, "生日"))
        assertEquals("生日", CountdownNameSearch.widgetTitle(false, "生日"))
        assertFalse(CountdownNameSearch.widgetTitle(true, "生日").contains("生日"))
    }
}
