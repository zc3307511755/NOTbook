package app.superbook.notes.migration

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object MigrationWork {
    fun start(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, MigrationForegroundService::class.java))
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, MigrationForegroundService::class.java))
    }
}
