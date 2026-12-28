package app.superbook.notes

import android.content.Context
import app.superbook.notes.backup.BackupService
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.reminder.ReminderScheduler

class AppContainer(context: Context) {
    val db = AppDatabase.create(context)
    val settings = SettingsStore(context)
    val files = AttachmentStore(context)
    val session = UnlockSession()
    val repo = NotesRepository(db, files, settings, session)
    val scheduler = ReminderScheduler(context, repo)
    val backup = BackupService(
        repo = repo,
        files = files,
        dbRestore = { db.restoreTxns().upsert(it) },
        dbRestoreGet = { db.restoreTxns().get(it) },
    )
}
