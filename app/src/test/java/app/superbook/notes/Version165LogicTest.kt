package app.superbook.notes

import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.ArchiveSortNote
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TrashSort
import app.superbook.notes.domain.TrashSortNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class Version165LogicTest {
    @Test
    fun archiveSortKeepsDefaultArchiveTimeAndCanSortByUpdatedOrTitle() {
        assertEquals(ArchiveSort.ARCHIVED, ArchiveSort.normalize(null))
        assertEquals(ArchiveSort.ARCHIVED, ArchiveSort.normalize("unknown"))
        assertEquals(ArchiveSort.UPDATED, ArchiveSort.normalize(ArchiveSort.UPDATED))
        assertEquals(ArchiveSort.TITLE, ArchiveSort.normalize(ArchiveSort.TITLE))
        assertEquals("归档时间", ArchiveSort.label(ArchiveSort.DEFAULT))
        assertEquals("更新时间", ArchiveSort.label(ArchiveSort.UPDATED))
        assertEquals("标题", ArchiveSort.label(ArchiveSort.TITLE))

        val olderArchive = ArchiveSortNote("a", "Zebra", updatedAt = 40, archivedAt = 10)
        val newerArchive = ArchiveSortNote("b", "Apple", updatedAt = 20, archivedAt = 30)
        val middle = ArchiveSortNote("c", "Diary", updatedAt = 50, archivedAt = 20)
        val notes = listOf(olderArchive, newerArchive, middle)
        assertEquals(listOf("b", "c", "a"), ArchiveSort.arrange(notes, ArchiveSort.DEFAULT).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), ArchiveSort.arrange(notes, ArchiveSort.ARCHIVED).map { it.uuid })
        assertEquals(listOf("c", "a", "b"), ArchiveSort.arrange(notes, ArchiveSort.UPDATED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), ArchiveSort.arrange(notes, ArchiveSort.TITLE).map { it.uuid })
    }

    @Test
    fun trashSortKeepsDefaultDeleteTimeAndCanSortByTitle() {
        assertEquals(TrashSort.DELETED, TrashSort.normalize(null))
        assertEquals(TrashSort.DELETED, TrashSort.normalize("unknown"))
        assertEquals(TrashSort.TITLE, TrashSort.normalize(TrashSort.TITLE))
        assertEquals("删除时间", TrashSort.label(TrashSort.DEFAULT))
        assertEquals("标题", TrashSort.label(TrashSort.TITLE))

        val older = TrashSortNote("a", "Zebra", deletedAt = 10)
        val newer = TrashSortNote("b", "Apple", deletedAt = 30)
        val middle = TrashSortNote("c", "Diary", deletedAt = 20)
        val notes = listOf(older, newer, middle)
        assertEquals(listOf("b", "c", "a"), TrashSort.arrange(notes, TrashSort.DEFAULT).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), TrashSort.arrange(notes, TrashSort.DELETED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), TrashSort.arrange(notes, TrashSort.TITLE).map { it.uuid })
    }

    @Test
    fun countdownExportWritesLocalMarkdownAndRefusesLockOrEmpty() {
        assertEquals("导出倒数日", CountdownExport.ACTION)
        assertTrue(CountdownExport.EMPTY.contains("还没有倒数日"))
        assertTrue(CountdownExport.EMPTY.contains("没有写出"))
        assertTrue(CountdownExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(CountdownExport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(CountdownExport.notice().contains("不是加密备份"))
        assertTrue(SettingsSearch.search("导出倒数日").any { it.id == "export-countdown" })
        assertNull(CountdownExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(CountdownExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(CountdownExport.LOCKED_APP, CountdownExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))

        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val calendar = Calendar.getInstance(zone).apply {
            set(2027, Calendar.MARCH, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val items = listOf(
            CountdownExportItem("生日", calendar.timeInMillis, repeatYearly = true, pinned = true),
            CountdownExportItem("考试", calendar.timeInMillis, repeatYearly = false, pinned = false),
        )
        val markdown = CountdownExport.markdown(items, Locale.CHINA)
        assertTrue(markdown.contains("生日"))
        assertTrue(markdown.contains("考试"))
        assertTrue(markdown.contains("每年重复：是"))
        assertTrue(markdown.contains("每年重复：否"))
        assertTrue(markdown.contains("置顶：是"))
        assertTrue(markdown.contains("置顶：否"))
        assertTrue(markdown.contains("不是加密备份"))
        assertFalse(markdown.contains("还没有倒数日。"))
        val empty = CountdownExport.markdown(emptyList(), Locale.CHINA)
        assertTrue(empty.contains("还没有倒数日。"))
        assertTrue(CountdownExport.confirmBody(2).contains("不是加密备份"))
    }
}
