package app.superbook.notes

import app.superbook.notes.backup.BackupNotebook
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.domain.NotebookColors
import app.superbook.notes.domain.NotebookDuplicate
import app.superbook.notes.domain.NotesWidgetMath
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version157LogicTest {
    @Test
    fun notebookCopyNameAndColorStayLocalAndReadable() {
        assertEquals("复制笔记本", NotebookDuplicate.ACTION)
        assertEquals("日记 副本", NotebookDuplicate.copyName("日记"))
        assertEquals("未命名笔记本 副本", NotebookDuplicate.copyName("  "))
        assertTrue(NotebookDuplicate.LOCKED.contains("解锁"))
        assertTrue(NotebookDuplicate.LOCAL_ONLY.contains("这台手机"))
        assertEquals("颜色", NotebookColors.PICK)
        assertTrue(NotebookColors.HINT.contains("笔记本名称始终显示"))
        assertNull(NotebookColors.normalize(null))
        assertEquals("blue", NotebookColors.normalize("blue"))
        assertNull(NotebookColors.normalize("not-a-color"))
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(
            BackupNotebook.serializer(),
            """{"uuid":"nb1","name":"日记","sortOrder":0,"createdAt":1,"updatedAt":1,"deletedAt":null,"encrypted":false,"kdfSaltB64":null,"wrappedDekB64":null,"kdfIterations":1,"revision":1}""",
        )
        assertNull(decoded.color)
        assertNull(decoded.pinnedAt)
    }

    @Test
    fun widgetNewNoteUsesUnlockedNotebookOrFallsBack() {
        val open = notebook("open", "日记")
        val locked = notebook("locked", "秘密", encrypted = true)
        val deleted = notebook("gone", "旧本", deletedAt = 9)
        assertEquals("新建", NotesWidgetMath.NEW_NOTE)
        assertEquals("open", NotesWidgetMath.notebookForNewNote("open", listOf(open, locked), emptySet()))
        assertNull(NotesWidgetMath.notebookForNewNote("locked", listOf(open, locked), emptySet()))
        assertEquals("locked", NotesWidgetMath.notebookForNewNote("locked", listOf(open, locked), setOf("locked")))
        assertNull(NotesWidgetMath.notebookForNewNote("gone", listOf(open, deleted), emptySet()))
        assertNull(NotesWidgetMath.notebookForNewNote("", listOf(open), emptySet()))
        assertNull(NotesWidgetMath.notebookForNewNote("missing", listOf(open), emptySet()))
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
}
