package app.superbook.notes.ui.templates

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.TemplateDuplicate
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateExportItem
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TemplateListSortItem
import app.superbook.notes.domain.TemplateNameSearch
import app.superbook.notes.domain.TemplatePin
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TemplatesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onUse: (String) -> Unit,
) {
    val templates by container.repo.templates().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = TemplateListSort.normalize(settings.templateListSort)
    var creating by remember { mutableStateOf(false) }
    var renameId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var copiedName by remember { mutableStateOf<String?>(null) }
    var copiedBody by remember { mutableStateOf("") }
    var copyError by remember { mutableStateOf<String?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    val searching = query.isNotBlank()
    val searchedTemplates = TemplateNameSearch.filter(templates, query) { it.name }
    val visibleTemplates = remember(searchedTemplates, sort) {
        val arranged = TemplateListSort.arrange(
            searchedTemplates.mapIndexed { index, item ->
                TemplateListSortItem(
                    uuid = item.uuid,
                    name = item.name,
                    builtIn = item.builtIn,
                    savedIndex = index,
                    pinned = item.pinnedAt != null,
                )
            },
            sort,
        )
        val byId = searchedTemplates.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TemplateExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TemplateExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val exportItems = container.repo.allTemplates().map { item ->
                    TemplateExportItem(
                        name = item.name,
                        body = MarkdownCodec.exportDocument(NoteDocument.parse(item.bodyJson)),
                        builtIn = item.builtIn,
                    )
                }
                if (exportItems.isEmpty()) error(TemplateExport.EMPTY)
                val markdown = TemplateExport.markdown(exportItems)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(TemplateExport.WRITE_FAILED)
                }
                exportItems.size
            }.onSuccess { count ->
                exportStatus = "${TemplateExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportStatus = it.message ?: "无法导出模板"
            }
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TemplateImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_TEMPLATE_IMPORT_BYTES) error(TemplateImport.TOO_LARGE)
                val text = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_TEMPLATE_IMPORT_BYTES).toString(Charsets.UTF_8)
                }
                val parsed = TemplateImport.parse(text)
                if (parsed.items.isEmpty()) error(TemplateImport.EMPTY)
                val imported = container.repo.importTemplates(parsed.items)
                TemplateImport.resultMessage(imported, parsed.skipped)
            }.onSuccess { message ->
                importError = null
                importStatus = message
            }.onFailure {
                importStatus = null
                importError = it.message ?: TemplateImport.UNREADABLE
            }
        }
    }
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
            TextButton(
                onClick = {
                    scope.launch {
                        TemplateExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            exportStatus = message
                            return@launch
                        }
                        val count = container.repo.allTemplates().size
                        if (count <= 0) {
                            exportStatus = TemplateExport.EMPTY
                        } else {
                            exportPreview = TemplateExport.confirmBody(count)
                            exportConfirm = true
                        }
                    }
                },
            ) { Text(TemplateExport.ACTION) }
            Text(
                TemplateExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            if (exportStatus != null) {
                Text(
                    exportStatus!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            TextButton(
                onClick = {
                    scope.launch {
                        TemplateImport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            importError = message
                            importStatus = null
                            return@launch
                        }
                        importError = null
                        importPicker.launch(TemplateImport.PICKER_TYPES)
                    }
                },
            ) { Text(TemplateImport.ACTION) }
            Text(
                TemplateImport.NOTICE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            if (importStatus != null) {
                Text(
                    importStatus!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (importError != null) {
                Text(
                    importError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (copyError != null) {
                Text(
                    copyError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (pinError != null) {
                Text(
                    pinError!!,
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
            if (templates.isNotEmpty() || searching) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(TemplateListSort.SAVED, TemplateListSort.NAME).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = TemplateListSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setTemplateListSort(mode) } },
                            label = {
                                Text(if (selectedSort) "${AccessibilityCopy.selectedCue()} $label" else label)
                            },
                            leadingIcon = if (selectedSort) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            modifier = Modifier.semantics {
                                contentDescription = AccessibilityCopy.chipContentDescription("排序$label", selectedSort)
                                stateDescription = if (selectedSort) "已选中" else "未选中"
                            },
                        )
                    }
                }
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
                            buildString {
                                append(if (item.builtIn) "内置模板" else "自定义模板")
                                if (item.pinnedAt != null) {
                                    append(" · ")
                                    append(TemplatePin.PINNED)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { onUse(item.uuid) }) { Text("用此模板新建") }
                            TextButton(onClick = {
                                scope.launch {
                                    TemplatePin.refuseIfAppLocked(
                                        container.settings.lockEnabled(),
                                        container.session.appUnlocked,
                                    )?.let { message ->
                                        pinError = message
                                        return@launch
                                    }
                                    runCatching { container.repo.pinTemplate(item.uuid, item.pinnedAt == null) }
                                        .onSuccess { pinError = null }
                                        .onFailure { pinError = it.message ?: "无法更新模板置顶" }
                                }
                            }) { Text(TemplatePin.actionLabel(item.pinnedAt != null)) }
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
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(TemplateExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(TemplateExport.FILE_NAME)
                }) { Text(TemplateExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}
