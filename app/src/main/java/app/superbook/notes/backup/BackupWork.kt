package app.superbook.notes.backup

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object BackupWork {
    fun start(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, BackupForegroundService::class.java))
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, BackupForegroundService::class.java))
    }
}
