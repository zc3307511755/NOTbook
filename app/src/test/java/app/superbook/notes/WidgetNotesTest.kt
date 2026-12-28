package app.superbook.notes

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.widget.WidgetNotes
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetNotesTest {
    @Test
    fun pinnedNotesComeBeforeNewerUnpinnedNotes() {
        val olderPinned = note("pin", updatedAt = 10, pinnedAt = 50)
        val newest = note("new", updatedAt = 90, pinnedAt = null)
        val mid = note("mid", updatedAt = 40, pinnedAt = null)
        val picked = WidgetNotes.pick(listOf(newest, mid, olderPinned), limit = 3)
        assertEquals(listOf("pin", "new", "mid"), picked.map { it.uuid })
    }

    private fun note(id: String, updatedAt: Long, pinnedAt: Long?) = NoteEntity(
        uuid = id,
        title = id,
        bodyJson = "{}",
        notebookUuid = null,
        createdAt = 1,
        updatedAt = updatedAt,
        pinnedAt = pinnedAt,
        deletedAt = null,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = false,
        revision = 1,
        deviceId = "d",
        dirty = false,
    )
}
