package app.superbook.notes.domain

object AccessibilityCopy {
    fun chipContentDescription(label: String, selected: Boolean): String =
        if (selected) "$label，已选中" else "$label，未选中"

    fun selectedCue(): String = "✓"
}
