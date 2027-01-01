package app.superbook.notes.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import app.superbook.notes.R
import app.superbook.notes.SuperbookApp
import app.superbook.notes.domain.NotesWidgetMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotesWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SuperbookApp
                val settings = app.container.settings.current()
                val dark = WidgetTheme.isDark(context, settings.darkMode)
                val appLocked = app.container.settings.lockEnabled() && !app.container.session.appUnlocked
                val notebooks = app.container.repo.allNotebooks()
                val unlocked = app.container.session.unlockedNotebookIds()
                val notes = app.container.repo.allNotes()
                appWidgetIds.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_notes)
                    WidgetTheme.applyNotes(views, dark)
                    val lines = listOf(R.id.widget_notes_line1, R.id.widget_notes_line2, R.id.widget_notes_line3)
                    views.setOnClickPendingIntent(R.id.widget_notes_root, openApp(context, id))
                    val selected = app.container.settings.notesChoiceFor(settings, id)
                    val notebookLocked = NotesWidgetMath.chosenNotebookLocked(selected, notebooks, unlocked)
                    val newNoteNotebook = if (appLocked) {
                        NotesWidgetMath.resolvedNotebookId(selected, notebooks).takeIf { it.isNotEmpty() }
                    } else {
                        NotesWidgetMath.notebookForNewNote(selected, notebooks, unlocked)
                    }
                    views.setTextViewText(R.id.widget_notes_new, NotesWidgetMath.NEW_NOTE)
                    views.setOnClickPendingIntent(
                        R.id.widget_notes_new,
                        openNewNote(context, id, newNoteNotebook),
                    )
                    val visible = if (appLocked || notebookLocked) {
                        emptyList()
                    } else {
                        WidgetNotes.pick(
                            NotesWidgetMath.notesForWidget(
                                notes = notes,
                                notebooks = notebooks,
                                selectedUuid = selected,
                                unlockedIds = unlocked,
                                appLocked = false,
                            ),
                        )
                    }
                    if (appLocked || notebookLocked) {
                        views.setTextViewText(R.id.widget_notes_line1, NotesWidgetMath.LOCKED)
                        views.setTextViewText(R.id.widget_notes_line2, "")
                        views.setTextViewText(R.id.widget_notes_line3, "")
                        lines.forEach { viewId ->
                            views.setOnClickPendingIntent(viewId, openApp(context, id))
                        }
                    } else if (visible.isEmpty()) {
                        views.setTextViewText(R.id.widget_notes_line1, "还没有笔记")
                        views.setTextViewText(R.id.widget_notes_line2, "")
                        views.setTextViewText(R.id.widget_notes_line3, "")
                        lines.forEach { viewId ->
                            views.setOnClickPendingIntent(viewId, openApp(context, id))
                        }
                    } else {
                        lines.forEachIndexed { index, viewId ->
                            val note = visible.getOrNull(index)
                            views.setTextViewText(viewId, note?.let { app.container.repo.displayTitle(it) }.orEmpty())
                            views.setOnClickPendingIntent(
                                viewId,
                                if (note != null) openNote(context, note.uuid) else openApp(context, id),
                            )
                        }
                    }
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SuperbookApp
                appWidgetIds.forEach { id ->
                    app.container.settings.clearNotesWidgetChoice(id)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
