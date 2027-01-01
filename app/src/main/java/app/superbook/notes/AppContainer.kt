package app.superbook.notes

import android.content.Context
import app.superbook.notes.account.AccountRepository
import app.superbook.notes.account.EncryptedAccountStore
import app.superbook.notes.backup.BackupService
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.integrity.DataIntegrityChecker
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.reminder.ReminderScheduler
import app.superbook.notes.widget.WidgetRefresher

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val db = AppDatabase.create(context)
    val settings = SettingsStore(context)
    val files = AttachmentStore(context)
    val session = UnlockSession()
    val account = AccountRepository(EncryptedAccountStore(context))
    val repo = NotesRepository(db, files, settings, session)
    val scheduler = ReminderScheduler(context, repo, settings)
    val integrity = DataIntegrityChecker(repo, files)
    val backup = BackupService(
        repo = repo,
        files = files,
        dbRestore = { db.restoreTxns().upsert(it) },
        dbRestoreGet = { db.restoreTxns().get(it) },
        inTransaction = { block -> repo.inTransaction(block) },
    )

    init {
        repo.onDataChanged = { refreshWidgets() }
    }

    fun refreshWidgets() {
        runCatching { WidgetRefresher.refresh(appContext) }
    }

    suspend fun trashNote(uuid: String) {
        repo.moveToTrash(uuid)?.let { scheduler.cancelWithSnooze(it) }
    }

    suspend fun restoreNote(uuid: String) {
        repo.restore(uuid)?.let { scheduler.schedule(it) }
    }

    suspend fun restoreNoteToNotebook(uuid: String, notebookUuid: String?) {
        repo.restoreNoteToNotebook(uuid, notebookUuid)?.let { scheduler.schedule(it) }
    }

    suspend fun restoreNotebook(uuid: String) {
        repo.restoreNotebook(uuid).forEach { scheduler.schedule(it) }
    }

    suspend fun permanentlyDeleteNotebook(uuid: String) {
        repo.permanentlyDeleteNotebook(uuid).forEach { scheduler.cancelWithSnooze(it) }
    }

    suspend fun emptyTrash() {
        repo.emptyTrash().forEach { scheduler.cancelWithSnooze(it) }
    }

    suspend fun deleteNotebook(uuid: String) {
        repo.deleteNotebook(uuid).forEach { scheduler.cancelWithSnooze(it) }
    }

    suspend fun permanentlyDelete(uuid: String) {
        repo.permanentlyDelete(uuid)?.let { scheduler.cancelWithSnooze(it) }
    }

    suspend fun purgeExpiredTrash() {
        repo.expiredTrashRequestCodes().forEach { scheduler.cancelWithSnooze(it) }
        repo.purgeExpiredTrash()
    }
}
