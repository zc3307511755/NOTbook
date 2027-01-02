package app.superbook.notes.domain

data class CalendarMonthJumpTarget(
    val year: Int,
    val month: Int,
    val selectedDay: Int,
)

object CalendarMonthJump {
    const val ACTION = "跳到某月"
    const val YEAR_LABEL = "年份"
    const val MONTH_LABEL = "月份"
    const val CONFIRM = "确定"
    const val CANCEL = "取消"
    const val INVALID = "请选择有效的年份和月份。当前月份没有改动。"
    const val MIN_YEAR = 1
    const val MAX_YEAR = 9999

    fun parseYear(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val year = text.toIntOrNull() ?: return null
        return year.takeIf { it in MIN_YEAR..MAX_YEAR }
    }

    fun parseMonth(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val month = text.toIntOrNull() ?: return null
        return month.takeIf { it in 1..12 }
    }

    fun parse(yearRaw: String?, monthRaw: String?): Pair<Int, Int>? {
        val year = parseYear(yearRaw) ?: return null
        val month = parseMonth(monthRaw) ?: return null
        return year to month
    }

    fun selectedDay(year: Int, month: Int, today: CalendarToday): Int =
        if (year == today.year && month == today.month) today.day else 1

    fun apply(
        yearRaw: String?,
        monthRaw: String?,
        today: CalendarToday,
        cancelled: Boolean = false,
    ): CalendarMonthJumpTarget? {
        if (cancelled) return null
        val parsed = parse(yearRaw, monthRaw) ?: return null
        return CalendarMonthJumpTarget(
            year = parsed.first,
            month = parsed.second,
            selectedDay = selectedDay(parsed.first, parsed.second, today),
        )
    }
}
