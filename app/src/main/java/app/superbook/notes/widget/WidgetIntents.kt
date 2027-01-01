package app.superbook.notes.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.superbook.notes.MainActivity

internal fun openApp(context: Context, requestCode: Int): PendingIntent {
    return pending(context, requestCode, Intent(context, MainActivity::class.java))
}

internal fun openNewNote(context: Context, widgetId: Int, notebookUuid: String?): PendingIntent {
    val uri = buildString {
        append("superbook://note/new?from=widget")
        if (!notebookUuid.isNullOrBlank()) {
            append("&notebook=")
            append(Uri.encode(notebookUuid))
        }
    }
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(uri)
        putExtra("new_note", true)
        if (!notebookUuid.isNullOrBlank()) putExtra("notebook_uuid", notebookUuid)
    }
    return pending(context, ("new-note:$widgetId").hashCode(), intent)
}

internal fun openNote(context: Context, noteId: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse("superbook://note/$noteId")
        putExtra("note_uuid", noteId)
    }
    return pending(context, noteId.hashCode(), intent)
}

internal fun openCountdown(context: Context, countdownId: String?): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        if (countdownId.isNullOrBlank()) {
            data = Uri.parse("superbook://countdown/list")
            putExtra("open_countdown", true)
        } else {
            data = Uri.parse("superbook://countdown/$countdownId")
            putExtra("countdown_uuid", countdownId)
        }
    }
    return pending(context, ("countdown:" + (countdownId ?: "list")).hashCode(), intent)
}

private fun pending(context: Context, requestCode: Int, intent: Intent): PendingIntent {
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
