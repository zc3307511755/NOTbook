package app.superbook.notes

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.domain.NotePrintPlan
import app.superbook.notes.domain.NotebookOrder
import app.superbook.notes.domain.NotesWidgetMath
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.widget.WidgetNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version150LogicTest {
    @Test
    fun notebookOrderMovesActiveNotebooksAndKeepsEndsStill() {
        val ids = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), NotebookOrder.move(ids, "b", -1))
        assertEquals(listOf("a", "c", "b"), NotebookOrder.move(ids, "b", 1))
        assertEquals(ids, NotebookOrder.move(ids, "a", -1))
        assertEquals(ids, NotebookOrder.move(ids, "c", 1))
        assertEquals(ids, NotebookOrder.move(ids, "missing", -1))
        assertTrue(NotebookOrder.canMoveUp(ids, "b"))
        assertFalse(NotebookOrder.canMoveUp(ids, "a"))
        assertTrue(NotebookOrder.canMoveDown(ids, "b"))
        assertFalse(NotebookOrder.canMoveDown(ids, "c"))
        assertEquals("上移", NotebookOrder.UP)
        assertEquals("下移", NotebookOrder.DOWN)
    }

    @Test
    fun notesWidgetUsesChosenNotebookThenPinnedThenRecentAndHidesLockedTitles() {
        val work = notebook("work", "工作")
        val locked = notebook("secret", "私密", encrypted = true)
        val deleted = notebook("gone", "已删", deletedAt = 9)
        val notebooks = listOf(work, locked, deleted)
        val pinned = note("pin", "work", updatedAt = 10, pinnedAt = 50)
        val recent = note("new", "work", updatedAt = 90, pinnedAt = null)
        val other = note("other", null, updatedAt = 80, pinnedAt = null)
        val archived = note("arc", "work", updatedAt = 99, pinnedAt = 80, archivedAt = 5)
        val trashed = note("bin", "work", updatedAt = 98, pinnedAt = 70, deletedAt = 6)
        val secretNote = note("hid", "secret", updatedAt = 97, pinnedAt = 60, encrypted = true)
        val notes = listOf(recent, other, pinned, archived, trashed, secretNote)

        assertEquals("work", NotesWidgetMath.resolvedNotebookId("work", notebooks))
        assertEquals(NotesWidgetMath.AUTO, NotesWidgetMath.resolvedNotebookId("gone", notebooks))
        assertEquals(NotesWidgetMath.AUTO, NotesWidgetMath.resolvedNotebookId("missing", notebooks))
        assertEquals(NotesWidgetMath.AUTO, NotesWidgetMath.resolvedNotebookId("", notebooks))

        val auto = WidgetNotes.pick(
            NotesWidgetMath.notesForWidget(notes, notebooks, null, emptySet(), appLocked = false),
        )
        assertEquals(listOf("pin", "new", "other"), auto.map { it.uuid })

        val chosen = WidgetNotes.pick(
            NotesWidgetMath.notesForWidget(notes, notebooks, "work", emptySet(), appLocked = false),
        )
        assertEquals(listOf("pin", "new"), chosen.map { it.uuid })
        assertTrue(chosen.none { it.uuid == "arc" || it.uuid == "bin" || it.uuid == "other" })

        val fallback = WidgetNotes.pick(
            NotesWidgetMath.notesForWidget(notes, notebooks, "gone", emptySet(), appLocked = false),
        )
        assertEquals(listOf("pin", "new", "other"), fallback.map { it.uuid })

        assertTrue(NotesWidgetMath.chosenNotebookLocked("secret", notebooks, emptySet()))
        assertFalse(NotesWidgetMath.chosenNotebookLocked("secret", notebooks, setOf("secret")))
        val lockedPick = NotesWidgetMath.notesForWidget(notes, notebooks, "secret", emptySet(), appLocked = false)
        assertTrue(lockedPick.isEmpty())
        assertEquals("已锁定", NotesWidgetMath.LOCKED)
        assertFalse(NotesWidgetMath.LOCKED.contains("秘密"))

        val unlockedSecret = NotesWidgetMath.notesForWidget(notes, notebooks, "secret", setOf("secret"), appLocked = false)
        assertEquals(listOf("hid"), unlockedSecret.map { it.uuid })

        val appLocked = NotesWidgetMath.notesForWidget(notes, notebooks, "work", setOf("secret"), appLocked = true)
        assertTrue(appLocked.isEmpty())
        assertEquals("chosen", NotesWidgetMath.choiceForWidget("chosen", "fallback"))
        assertEquals("fallback", NotesWidgetMath.choiceForWidget("", "fallback"))
        assertTrue(SettingsSearch.search("笔记小部件").any { it.id == "notes-widget" })
        assertTrue(SettingsSearch.search("笔记本").any { it.id == "notes-widget" })
    }

    @Test
    fun printPlanKeepsPdfExportAndRefusesLockedOrUnavailablePrint() {
        assertEquals("打印", NotePrintPlan.MENU)
        assertTrue(NotePrintPlan.PRIVACY_NOTICE.contains("不是加密备份"))
        assertTrue(NotePrintPlan.PRIVACY_NOTICE.contains("不会上传"))
        assertTrue(NotePrintPlan.CONFIRM_HINT.contains("导出 PDF"))
        assertEquals(NotePrintPlan.LOCKED, NotePrintPlan.refuseIfLocked(appLocked = true, noteLocked = false))
        assertEquals(NotePrintPlan.LOCKED, NotePrintPlan.refuseIfLocked(appLocked = false, noteLocked = true))
        assertNull(NotePrintPlan.refuseIfLocked(appLocked = false, noteLocked = false))
        assertEquals(NotePrintPlan.UNAVAILABLE, NotePrintPlan.unavailableMessage(false))
        assertNull(NotePrintPlan.unavailableMessage(true))
        assertTrue(NotePrintPlan.UNAVAILABLE.contains("笔记没有改动"))
        assertTrue(NotePrintPlan.FAILED.contains("笔记没有改动"))
    }

    private fun notebook(
        id: String,
        name: String,
        encrypted: Boolean = false,
        deletedAt: Long? = null,
    ) = NotebookEntity(
        uuid = id,
        name = name,
        sortOrder = 0,
        createdAt = 1,
        updatedAt = 1,
        deletedAt = deletedAt,
        encrypted = encrypted,
        kdfSalt = null,
        wrappedDek = null,
        kdfIterations = 1,
        revision = 1,
        dirty = false,
    )

    private fun note(
        id: String,
        notebookUuid: String?,
        updatedAt: Long,
        pinnedAt: Long?,
        deletedAt: Long? = null,
        archivedAt: Long? = null,
        encrypted: Boolean = false,
    ) = NoteEntity(
        uuid = id,
        title = id,
        bodyJson = "{}",
        notebookUuid = notebookUuid,
        createdAt = 1,
        updatedAt = updatedAt,
        pinnedAt = pinnedAt,
        deletedAt = deletedAt,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = encrypted,
        revision = 1,
        deviceId = "d",
        dirty = false,
        archivedAt = archivedAt,
    )
}
