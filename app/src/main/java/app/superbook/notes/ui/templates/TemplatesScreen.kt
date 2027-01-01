package app.superbook.notes.ui.templates

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.launch

@Composable
fun TemplatesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onUse: (String) -> Unit,
) {
    val templates by container.repo.templates().collectAsState(initial = emptyList())
    var creating by remember { mutableStateOf(false) }
    var renameId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var copiedName by remember { mutableStateOf<String?>(null) }
    var copiedBody by remember { mutableStateOf("") }
    var copyError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val visibleTemplates = TemplateNameSearch.filter(templates, query) { it.name }
    val scope = rememberCoroutineScope()
    SecondaryScaffold(
        title = "模板",
        onBack = onBack,
        actions = { TextButton(onClick = { creating = true; name = ""; body = "" }) { Text("新建") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Text(
                "模板只用来初始化新笔记，不会改写已有笔记。模板只保存在本机，并会写入备份。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (copyError != null) {
                Text(
                    copyError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = TemplateNameSearch.PLACEHOLDER,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            if (searching) {
                TextButton(onClick = { query = "" }) { Text(TemplateNameSearch.CLEAR) }
            }
            if (searching && visibleTemplates.isEmpty()) {
                EmptyStateMotion(
                    TemplateNameSearch.EMPTY_TITLE,
                    TemplateNameSearch.EMPTY_BODY,
                    Modifier.weight(1f),
                )
                TextButton(onClick = { query = "" }) { Text(TemplateNameSearch.CLEAR) }
            } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleTemplates, key = { it.uuid }) { item ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (item.builtIn) "内置模板" else "自定义模板",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { onUse(item.uuid) }) { Text("用此模板新建") }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { container.repo.duplicateTemplate(item.uuid) }
                                        .onSuccess { copy ->
                                            copyError = null
                                            copiedName = copy.name
                                            copiedBody = runCatching {
                                                NoteDocument.parse(copy.bodyJson).plainText()
                                            }.getOrDefault("")
                                        }
                                        .onFailure { copyError = it.message ?: "无法复制模板" }
                                }
                            }) { Text(TemplateDuplicate.ACTION) }
                            TextButton(onClick = { renameId = item.uuid; name = item.name }) { Text("重命名") }
                            TextButton(onClick = { scope.launch { container.repo.deleteTemplate(item.uuid) } }) { Text("删除") }
                        }
                    }
                }
            }
            }
        }
    }
    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("新建模板") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("初始正文") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val doc = NoteDocument(listOf(NoteBlock.Paragraph(text = body.ifBlank { name })))
                        container.repo.createTemplate(name, doc)
                        creating = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("取消") } },
        )
    }
    if (renameId != null) {
        AlertDialog(
            onDismissRequest = { renameId = null },
            title = { Text("重命名模板") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repo.renameTemplate(renameId!!, name)
                        renameId = null
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameId = null }) { Text("取消") } },
        )
    }
    val shownCopy = copiedName
    if (shownCopy != null) {
        AlertDialog(
            onDismissRequest = { copiedName = null },
            title = { Text(TemplateDuplicate.ACTION) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(TemplateDuplicate.confirmation(shownCopy))
                    Text(shownCopy, style = MaterialTheme.typography.titleMedium)
                    if (copiedBody.isNotBlank()) {
                        Text(copiedBody.take(400), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { copiedName = null }) { Text("完成") } },
        )
    }
}
