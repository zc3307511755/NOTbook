package app.superbook.notes.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.superbook.notes.MainActivity
import app.superbook.notes.R
import app.superbook.notes.SuperbookApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotesWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SuperbookApp
                val notes = app.container.repo.allNotes()
                    .filter { it.deletedAt == null && !it.encrypted }
                    .sortedByDescending { it.updatedAt }
                    .take(3)
                appWidgetIds.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_notes)
                    val lines = listOf(R.id.widget_notes_line1, R.id.widget_notes_line2, R.id.widget_notes_line3)
                    if (notes.isEmpty()) {
                        views.setTextViewText(R.id.widget_notes_line1, "还没有笔记")
                        views.setTextViewText(R.id.widget_notes_line2, "")
                        views.setTextViewText(R.id.widget_notes_line3, "")
                    } else {
                        lines.forEachIndexed { index, viewId ->
                            views.setTextViewText(viewId, notes.getOrNull(index)?.title ?: "")
                        }
                    }
                    val open = PendingIntent.getActivity(
                        context,
                        id,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    views.setOnClickPendingIntent(R.id.widget_notes_root, open)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
