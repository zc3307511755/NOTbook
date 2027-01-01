package app.superbook.notes.domain

object LastMainTab {
    const val TIMELINE = "timeline"
    const val NOTEBOOKS = "notebooks"
    const val COUNTDOWN = "countdown"

    fun normalize(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        return when (value) {
            TIMELINE, NOTEBOOKS -> value
            else -> null
        }
    }

    fun shouldRemember(tab: String): Boolean = tab == TIMELINE || tab == NOTEBOOKS

    fun resolve(remembered: String?, visibleTabs: List<String>): String {
        val fallback = visibleTabs.firstOrNull() ?: TIMELINE
        val tab = normalize(remembered) ?: return fallback
        return if (tab in visibleTabs) tab else fallback
    }
}
