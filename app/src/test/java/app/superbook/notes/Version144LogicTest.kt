package app.superbook.notes

import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.domain.CountdownReminderMath
import app.superbook.notes.domain.ListDensity
import app.superbook.notes.domain.LocalBackupNotice
import app.superbook.notes.domain.RecentSearchMath
import app.superbook.notes.domain.SearchHighlight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Version144LogicTest {
    @Test
    fun recentSearchKeepsLatestUniqueQueriesAndHonorsLimit() {
        var recent = emptyList<String>()
        recent = RecentSearchMath.remember(recent, "  日记  ")
        recent = RecentSearchMath.remember(recent, "购物")
        recent = RecentSearchMath.remember(recent, "日记")
        assertEquals(listOf("日记", "购物"), recent)
        repeat(10) { index ->
            recent = RecentSearchMath.remember(recent, "词$index")
        }
        assertEquals(RecentSearchMath.MAX_ITEMS, recent.size)
        assertEquals("词9", recent.first())
        assertTrue(RecentSearchMath.clear().isEmpty())
        assertFalse(recent.contains("日记"))
    }

    @Test
    fun lockedNotebookNamesStayOutOfRecentSearchSuggestions() {
        val recent = listOf("私密日记", "购物", "日记本")
        val visible = RecentSearchMath.visibleSuggestions(recent, listOf("私密日记"))
        assertEquals(listOf("购物", "日记本"), visible)
        assertFalse(RecentSearchMath.shouldRetain("私密日记", listOf("私密日记")))
        assertTrue(RecentSearchMath.shouldRetain("购物", listOf("私密日记")))
    }

    @Test
    fun searchHighlightMarksMatchedWordsAndBuildsSnippet() {
        val ranges = SearchHighlight.ranges("今天写季度计划", "季度")
        assertEquals(1, ranges.size)
        assertEquals(3, ranges[0].start)
        assertEquals(5, ranges[0].end)
        val snippet = SearchHighlight.snippetAround("前面有很多字然后才出现季度计划以及后面更多内容用来超过长度限制ABCDEFGHIJKLMNOPQRSTUVWXYZ", "季度", 20)
        assertTrue(snippet.contains("季度"))
    }

    @Test
    fun densityPreferenceDefaultsToComfortable() {
        assertEquals(ListDensity.COMFORTABLE, ListDensity.normalize(null))
        assertEquals(ListDensity.COMFORTABLE, ListDensity.normalize("unknown"))
        assertEquals(ListDensity.COMPACT, ListDensity.normalize(ListDensity.COMPACT))
        assertEquals("舒适", ListDensity.label(ListDensity.COMFORTABLE))
        assertEquals("紧凑", ListDensity.label(ListDensity.COMPACT))
        assertFalse(ListDensity.isCompact(ListDensity.COMFORTABLE))
        assertTrue(ListDensity.isCompact(ListDensity.COMPACT))
    }

    @Test
    fun localBackupNoticeIsDismissibleAndRemembered() {
        assertTrue(LocalBackupNotice.shouldShow(dismissed = false))
        assertFalse(LocalBackupNotice.shouldShow(dismissed = true))
        assertTrue(LocalBackupNotice.BODY.contains("本机"))
        assertTrue(LocalBackupNotice.BODY.contains("备份"))
    }

    @Test
    fun countdownReminderSchedulesOnTheDayAndHidesTitleWhenLocked() {
        val day = Calendar.getInstance().apply {
            set(2027, Calendar.MARCH, 8, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val countdown = CountdownEntity("cd-1", "生日", day, true, false, null, 1L, 1L, false)
        val morning = Calendar.getInstance().apply {
            timeInMillis = day
            set(Calendar.HOUR_OF_DAY, 8)
        }.timeInMillis
        val fire = CountdownReminderMath.nextFireAt(countdown, morning)
        assertEquals(CountdownReminderMath.fireAtOnDay(day), fire)
        val afterNine = Calendar.getInstance().apply {
            timeInMillis = day
            set(Calendar.HOUR_OF_DAY, 10)
        }.timeInMillis
        val soon = CountdownReminderMath.nextFireAt(countdown, afterNine)!!
        assertTrue(soon > afterNine)
        val nextDay = day + 2 * 86_400_000L
        assertNull(CountdownReminderMath.nextFireAt(countdown, nextDay))
        assertEquals("倒数日提醒", CountdownReminderMath.notificationTitle("生日", appLockOn = true))
        assertEquals("生日", CountdownReminderMath.notificationTitle("生日", appLockOn = false))
        assertEquals("countdown:cd-1", CountdownReminderMath.reminderUuid("cd-1"))
        assertEquals("cd-1", CountdownReminderMath.countdownUuid("countdown:cd-1"))
    }

    @Test
    fun yearlyCountdownReminderMovesToNextYearAfterTheDay() {
        val day = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 2, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val countdown = CountdownEntity("cd-year", "纪念日", day, true, true, null, 1L, 1L, false)
        val after = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 3, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val next = CountdownReminderMath.nextFireAt(countdown, after)!!
        val expected = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 2, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, next)
    }
}
