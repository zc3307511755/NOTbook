package app.superbook.notes.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.FileOpenIntake
import app.superbook.notes.domain.IncomingShare
import app.superbook.notes.domain.ShareStreamRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FileOpenImporter {
    suspend fun importFromIntent(
        context: Context,
        container: AppContainer,
        intent: Intent,
        notebookUuid: String? = null,
    ): NoteEntity = importFromIntent(
        context = context,
        repo = container.repo,
        files = container.files,
        settings = container.settings,
        session = container.session,
        intent = intent,
        notebookUuid = notebookUuid,
    )

    suspend fun importFromIntent(
        context: Context,
        repo: NotesRepository,
        files: AttachmentStore,
        settings: SettingsStore,
        session: UnlockSession,
        intent: Intent,
        notebookUuid: String? = null,
    ): NoteEntity = withContext(Dispatchers.IO) {
        val incoming = readIncoming(context, intent)
        importIncoming(context, repo, files, settings, session, incoming, notebookUuid)
    }

    suspend fun importIncoming(
        context: Context,
        repo: NotesRepository,
        files: AttachmentStore,
        settings: SettingsStore,
        session: UnlockSession,
        incoming: IncomingShare,
        notebookUuid: String? = null,
    ): NoteEntity = withContext(Dispatchers.IO) {
        val lockEnabled = settings.lockEnabled()
        FileOpenIntake.refuseIfAppLocked(lockEnabled, session.appUnlocked)?.let { error(it) }
        if (notebookUuid != null) {
            val notebook = repo.getNotebook(notebookUuid)
            FileOpenIntake.refuseIfNotebookLocked(
                encrypted = notebook?.encrypted == true,
                unlocked = notebook != null && session.isNotebookUnlocked(notebook.uuid),
            )?.let { error(it) }
        }
        val stream = incoming.streams.firstOrNull() ?: error(FileOpenIntake.EMPTY)
        if (!FileOpenIntake.isSupported(stream.mimeType ?: incoming.mimeType, stream.displayName)) {
            error(FileOpenIntake.UNSUPPORTED)
        }
        try {
            ShareImporter.importIncoming(
                context = context,
                repo = repo,
                files = files,
                settings = settings,
                session = session,
                incoming = incoming.copy(text = null, subject = null),
                notebookUuid = notebookUuid,
            )
        } catch (t: Throwable) {
            throw IllegalStateException(FileOpenIntake.mapShareError(t.message), t)
        }
    }

    fun readIncoming(context: Context, intent: Intent): IncomingShare {
        val uri = intent.data ?: error(FileOpenIntake.UNREADABLE)
        if (!FileOpenIntake.isFileScheme(uri.scheme)) error(FileOpenIntake.UNSUPPORTED)
        takeReadPermission(context, intent, uri)
        val stream = describe(context, uri, intent.type)
        if (!FileOpenIntake.isSupported(stream.mimeType ?: intent.type, stream.displayName)) {
            error(FileOpenIntake.UNSUPPORTED)
        }
        return IncomingShare(
            action = intent.action.orEmpty(),
            mimeType = intent.type ?: stream.mimeType,
            streams = listOf(stream),
        )
    }

    private fun takeReadPermission(context: Context, intent: Intent, uri: Uri) {
        val flags = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (flags == 0) return
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun describe(context: Context, uri: Uri, fallbackMime: String?): ShareStreamRef {
        val mime = context.contentResolver.getType(uri) ?: fallbackMime
        val name = displayName(context, uri) ?: uri.lastPathSegment
        return ShareStreamRef(uri = uri.toString(), mimeType = mime, displayName = name)
    }

    private fun displayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
