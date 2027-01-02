package app.superbook.notes.domain

import java.util.TimeZone

data class UpcomingReminderExportItem(
    val timeText: String,
    val title: String,
    val titleHidden: Boolean,
)

data class UpcomingReminderExportPlan(
    val items: List<UpcomingReminderExportItem>,
) {
    val exported: Int get() = items.size
}

object UpcomingReminderExport {
    const val ACTION = "导出即将到来的提醒"
    const val FILE_NAME = "superbook-upcoming-reminders.md"
    const val MIME = "text/markdown"
    const val EMPTY = "还没有即将到来的提醒，没有写出文件。"
    const val NOT_BACKUP = "这个文件不是加密备份，其中的提醒时间和标题不再受应用内加密保护。"
    const val LOCAL_ONLY = "导出只在本机进行，不会上传提醒。"
    const val LOCKED_APP = "请先解锁后再导出即将到来的提醒"
    const val CONFIRM = "选择保存位置"
    const val SUCCESS = "已导出即将到来的提醒。这不是加密备份。"
    const val WRITE_FAILED = "无法写入所选位置"
    const val VISIBLE_ONLY = "只导出列表上显示的提醒时间和当前允许看到的标题。标题被隐藏时写入屏幕上的通用名称，不会写入隐藏的真实标题。每日写作提醒如果列在列表上，也会写入。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun notice(): String = "$NOT_BACKUP $LOCAL_ONLY $VISIBLE_ONLY"

    fun confirmBody(count: Int): String = buildString {
        append("将导出 $count 条即将到来的提醒的时间和当前允许看到的标题。")
        append('\n')
        append(VISIBLE_ONLY)
        append('\n')
        append(NOT_BACKUP)
        append('\n')
        append(LOCAL_ONLY)
    }

    fun resultMessage(exported: Int): String {
        if (exported <= 0) return EMPTY
        return "已导出 $exported 条即将到来的提醒。这不是加密备份。"
    }

    fun itemsFrom(
        listed: List<UpcomingReminderItem>,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<UpcomingReminderExportItem> = listed.map { item ->
        UpcomingReminderExportItem(
            timeText = UpcomingReminderSearch.timeText(item.fireAt, zone),
            title = visibleExportTitle(item),
            titleHidden = item.titleHidden,
        )
    }

    fun visibleExportTitle(item: UpcomingReminderItem): String {
        if (!item.titleHidden) return item.title.trim().ifBlank { genericTitle(item.kind) }
        return genericTitle(item.kind)
    }

    fun genericTitle(kind: UpcomingReminderKind): String = when (kind) {
        UpcomingReminderKind.NOTE -> UpcomingReminders.GENERIC_NOTE
        UpcomingReminderKind.COUNTDOWN -> UpcomingReminders.GENERIC_COUNTDOWN
        UpcomingReminderKind.DAILY -> UpcomingReminders.DAILY_TITLE
    }

    fun markdown(items: List<UpcomingReminderExportItem>): String = buildString {
        appendLine("# Superbook 即将到来的提醒")
        appendLine()
        appendLine(NOT_BACKUP)
        appendLine(LOCAL_ONLY)
        appendLine(VISIBLE_ONLY)
        appendLine()
        if (items.isEmpty()) {
            appendLine("还没有即将到来的提醒。")
        } else {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
                appendLine("## ${item.title.trim().ifBlank { UpcomingReminders.GENERIC_NOTE }}")
                appendLine()
                appendLine("时间：${item.timeText}")
                appendLine()
            }
        }
    }
}
