package app.superbook.notes.ui.tags

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.TagColors
import app.superbook.notes.domain.TagDuplicate
import app.superbook.notes.domain.TagExport
import app.superbook.notes.domain.TagImport
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagListSortItem
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.UnusedTags
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.components.TagChip
import app.superbook.notes.ui.components.TagColorDot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsScreen(container: AppContainer, onBack: () -> Unit, onOpenTag: (String) -> Unit) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sessionRev by container.session.revision.collectAsState()
    val sort = TagListSort.normalize(settings.tagListSort)
    var tags by remember { mutableStateOf<List<TagEntity>>(emptyList()) }
    var counts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var renameId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var copyStatus by remember { mutableStateOf<String?>(null) }
    var copyError by remember { mutableStateOf<String?>(null) }
    var unusedConfirm by remember { mutableStateOf(false) }
    var unusedPreview by remember { mutableStateOf("") }
    var unusedStatus by remember { mutableStateOf<String?>(null) }
    var unusedError by remember { mutableStateOf<String?>(null) }
    val searching = query.isNotBlank()
    val searchedTags = TagNameSearch.filter(tags, query) { it.name }
    val visibleTags = remember(searchedTags, counts, sort) {
        val arranged = TagListSort.arrange(
            searchedTags.map { tag ->
                TagListSortItem(
                    uuid = tag.uuid,
                    name = tag.name,
                    visibleCount = counts[tag.uuid] ?: 0,
                )
            },
            sort,
        )
        val byId = searchedTags.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val noSearchHits = searching && visibleTags.isEmpty() && tags.isNotEmpty()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    suspend fun reload() {
        tags = container.repo.visibleTags()
        counts = container.repo.visibleTagNoteCounts()
    }
    LaunchedEffect(sessionRev) { reload() }
    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TagExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TagExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val exportItems = container.repo.visibleTagExportItems()
                if (exportItems.isEmpty()) error(TagExport.EMPTY)
                val markdown = TagExport.markdown(exportItems)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(TagExport.WRITE_FAILED)
                }
                exportItems.size
            }.onSuccess { count ->
                exportStatus = "${TagExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportStatus = it.message ?: "无法导出标签"
            }
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TagImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_TAG_IMPORT_BYTES) error(TagImport.TOO_LARGE)
                val text = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_TAG_IMPORT_BYTES).toString(Charsets.UTF_8)
                }
                val parsed = TagImport.parse(text)
                if (parsed.items.isEmpty()) error(TagImport.EMPTY)
                val result = container.repo.importTags(parsed.items)
                if (result.imported <= 0) error(TagImport.EMPTY)
                reload()
                TagImport.resultMessage(result.imported, parsed.skipped, result.skippedExisting)
            }.onSuccess { message ->
                importError = null
                importStatus = message
            }.onFailure {
                importStatus = null
                importError = it.message ?: TagImport.UNREADABLE
            }
        }
    }
    SecondaryScaffold(
        title = "标签",
        onBack = onBack,
        actions = { TextButton(onClick = { creating = true; name = ""; error = null }) { Text("新建") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Text(
                "删除标签不会删除笔记。锁定笔记本中的标签不会显示。${TagColors.HINT}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            TextButton(
                onClick = {
                    scope.launch {
                        TagExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            exportStatus = message
                            return@launch
                        }
                        val count = container.repo.visibleTagExportItems().size
                        if (count <= 0) {
                            exportStatus = TagExport.EMPTY
                        } else {
                            exportPreview = TagExport.confirmBody(count)
                            exportConfirm = true
                        }
                    }
                },
            ) { Text(TagExport.ACTION) }
            Text(
                TagExport.notice(),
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
                        TagImport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            importError = message
                            importStatus = null
                            return@launch
                        }
                        importError = null
                        importPicker.launch(TagImport.PICKER_TYPES)
                    }
                },
            ) { Text(TagImport.ACTION) }
            Text(
                TagImport.NOTICE,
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
            if (copyStatus != null) {
                Text(
                    copyStatus!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (copyError != null) {
                Text(
                    copyError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            TextButton(
                onClick = {
                    scope.launch {
                        UnusedTags.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            unusedError = message
                            unusedStatus = null
                            return@launch
                        }
                        val count = container.repo.unusedTagCount()
                        if (count <= 0) {
                            unusedError = null
                            unusedStatus = UnusedTags.EMPTY
                        } else {
                            unusedError = null
                            unusedPreview = UnusedTags.confirmBody(count)
                            unusedConfirm = true
                        }
                    }
                },
            ) { Text(UnusedTags.ACTION) }
            Text(
                UnusedTags.KEEP_NOTES,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            if (unusedStatus != null) {
                Text(
                    unusedStatus!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (unusedError != null) {
                Text(
                    unusedError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            if (tags.isNotEmpty() || searching) {
                SearchBarField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = TagNameSearch.PLACEHOLDER,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                if (searching) {
                    TextButton(onClick = { query = "" }) { Text(TagNameSearch.CLEAR) }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(TagListSort.NAME, TagListSort.COUNT).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = TagListSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setTagListSort(mode) } },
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
            if (tags.isEmpty() && !searching) {
                EmptyStateMotion("还没有标签", "可以新建标签，再在笔记里选用。", Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(TagNameSearch.EMPTY_TITLE, TagNameSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(TagNameSearch.CLEAR) }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibleTags, key = { it.uuid }) { tag ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TagChip(
                                    name = tag.name,
                                    colorId = tag.color,
                                    onClick = { onOpenTag(tag.uuid) },
                                )
                                Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            TagDuplicate.refuseIfAppLocked(
                                                container.settings.lockEnabled(),
                                                container.session.appUnlocked,
                                            )?.let { message ->
                                                copyError = message
                                                copyStatus = null
                                                return@launch
                                            }
                                            runCatching { container.repo.duplicateTag(tag.uuid) }
                                                .onSuccess { copy ->
                                                    copyError = null
                                                    copyStatus = TagDuplicate.confirmation(copy.name)
                                                    reload()
                                                }
                                                .onFailure { copyError = it.message ?: "无法复制标签" }
                                        }
                                    }) { Text(TagDuplicate.ACTION) }
                                    TextButton(onClick = { renameId = tag.uuid; name = tag.name; error = null }) { Text("重命名") }
                                    TextButton(onClick = {
                                        scope.launch {
                                            container.repo.deleteTag(tag.uuid)
                                            reload()
                                        }
                                    }) { Text("删除") }
                                }
                            }
                            Text(
                                TagListSort.countLabel(counts[tag.uuid] ?: 0),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(TagColors.PICK, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TagColorDot(
                                    colorId = null,
                                    selected = tag.color.isNullOrBlank(),
                                    onClick = {
                                        scope.launch {
                                            container.repo.setTagColor(tag.uuid, null)
                                            reload()
                                        }
                                    },
                                )
                                TagColors.palette.forEach { option ->
                                    TagColorDot(
                                        colorId = option.id,
                                        selected = tag.color == option.id,
                                        onClick = {
                                            scope.launch {
                                                container.repo.setTagColor(tag.uuid, option.id)
                                                reload()
                                            }
                                        },
                                    )
                                }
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
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(TagExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(TagExport.FILE_NAME)
                }) { Text(TagExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
    if (unusedConfirm) {
        AlertDialog(
            onDismissRequest = { unusedConfirm = false },
            title = { Text(UnusedTags.ACTION) },
            text = { Text(unusedPreview) },
            confirmButton = {
                TextButton(onClick = {
                    unusedConfirm = false
                    scope.launch {
                        UnusedTags.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            unusedError = message
                            unusedStatus = null
                            return@launch
                        }
                        runCatching { container.repo.deleteUnusedTags() }
                            .onSuccess { count ->
                                unusedError = null
                                unusedStatus = if (count <= 0) UnusedTags.EMPTY else UnusedTags.successMessage(count)
                                reload()
                            }
                            .onFailure { unusedError = it.message ?: "无法删除未使用的标签" }
                    }
                }) { Text(UnusedTags.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { unusedConfirm = false }) { Text("取消") } },
        )
    }
}
