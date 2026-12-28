package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.share.ShareNote
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SuperbookApp::class)
class ShareNoteGuardTest {
    @Test
    fun shareWritesNothingForTrashedOrLockedNotes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as SuperbookApp
        val repo = app.container.repo
        val shareDir = app.container.files.shareDir
        shareDir.listFiles()?.forEach { it.delete() }

        val trashed = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收"))))
        repo.moveToTrash(trashed.uuid)
        ShareNote.share(context, app.container, trashed.uuid)
        assertFalse(File(shareDir, "note-${trashed.uuid}.png").exists())

        val secret = repo.createNotebook("私密分享")
        val locked = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁"))),
        )
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        ShareNote.share(context, app.container, locked.uuid)
        assertFalse(File(shareDir, "note-${locked.uuid}.png").exists())
    }
}
