package app.superbook.notes.domain

object CountdownDuplicate {
    const val ACTION = "复制"
    const val COPY_SUFFIX = "副本"
    const val LOCAL_ONLY = "复制后的日子只留在这台手机。"
    const val ORIGINAL_STAYS = "原来的倒数日没有改动。"
    const val REMINDER_COPIED = "当天提醒也已复制。"
    const val REMINDER_SKIPPED = "原来的日子开了当天提醒，但副本没有打开提醒。"
    const val NO_REMINDER = "原来的日子没有打开当天提醒，副本也没有提醒。"

    fun copyTitle(title: String): String {
        val trimmed = title.trim().ifBlank { "未命名日子" }
        val suffix = " $COPY_SUFFIX"
        val base = if (trimmed.length + suffix.length <= Limits.TITLE_MAX) {
            trimmed
        } else {
            trimmed.take((Limits.TITLE_MAX - suffix.length).coerceAtLeast(1))
        }
        return base + suffix
    }

    fun confirmation(copyTitle: String, reminderCopied: Boolean, originalHadReminder: Boolean): String {
        val reminder = when {
            originalHadReminder && reminderCopied -> REMINDER_COPIED
            originalHadReminder -> REMINDER_SKIPPED
            else -> NO_REMINDER
        }
        return "已复制倒数日「$copyTitle」。$ORIGINAL_STAYS $LOCAL_ONLY $reminder"
    }
}

data class CountdownDuplicateResult(
    val copy: app.superbook.notes.data.db.CountdownEntity,
    val reminderCopied: Boolean,
    val originalHadReminder: Boolean,
)
