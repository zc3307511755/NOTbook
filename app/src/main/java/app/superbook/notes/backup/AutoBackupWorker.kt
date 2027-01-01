package app.superbook.notes.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val outcome = AutoBackupRunner.run(applicationContext)
        return if (outcome.ok) Result.success() else Result.retry()
    }
}
