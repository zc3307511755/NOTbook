package app.superbook.notes.migration

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import app.superbook.notes.R

class MigrationForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "数据迁移", NotificationManager.IMPORTANCE_LOW))
        }
        startForeground(
            43,
            NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_shortcut_todo)
                .setContentTitle("Superbook")
                .setContentText("正在局域网迁移")
                .setOngoing(true)
                .build(),
        )
        return START_NOT_STICKY
    }

    companion object {
        const val CHANNEL = "migration"
    }
}
