package app.superbook.notes.domain

import java.util.concurrent.atomic.AtomicInteger

/**
 * Prevents automatic backup from overlapping restore or LAN migration.
 */
object ExclusiveDataOps {
    private val restoreOrMigrate = AtomicInteger(0)
    private val autoBackup = AtomicInteger(0)

    fun beginRestoreOrMigrate() {
        restoreOrMigrate.incrementAndGet()
    }

    fun endRestoreOrMigrate() {
        restoreOrMigrate.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun restoreOrMigrateBusy(): Boolean = restoreOrMigrate.get() > 0

    fun tryBeginAutoBackup(): Boolean {
        if (restoreOrMigrate.get() > 0) return false
        return autoBackup.compareAndSet(0, 1) && restoreOrMigrate.get() == 0
    }

    fun endAutoBackup() {
        autoBackup.set(0)
    }

    fun autoBackupBusy(): Boolean = autoBackup.get() > 0
}
