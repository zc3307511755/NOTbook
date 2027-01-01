package app.superbook.notes.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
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
                val settings = app.container.settings.current()
                val dark = WidgetTheme.isDark(context, settings.darkMode)
                val appLocked = app.container.settings.lockEnabled() && !app.container.session.appUnlocked
                val now = System.currentTimeMillis()
                val all = app.container.repo.allCountdowns()
                fun nextAt(item: app.superbook.notes.data.db.CountdownEntity): Long {
                    return if (item.repeatYearly) {
                        CountdownMath.nextYearly(item.eventAt, now, item.countDown)
                    } else {
                        item.eventAt
                    }
                }
                val today = CountdownMath.startOfDay(now)
                val pinned = all.filter { it.pinned }
                val item = pinned.filter { nextAt(it) >= today }.minByOrNull { nextAt(it) }
                    ?: pinned.maxByOrNull { nextAt(it) }
                    ?: all.filter { nextAt(it) >= today }.minByOrNull { nextAt(it) }
                    ?: all.maxByOrNull { nextAt(it) }
                appWidgetIds.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_countdown)
                    WidgetTheme.applyCountdown(views, dark)
                    if (appLocked) {
                        views.setTextViewText(R.id.widget_countdown_title, "已锁定")
                        views.setTextViewText(R.id.widget_countdown_days, "—")
                        views.setTextViewText(R.id.widget_countdown_sub, "打开应用解锁")
                    } else if (item == null) {
                        views.setTextViewText(R.id.widget_countdown_title, "倒数日")
                        views.setTextViewText(R.id.widget_countdown_days, "—")
                        views.setTextViewText(R.id.widget_countdown_sub, "打开应用添加")
                    } else {
                        val days = CountdownMath.daysBetween(item.eventAt, System.currentTimeMillis(), item.countDown, item.repeatYearly)
                        views.setTextViewText(R.id.widget_countdown_title, item.title)
                        views.setTextViewText(R.id.widget_countdown_days, abs(days).toString())
                        views.setTextViewText(
                            R.id.widget_countdown_sub,
                            when {
                                item.countDown && days < 0 -> "天前"
                                item.countDown -> "天后"
                                else -> "天了"
                            },
                        )
                    }
                    views.setOnClickPendingIntent(
                        R.id.widget_countdown_root,
                        openCountdown(context, if (appLocked) null else item?.uuid),
                    )
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
