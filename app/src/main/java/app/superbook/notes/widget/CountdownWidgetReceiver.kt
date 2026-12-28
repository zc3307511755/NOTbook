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
import app.superbook.notes.domain.CountdownMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class CountdownWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SuperbookApp
                val item = app.container.repo.allCountdowns().minByOrNull { kotlin.math.abs(it.eventAt - System.currentTimeMillis()) }
                appWidgetIds.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_countdown)
                    if (item == null) {
                        views.setTextViewText(R.id.widget_countdown_title, "倒数日")
                        views.setTextViewText(R.id.widget_countdown_days, "—")
                        views.setTextViewText(R.id.widget_countdown_sub, "打开应用添加")
                    } else {
                        val days = CountdownMath.daysBetween(item.eventAt, System.currentTimeMillis(), item.countDown, item.repeatYearly)
                        views.setTextViewText(R.id.widget_countdown_title, item.title)
                        views.setTextViewText(R.id.widget_countdown_days, abs(days).toString())
                        views.setTextViewText(
                            R.id.widget_countdown_sub,
                            if (item.countDown) "天后" else "天了",
                        )
                    }
                    val open = PendingIntent.getActivity(
                        context,
                        40_000 + id,
                        Intent(context, MainActivity::class.java).apply { putExtra("open_countdown", true) },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    views.setOnClickPendingIntent(R.id.widget_countdown_root, open)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
