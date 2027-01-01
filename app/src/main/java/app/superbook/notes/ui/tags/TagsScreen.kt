package app.superbook.notes.ui.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.launch

@Composable
fun TagsScreen(container: AppContainer, onBack: () -> Unit) {
    var tags by remember { mutableStateOf<List<TagEntity>>(emptyList()) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var renameId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun reload() {
        tags = container.repo.visibleTags()
    }
    LaunchedEffect(Unit) { reload() }
    SecondaryScaffold(
        title = "标签",
        onBack = onBack,
        actions = { TextButton(onClick = { creating = true; name = ""; error = null }) { Text("新建") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Text(
                "删除标签不会删除笔记。锁定笔记本中的标签不会显示。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            if (tags.isEmpty()) {
                EmptyStateMotion("还没有标签", "可以新建标签，再在笔记里选用。", Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tags, key = { it.uuid }) { tag ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
                            Row {
                                TextButton(onClick = { renameId = tag.uuid; name = tag.name; error = null }) { Text("重命名") }
                                TextButton(onClick = {
                                    scope.launch {
                                        container.repo.deleteTag(tag.uuid)
                                        reload()
                                    }
                                }) { Text("删除") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating || renameId != null) {
        AlertDialog(
            onDismissRequest = { creating = false; renameId = null },
            title = { Text(if (renameId == null) "新建标签" else "重命名标签") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") })
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching {
                            val id = renameId
                            if (id == null) container.repo.createTag(name) else container.repo.renameTag(id, name)
                        }.onSuccess {
                            creating = false
                            renameId = null
                            reload()
                        }.onFailure { error = it.message }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { creating = false; renameId = null }) { Text("取消") } },
        )
    }
}
