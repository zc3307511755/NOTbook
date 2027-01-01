package app.superbook.notes.domain

import app.superbook.notes.data.db.CountdownEntity

object CountdownWidgetMath {
    const val AUTO = ""

    fun normalizeChoice(raw: String?): String = raw?.trim().orEmpty()

    fun pick(
        items: List<CountdownEntity>,
        selectedUuid: String?,
        now: Long,
    ): CountdownEntity? {
        val chosen = normalizeChoice(selectedUuid)
        if (chosen.isNotEmpty()) {
            items.firstOrNull { it.uuid == chosen }?.let { return it }
        }
        return pickAutomatic(items, now)
    }

    fun pickAutomatic(items: List<CountdownEntity>, now: Long): CountdownEntity? {
        if (items.isEmpty()) return null
        fun nextAt(item: CountdownEntity): Long {
            return if (item.repeatYearly) {
                CountdownMath.nextYearly(item.eventAt, now, item.countDown)
            } else {
                item.eventAt
            }
        }
        val today = CountdownMath.startOfDay(now)
        val pinned = items.filter { it.pinned }
        return pinned.filter { nextAt(it) >= today }.minByOrNull { nextAt(it) }
            ?: pinned.maxByOrNull { nextAt(it) }
            ?: items.filter { nextAt(it) >= today }.minByOrNull { nextAt(it) }
            ?: items.maxByOrNull { nextAt(it) }
    }

    fun choiceForWidget(perWidget: String?, fallback: String?): String {
        val widgetChoice = normalizeChoice(perWidget)
        if (widgetChoice.isNotEmpty()) return widgetChoice
        return normalizeChoice(fallback)
    }
}
