package app.superbook.notes.reminder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.superbook.notes.SuperbookApp
import app.superbook.notes.domain.ReminderSnooze
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderSnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SuperbookApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: return@launch
                val minutes = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, 0)
                val notifyId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFY_ID, reminderId.hashCode())
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(notifyId)
                if (!ReminderSnooze.isSupportedDelay(minutes)) return@launch
                app.container.scheduler.scheduleSnooze(reminderId, minutes, notifyId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "app.superbook.notes.REMINDER_SNOOZE"
    }
}
