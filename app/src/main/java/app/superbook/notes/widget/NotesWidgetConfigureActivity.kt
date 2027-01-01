package app.superbook.notes.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import app.superbook.notes.SuperbookApp
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.NotesWidgetMath
import app.superbook.notes.ui.theme.SuperbookTheme
import kotlinx.coroutines.launch

class NotesWidgetConfigureActivity : FragmentActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        enableEdgeToEdge()
        val app = application as SuperbookApp
        setContent {
            val scope = rememberCoroutineScope()
            var settings by remember { mutableStateOf(AppSettings()) }
            var items by remember { mutableStateOf(emptyList<NotebookEntity>()) }
            var locked by remember { mutableStateOf(false) }
            var choice by remember { mutableStateOf(NotesWidgetMath.AUTO) }
            LaunchedEffect(Unit) {
                settings = app.container.settings.current()
                locked = app.container.settings.lockEnabled() && !app.container.session.appUnlocked
                items = if (locked) {
                    emptyList()
                } else {
                    app.container.repo.allNotebooks()
                        .filter { it.deletedAt == null }
                        .sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
                }
                choice = app.container.settings.notesChoiceFor(settings, appWidgetId)
            }
            SuperbookTheme(settings.darkMode) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("笔记小部件", style = MaterialTheme.typography.headlineSmall)
                    if (locked) {
                        Text("应用已锁定。解锁后才能选择小部件显示的笔记本。锁定期间小部件只显示已锁定。")
                    } else {
                        Text("选择这个小部件要显示的一个笔记本。不选时，会先显示置顶笔记，再显示最近更新的笔记。归档和回收站里的笔记不会出现。锁定的笔记本未解锁时，小部件只显示已锁定，不会露出笔记标题。")
                        FilterChip(
                            selected = choice.isEmpty(),
                            onClick = { choice = NotesWidgetMath.AUTO },
                            label = { Text("自动选择") },
                        )
                        items.forEach { item ->
                            FilterChip(
                                selected = choice == item.uuid,
                                onClick = { choice = item.uuid },
                                label = { Text(item.name.ifBlank { "未命名笔记本" }) },
                            )
                        }
                        if (items.isEmpty()) {
                            Text("还没有笔记本。保存后小部件会按原来的方式显示笔记。")
                        }
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                if (!locked) {
                                    app.container.settings.setNotesWidgetChoice(appWidgetId, choice)
                                    app.container.refreshWidgets()
                                }
                                val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (locked) "关闭" else "保存") }
                    TextButton(
                        onClick = { finish() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("取消") }
                }
            }
        }
    }
}
