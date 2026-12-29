package app.superbook.notes

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.domain.NotebookIds
import app.superbook.notes.domain.notebookNoteCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotebookCountsTest {
    @Test
    fun uncategorizedNotesAreCountedSeparatelyFromNamedNotebooks() {
        val notes = listOf(
            note("loose", notebookUuid = null),
            note("diary", notebookUuid = "diary-id"),
            note("trashed-loose", notebookUuid = null, deletedAt = 9L),
            note("trashed-diary", notebookUuid = "diary-id", deletedAt = 9L),
        )
        val counts = notebookNoteCounts(notes)
        assertEquals(1, counts[NotebookIds.UNCATEGORIZED])
        assertEquals(1, counts["diary-id"])
        assertNull(counts["todo-id"])
    }

    @Test
    fun assignedNotesDoNotInflateUncategorizedCount() {
        val counts = notebookNoteCounts(
            listOf(
                note("a", notebookUuid = "diary-id"),
                note("b", notebookUuid = "todo-id"),
            ),
        )
        assertNull(counts[NotebookIds.UNCATEGORIZED])
        assertEquals(1, counts["diary-id"])
        assertEquals(1, counts["todo-id"])
    }

    private fun note(
        id: String,
        notebookUuid: String?,
        deletedAt: Long? = null,
    ) = NoteEntity(
        uuid = id,
        title = id,
        bodyJson = "{}",
        notebookUuid = notebookUuid,
        createdAt = 1L,
        updatedAt = 1L,
        pinnedAt = null,
        deletedAt = deletedAt,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = false,
        revision = 1,
        deviceId = "test",
        dirty = false,
    )
}
