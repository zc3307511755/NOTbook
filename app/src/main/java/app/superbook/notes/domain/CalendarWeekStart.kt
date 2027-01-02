package app.superbook.notes.domain

object CalendarWeekStart {
    const val DEFAULT = "monday"
    const val MONDAY = "monday"
    const val SUNDAY = "sunday"
    const val TITLE = "一周从哪天开始"
    const val HINT = "默认从周一开始，也就是当前日历。改成周日后，日历表头和日期格子会从周日开始。这项选择只留在这台手机。"

    fun normalize(value: String?): String = if (value == SUNDAY) SUNDAY else MONDAY

    fun label(value: String?): String = if (normalize(value) == SUNDAY) "周日" else "周一"

    fun headerLabels(value: String?): List<String> =
        if (normalize(value) == SUNDAY) {
            listOf("日", "一", "二", "三", "四", "五", "六")
        } else {
            listOf("一", "二", "三", "四", "五", "六", "日")
        }
}
