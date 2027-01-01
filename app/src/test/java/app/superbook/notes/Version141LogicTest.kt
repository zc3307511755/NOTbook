package app.superbook.notes

import app.superbook.notes.domain.AutoBackupFrequency
import app.superbook.notes.domain.AutoBackupSchedule
import app.superbook.notes.domain.BackupFileStamp
import app.superbook.notes.domain.BackupRetention
import app.superbook.notes.domain.ExclusiveDataOps
import app.superbook.notes.domain.SearchFilterMath
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.SearchableNote
import app.superbook.notes.domain.TimelineChip
import app.superbook.notes.domain.TimelineFilterMath
import app.superbook.notes.domain.TimelineFilterNote
import app.superbook.notes.domain.TodoProgress
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version141LogicTest {
    @Test
    fun timelineFilterMatchesNotebookNamesAndUncategorized() {
        val diary = TimelineFilterNote("n1", "book-diary", "日记", visible = true)
        val loose = TimelineFilterNote("n2", null, null, visible = true)
        val locked = TimelineFilterNote("n3", "book-secret", "日记", visible = false)
        assertTrue(TimelineFilterMath.matches(diary, TimelineChip.ALL))
        assertTrue(TimelineFilterMath.matches(diary, TimelineChip.DIARY))
        assertFalse(TimelineFilterMath.matches(diary, TimelineChip.TODO))
        assertTrue(TimelineFilterMath.matches(loose, TimelineChip.UNCATEGORIZED))
        assertFalse(TimelineFilterMath.matches(diary, TimelineChip.UNCATEGORIZED))
        assertFalse(TimelineFilterMath.matches(locked, TimelineChip.ALL))
        assertFalse(TimelineFilterMath.matches(locked, TimelineChip.DIARY))
    }

    @Test
    fun searchTagFiltersStillDropLockedNotes() {
        val visible = SearchableNote("n1", "book", pinned = false, favorite = false, hasReminder = false, attachmentKinds = emptySet(), tagUuids = setOf("work"), visible = true)
        val locked = visible.copy(uuid = "n2", visible = false)
        val filters = SearchFilters(tagUuids = setOf("work"), uncategorizedOnly = false)
        assertTrue(SearchFilterMath.matches(visible, filters))
        assertFalse(SearchFilterMath.matches(locked, filters))
        assertTrue(SearchFilterMath.matches(visible.copy(notebookUuid = null, tagUuids = emptySet()), SearchFilters(uncategorizedOnly = true)))
    }

    @Test
    fun todoProgressCountsCheckedItemsAndHidesLockedCards() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Todo(text = "买牛奶", checked = true),
                NoteBlock.Todo(text = "买面包", checked = true),
                NoteBlock.Todo(text = "买鸡蛋", checked = false),
                NoteBlock.Todo(text = "买米", checked = false),
                NoteBlock.Todo(text = "买油", checked = false),
                NoteBlock.Paragraph(text = "备注"),
            ),
        )
        val counts = TodoProgress.counts(doc)
        assertEquals(2, counts?.done)
        assertEquals(5, counts?.total)
        assertEquals("待办 2/5", counts?.label())
        assertNull(TodoProgress.counts(NoteDocument(listOf(NoteBlock.Paragraph(text = "没有待办")))))
        assertNull(TodoProgress.visibleCounts(doc, encrypted = true, unlocked = false, cardHidden = false))
        assertNull(TodoProgress.visibleCounts(doc, encrypted = true, unlocked = true, cardHidden = true))
        assertEquals(2, TodoProgress.visibleCounts(doc, encrypted = false, unlocked = true, cardHidden = false)?.done)
    }

    @Test
    fun backupRetentionKeepsNewestSevenOnlyAfterVerify() {
        val files = (1..9).map { index ->
            BackupFileStamp("superbook-auto-2027010$index-120000.sbk", modifiedAt = index.toLong(), verified = true)
        } + BackupFileStamp("manual.sbk", 99, true) + BackupFileStamp("superbook-auto-tmp.sbk.part", 100, false)
        assertTrue(BackupRetention.filesToDelete(files, newBackupVerified = false).isEmpty())
        val deleted = BackupRetention.filesToDelete(files, newBackupVerified = true)
        assertEquals(listOf("superbook-auto-20270102-120000.sbk", "superbook-auto-20270101-120000.sbk"), deleted)
        assertFalse(deleted.contains("manual.sbk"))
        assertTrue(BackupRetention.isTempName("superbook-auto-20270109-120000.sbk.part"))
    }

    @Test
    fun autoBackupStaysOffUntilFolderAndSecretExist() {
        assertFalse(AutoBackupSchedule.canShowAsOn(null, true, AutoBackupFrequency.DAILY))
        assertFalse(AutoBackupSchedule.canShowAsOn("content://folder", false, AutoBackupFrequency.DAILY))
        assertFalse(AutoBackupSchedule.canShowAsOn("content://folder", true, AutoBackupFrequency.OFF))
        assertTrue(AutoBackupSchedule.canShowAsOn("content://folder", true, AutoBackupFrequency.WEEKLY))
        assertTrue(AutoBackupSchedule.isDue(AutoBackupFrequency.DAILY, 0L, 10L))
        assertFalse(AutoBackupSchedule.isDue(AutoBackupFrequency.DAILY, 10L, 10L + AutoBackupSchedule.DAY_MS - 1))
        ExclusiveDataOps.beginRestoreOrMigrate()
        try {
            assertFalse(ExclusiveDataOps.tryBeginAutoBackup())
        } finally {
            ExclusiveDataOps.endRestoreOrMigrate()
        }
        assertTrue(ExclusiveDataOps.tryBeginAutoBackup())
        ExclusiveDataOps.endAutoBackup()
    }
}
