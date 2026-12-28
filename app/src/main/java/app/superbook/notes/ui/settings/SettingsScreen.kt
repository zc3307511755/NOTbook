package app.superbook.notes.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.ui.theme.Papers
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onTrash: () -> Unit,
    onBackup: () -> Unit,
    onMigrate: () -> Unit,
) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    var lockDialog by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var tabError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("外观", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (id, label) ->
                    FilterChip(selected = settings.darkMode == id, onClick = { scope.launch { container.settings.setDarkMode(id) } }, label = { Text(label) })
                }
            }
            Text("默认纸张", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Papers.all.forEach { (id, name) ->
                    FilterChip(selected = settings.defaultPaper == id, onClick = { scope.launch { container.settings.setDefaultPaper(id) } }, label = { Text(name) })
                }
            }
            SettingSwitch("首行缩进", settings.indentFirstLine) { scope.launch { container.settings.setIndent(it) } }
            SettingSwitch("使用自定义签名", settings.useCustomSignature) { scope.launch { container.settings.setUseSignature(it) } }
            Text("主页栏目（至少保留一个）", style = MaterialTheme.typography.titleMedium)
            SettingSwitch("时间线", settings.showTimeline) { checked ->
                scope.launch {
                    runCatching { container.settings.setTabs(checked, settings.showNotebooks, settings.showCountdown) }
                        .onFailure { tabError = it.message }
                }
            }
            SettingSwitch("笔记本", settings.showNotebooks) { checked ->
                scope.launch {
                    runCatching { container.settings.setTabs(settings.showTimeline, checked, settings.showCountdown) }
                        .onFailure { tabError = it.message }
                }
            }
            SettingSwitch("倒数日", settings.showCountdown) { checked ->
                scope.launch {
                    runCatching { container.settings.setTabs(settings.showTimeline, settings.showNotebooks, checked) }
                        .onFailure { tabError = it.message }
                }
            }
            if (tabError != null) Text(tabError!!, color = MaterialTheme.colorScheme.error)
            SettingSwitch("每日写作提醒", settings.dailyReminderEnabled) { enabled ->
                scope.launch {
                    container.settings.setDailyReminder(enabled, settings.dailyReminderHour, settings.dailyReminderMinute)
                    val existing = container.repo.dailyReminder()
                    if (enabled) {
                        val reminder = ReminderEntity(
                            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
                            noteUuid = null,
                            type = ReminderTypes.DAILY_WRITE,
                            eventAt = ReminderMath.nextDaily(settings.dailyReminderHour, settings.dailyReminderMinute),
                            leadTimeMinutes = 0,
                            repeatRule = RepeatRules.DAILY,
                            enabled = true,
                            requestCode = ReminderMath.DAILY_REQUEST_CODE,
                            updatedAt = System.currentTimeMillis(),
                        )
                        container.repo.upsertReminder(reminder)
                        container.scheduler.schedule(reminder)
                    } else if (existing != null) {
                        container.repo.upsertReminder(existing.copy(enabled = false))
                        container.scheduler.cancel(existing.requestCode)
                    }
                }
            }
            TextButton(onClick = onTrash, modifier = Modifier.fillMaxWidth()) { Text("回收站") }
            TextButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("本地备份与恢复") }
            TextButton(onClick = onMigrate, modifier = Modifier.fillMaxWidth()) { Text("局域网迁移") }
            TextButton(onClick = { lockDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("应用密码锁") }
            Text("数据仅保存在本机，不含广告、统计或云同步。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (lockDialog) {
        AlertDialog(
            onDismissRequest = { lockDialog = false },
            title = { Text("应用密码锁") },
            text = {
                OutlinedTextField(pin, { pin = it }, label = { Text("新密码，留空则关闭") }, visualTransformation = PasswordVisualTransformation())
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (pin.isBlank()) container.settings.clearLock()
                        else {
                            val salt = CryptoEngine.newSalt()
                            val hash = CryptoEngine.hashPassword(pin.toCharArray(), salt)
                            container.settings.saveLock(
                                android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP),
                                android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP),
                            )
                        }
                        pin = ""
                        lockDialog = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { lockDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
