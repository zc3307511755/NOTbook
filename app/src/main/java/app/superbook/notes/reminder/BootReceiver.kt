package app.superbook.notes.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.superbook.notes.SuperbookApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SuperbookApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.repo.purgeExpiredTrash()
                app.container.scheduler.rescheduleAll()
                app.container.refreshWidgets()
            } finally {
                pending.finish()
            }
        }
    }
}
