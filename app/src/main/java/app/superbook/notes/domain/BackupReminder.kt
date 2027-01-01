package app.superbook.notes.domain

object BackupReminder {
    const val INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

    fun needsReminder(lastSuccessfulBackupAt: Long?, now: Long = System.currentTimeMillis()): Boolean {
        if (lastSuccessfulBackupAt == null || lastSuccessfulBackupAt <= 0L) return true
        return now - lastSuccessfulBackupAt >= INTERVAL_MS
    }

    fun message(lastSuccessfulBackupAt: Long?, now: Long = System.currentTimeMillis()): String? {
        if (!needsReminder(lastSuccessfulBackupAt, now)) return null
        return if (lastSuccessfulBackupAt == null || lastSuccessfulBackupAt <= 0L) {
            "还没有成功备份过。建议现在创建一份加密备份，避免卸载或设备损坏后无法找回笔记。"
        } else {
            "距离上次成功备份已超过 7 天。建议现在创建一份加密备份。"
        }
    }
}
