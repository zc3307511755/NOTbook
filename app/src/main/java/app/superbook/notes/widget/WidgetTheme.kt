package app.superbook.notes.widget

import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import app.superbook.notes.R

object WidgetTheme {
    fun isDark(context: Context, darkMode: String): Boolean = when (darkMode) {
        "dark" -> true
        "light" -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun applyNotes(views: RemoteViews, dark: Boolean) {
        val bg = if (dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
        val title = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        val body = if (dark) 0xFFD1D1D6.toInt() else 0xFF3A3A3C.toInt()
        views.setInt(R.id.widget_notes_root, "setBackgroundColor", bg)
        views.setTextColor(R.id.widget_notes_line1, title)
        views.setTextColor(R.id.widget_notes_line2, body)
        views.setTextColor(R.id.widget_notes_line3, body)
        views.setTextColor(R.id.widget_notes_new, title)
    }

    fun applyCountdown(views: RemoteViews, dark: Boolean) {
        val bg = if (dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
        val title = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        val body = if (dark) 0xFFD1D1D6.toInt() else 0xFF3A3A3C.toInt()
        views.setInt(R.id.widget_countdown_root, "setBackgroundColor", bg)
        views.setTextColor(R.id.widget_countdown_title, title)
        views.setTextColor(R.id.widget_countdown_days, title)
        views.setTextColor(R.id.widget_countdown_sub, body)
    }
}
