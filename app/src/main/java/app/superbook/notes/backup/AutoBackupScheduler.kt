package app.superbook.notes.backup

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.superbook.notes.SuperbookApp
import app.superbook.notes.domain.AutoBackupFrequency
import app.superbook.notes.domain.AutoBackupSchedule
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

object AutoBackupScheduler {
    const val UNIQUE_WORK = "superbook-auto-backup"

    fun rearm(context: Context) {
        runCatching {
            val app = context.applicationContext as? SuperbookApp ?: return
            val settings = runBlocking { app.container.settings.current() }
            val frequency = AutoBackupFrequency.fromStored(settings.autoBackupFrequency)
            val secrets = AutoBackupSecretStore(context)
            val on = AutoBackupSchedule.canShowAsOn(
                settings.autoBackupFolderUri,
                secrets.hasWrappedSecret(),
                frequency,
            )
            val manager = WorkManager.getInstance(context)
            if (!on) {
                manager.cancelUniqueWork(UNIQUE_WORK)
                return
            }
            val hours = when (frequency) {
                AutoBackupFrequency.DAILY -> 24L
                AutoBackupFrequency.WEEKLY -> 24L * 7L
                AutoBackupFrequency.OFF -> {
                    manager.cancelUniqueWork(UNIQUE_WORK)
                    return
                }
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
