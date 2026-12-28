package app.superbook.notes.ui.countdown

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.domain.CountdownMath
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs

@Composable
fun CountdownScreen(container: AppContainer, focusId: String? = null) {
    val items by container.repo.countdowns().collectAsState(initial = emptyList())
    val listState = rememberLazyListState()
    var editing by remember { mutableStateOf<CountdownEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<CountdownEntity?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(focusId, items) {
        val index = items.indexOfFirst { it.uuid == focusId }
        if (index >= 0) listState.animateScrollToItem(index)
    }
    Column(Modifier.fillMaxSize()) {
        if (items.isEmpty()) {
            Column(Modifier.weight(1f).padding(32.dp), verticalArrangement = Arrangement.Center) {
                Text("还没有倒数日", style = MaterialTheme.typography.titleLarge)
                Text("记录生日、考试或纪念日。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.uuid }) { item ->
                    CountdownCard(
                        item,
                        focused = item.uuid == focusId,
                        onEdit = { editing = item },
                        onDelete = { confirmDelete = item },
                    )
                }
            }
        }
        Button(onClick = { creating = true }, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("添加日子") }
    }
    if (creating || editing != null) {
        CountdownEditor(container, existing = editing, onDismiss = {
            creating = false
            editing = null
        })
    }
    val pendingDelete = confirmDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除倒数日") },
            text = { Text("「${pendingDelete.title}」会从列表和小组件里去掉。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch { container.repo.deleteCountdown(pendingDelete.uuid) }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun CountdownCard(
    item: CountdownEntity,
    focused: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val days = CountdownMath.daysBetween(item.eventAt, System.currentTimeMillis(), item.countDown, item.repeatYearly)
    Card(
        Modifier.fillMaxWidth(),
        colors = if (focused) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Box {
            if (item.backgroundPath != null) {
                AsyncImage(model = File(item.backgroundPath), contentDescription = null, modifier = Modifier.fillMaxWidth().height(140.dp), contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(16.dp).clickable(onClick = onEdit)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    abs(days).toString() + when {
                        item.countDown && days < 0 -> " 天前"
                        item.countDown -> " 天后"
                        else -> " 天了"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(if (item.repeatYearly) "每年重复" else "不重复", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onDelete) { Text("删除") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountdownEditor(container: AppContainer, existing: CountdownEntity?, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var countDown by remember { mutableStateOf(existing?.countDown ?: true) }
    var yearly by remember { mutableStateOf(existing?.repeatYearly ?: false) }
    var bg by remember { mutableStateOf(existing?.backgroundPath) }
    var eventAt by remember {
        mutableLongStateOf(
            existing?.eventAt ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis,
        )
    }
    var showDate by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val file = File(container.files.countdownBg, "${UUID.randomUUID()}.jpg")
            scope.launch {
                runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        container.files.readUriCapped(uri, app.superbook.notes.domain.Limits.MAX_IMAGE_BYTES)
                    }
                }.onSuccess { bytes ->
                    file.writeBytes(bytes)
                    bg = file.absolutePath
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新的日子" else "编辑日子") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("名称") })
                TextButton(onClick = { showDate = true }) {
                    Text("日期 " + SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(eventAt)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("倒计时", modifier = Modifier.weight(1f))
                    Switch(countDown, { countDown = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("每年重复", modifier = Modifier.weight(1f))
                    Switch(yearly, { yearly = it })
                }
                FilterChip(selected = bg != null, onClick = { picker.launch("image/*") }, label = { Text(if (bg == null) "自定义背景" else "已选背景") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    container.repo.upsertCountdown(
                        CountdownEntity(
                            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
                            title = title.ifBlank { "未命名日子" },
                            eventAt = eventAt,
                            countDown = countDown,
                            repeatYearly = yearly,
                            backgroundPath = bg,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            pinned = existing?.pinned ?: false,
                        )
                    )
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
    if (showDate) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = eventAt)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        val local = Calendar.getInstance().apply { timeInMillis = eventAt }
                        local.set(Calendar.YEAR, utc.get(Calendar.YEAR))
                        local.set(Calendar.MONTH, utc.get(Calendar.MONTH))
                        local.set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
                        local.set(Calendar.HOUR_OF_DAY, 0)
                        local.set(Calendar.MINUTE, 0)
                        local.set(Calendar.SECOND, 0)
                        local.set(Calendar.MILLISECOND, 0)
                        eventAt = local.timeInMillis
                    }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(state = dateState) }
    }
}
