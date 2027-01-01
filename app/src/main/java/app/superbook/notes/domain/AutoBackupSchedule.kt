package app.superbook.notes.domain

enum class AutoBackupFrequency(val stored: String, val label: String) {
    OFF("off", "关闭"),
    DAILY("daily", "每天"),
    WEEKLY("weekly", "每周"),
    ;

    companion object {
        fun fromStored(value: String?): AutoBackupFrequency =
            entries.firstOrNull { it.stored == value } ?: OFF
    }
}

object AutoBackupSchedule {
    const val DAY_MS = 24L * 60L * 60L * 1000L
    const val WEEK_MS = 7L * DAY_MS

    fun intervalMs(frequency: AutoBackupFrequency): Long? = when (frequency) {
        AutoBackupFrequency.OFF -> null
        AutoBackupFrequency.DAILY -> DAY_MS
        AutoBackupFrequency.WEEKLY -> WEEK_MS
    }

    fun isDue(frequency: AutoBackupFrequency, lastSuccessAt: Long, now: Long): Boolean {
        val interval = intervalMs(frequency) ?: return false
        if (lastSuccessAt <= 0L) return true
        return now - lastSuccessAt >= interval
    }

    fun canShowAsOn(
        folderUri: String?,
        hasWrappedSecret: Boolean,
        frequency: AutoBackupFrequency,
    ): Boolean = frequency != AutoBackupFrequency.OFF &&
        !folderUri.isNullOrBlank() &&
        hasWrappedSecret
}
