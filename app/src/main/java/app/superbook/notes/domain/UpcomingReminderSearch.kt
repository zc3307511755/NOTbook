package app.superbook.notes.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object UpcomingReminderSearch {
    const val PLACEHOLDER = "搜索提醒标题或时间"
    const val EMPTY_TITLE = "没有找到匹配的提醒"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看即将到来的提醒。这次搜索只匹配允许看到的提醒标题和显示的时间，不会代替主页的笔记搜索。"
    const val CLEAR = "清除搜索"

    fun timeText(fireAt: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
        fmt.timeZone = zone
        return fmt.format(Date(fireAt))
    }

    fun visibleTitle(item: UpcomingReminderItem): String = item.title

    fun matches(item: UpcomingReminderItem, query: String, timeText: String = timeText(item.fireAt)): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        val title = visibleTitle(item)
        return title.contains(needle, ignoreCase = true) || timeText.contains(needle, ignoreCase = true)
    }

    fun filter(items: List<UpcomingReminderItem>, query: String, zone: TimeZone = TimeZone.getDefault()): List<UpcomingReminderItem> =
        items.filter { matches(it, query, timeText(it.fireAt, zone)) }
}
