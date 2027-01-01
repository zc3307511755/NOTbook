package app.superbook.notes

import android.app.Application
import app.superbook.notes.backup.AutoBackupScheduler
import app.superbook.notes.reminder.ReminderAlarmReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SuperbookApp : Application() {
    lateinit var container: AppContainer
        private set
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var lastBackgroundAt: Long = 0L

    @Volatile
    var lockEnabledCached: Boolean = false

    @Volatile
    var lockTimeoutMinutesCached: Int = 1

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderAlarmReceiver.ensureChannel(this)
        appScope.launch {
            container.account.restore()
            container.repo.seedIfNeeded()
            container.purgeExpiredTrash()
            container.scheduler.rescheduleAll()
            AutoBackupScheduler.rearm(this@SuperbookApp)
            container.refreshWidgets()
        }
    }
}
