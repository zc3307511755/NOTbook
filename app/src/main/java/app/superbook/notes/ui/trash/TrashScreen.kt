package app.superbook.notes.ui.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.Limits
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(container: AppContainer, onBack: () -> Unit) {
    val notes by container.repo.trash().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmId by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("回收站") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "删除的笔记会保留 ${Limits.TRASH_RETENTION_DAYS} 天。提醒会先停掉，恢复笔记时再安排。锁定笔记本里的笔记要先解锁才能看到。",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (notes.isEmpty()) {
                EmptyStateMotion("回收站是空的", "删除的笔记会在这里保留一段时间。", Modifier.weight(1f))
            } else LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(notes, key = { it.uuid }) { note ->
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(container.repo.displayTitle(note), style = MaterialTheme.typography.titleMedium)
                            note.deletedAt?.let { deletedAt ->
                                Text(
                                    "删除于 " + SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(deletedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row {
                                TextButton(onClick = { scope.launch { container.restoreNote(note.uuid) } }) { Text("恢复") }
                                TextButton(onClick = { confirmId = note.uuid }) { Text("彻底删除") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmId != null) {
        AlertDialog(
            onDismissRequest = { confirmId = null },
            title = { Text("彻底删除") },
            text = { Text("这条笔记和它的附件会被立即删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val id = confirmId
                    confirmId = null
                    if (id != null) scope.launch { container.permanentlyDelete(id) }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmId = null }) { Text("取消") } },
        )
    }
}
