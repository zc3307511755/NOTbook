package app.superbook.notes.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import app.superbook.notes.SuperbookApp
import app.superbook.notes.backup.AutoBackupScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 24) {
            val unlocked = context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
            if (!unlocked) return
        }
        val pending = goAsync()
        val app = context.applicationContext as SuperbookApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.purgeExpiredTrash()
                app.container.scheduler.rescheduleAll()
                AutoBackupScheduler.rearm(context)
                app.container.refreshWidgets()
            } finally {
                pending.finish()
            }
        }
    }
}
