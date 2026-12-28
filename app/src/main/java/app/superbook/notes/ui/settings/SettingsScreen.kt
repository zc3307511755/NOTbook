package app.superbook.notes.ui.settings

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.ui.components.SettingsGroup
import app.superbook.notes.ui.components.SettingsRowDivider
import app.superbook.notes.ui.theme.Papers
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lockDialog by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var lockError by remember { mutableStateOf<String?>(null) }
    var lockEnabledNow by remember { mutableStateOf(false) }
    var timeoutChoice by remember { mutableIntStateOf(1) }
    var tabError by remember { mutableStateOf<String?>(null) }
    var showDailyTime by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsOn = remember(resumeTick) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val exactAllowed = remember(resumeTick) { container.scheduler.exactAlarmsAllowed() }
    LaunchedEffect(lockDialog) {
        if (!lockDialog) return@LaunchedEffect
        lockEnabledNow = container.settings.lockEnabled()
        timeoutChoice = container.settings.current().lockTimeoutMinutes
        lockError = null
        currentPin = ""
        pin = ""
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AppUpdateSection()

            SettingsGroup(title = "外观") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("显示模式", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.darkMode == id,
                                onClick = { scope.launch { container.settings.setDarkMode(id) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text("默认纸张", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Papers.all.forEach { (id, name) ->
                            FilterChip(
                                selected = settings.defaultPaper == id,
                                onClick = { scope.launch { container.settings.setDefaultPaper(id) } },
                                label = { Text(name) },
                            )
                        }
                    }
                }
            }

            SettingsGroup(title = "编辑与主页") {
                Column {
                    SettingSwitch("首行缩进", settings.indentFirstLine) { scope.launch { container.settings.setIndent(it) } }
                    SettingsRowDivider()
                    SettingSwitch("使用自定义签名", settings.useCustomSignature) { scope.launch { container.settings.setUseSignature(it) } }
                    SettingsRowDivider()
                    SettingSwitch("时间线", settings.showTimeline) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(checked, settings.showNotebooks, settings.showCountdown) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    SettingsRowDivider()
                    SettingSwitch("笔记本", settings.showNotebooks) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(settings.showTimeline, checked, settings.showCountdown) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    SettingsRowDivider()
                    SettingSwitch("倒数日", settings.showCountdown) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(settings.showTimeline, settings.showNotebooks, checked) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    if (tabError != null) {
                        Text(
                            tabError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            SettingsGroup(title = "提醒") {
                Column {
                    SettingSwitch("每日写作提醒", settings.dailyReminderEnabled) { enabled ->
                        scope.launch { applyDailyReminder(container, enabled, settings.dailyReminderHour, settings.dailyReminderMinute) }
                    }
                    if (settings.dailyReminderEnabled) {
                        TextButton(
                            onClick = { showDailyTime = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("提醒时间 %02d:%02d".format(settings.dailyReminderHour, settings.dailyReminderMinute))
                        }
                    }
                    if (!notificationsOn) {
                        Text(
                            "系统通知已关闭，提醒无法显示。",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        TextButton(onClick = {
                            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        }, modifier = Modifier.fillMaxWidth()) { Text("打开通知设置") }
                    }
                    if (!exactAllowed) {
                        Text(
                            "未允许精确闹钟，提醒可能被系统推迟。",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        TextButton(onClick = {
                            container.scheduler.exactAlarmSettingsIntent()?.let { context.startActivity(it) }
                        }, modifier = Modifier.fillMaxWidth()) { Text("允许精确提醒") }
                    }
                }
            }

            SettingsGroup(title = "数据与安全") {
                Column {
                    SettingsNavRow("回收站", onTrash)
                    SettingsRowDivider()
                    SettingsNavRow("本地备份与恢复", onBackup)
                    SettingsRowDivider()
                    SettingsNavRow("局域网迁移", onMigrate)
                    SettingsRowDivider()
                    SettingsNavRow("应用密码锁") { lockDialog = true }
                }
            }

            Text(
                "数据仅保存在本机，不含广告、统计或云同步。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }

    if (lockDialog) {
        AlertDialog(
            onDismissRequest = { lockDialog = false },
            title = { Text("应用密码锁") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("离开应用后，超过所选时间需要重新输入密码。")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "立即", 1 to "1 分钟", 5 to "5 分钟").forEach { (minutes, label) ->
                            FilterChip(selected = timeoutChoice == minutes, onClick = { timeoutChoice = minutes }, label = { Text(label) })
                        }
                    }
                    if (lockEnabledNow) {
                        OutlinedTextField(
                            currentPin,
                            { currentPin = it; lockError = null },
                            label = { Text("当前密码") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    OutlinedTextField(
                        pin,
                        { pin = it; lockError = null },
                        label = { Text(if (lockEnabledNow) "新密码，留空则关闭" else "密码至少 4 位") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (lockError != null) Text(lockError!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (lockEnabledNow) {
                            val material = container.settings.lockMaterial()
                            val salt = material?.first?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
                            val hash = material?.second?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
                            val ok = salt != null && hash != null &&
                                CryptoEngine.passwordMatches(currentPin.toCharArray(), salt, hash)
                            if (!ok) {
                                lockError = "当前密码不正确"
                                return@launch
                            }
                            if (pin.isBlank()) {
                                container.settings.clearLock()
                            } else if (pin.length < 4) {
                                lockError = "新密码至少 4 位"
                                return@launch
                            } else {
                                saveAppLock(container, pin)
                            }
                        } else if (pin.length < 4) {
                            lockError = "密码至少 4 位"
                            return@launch
                        } else {
                            saveAppLock(container, pin)
                        }
                        container.settings.setLockTimeout(timeoutChoice)
                        pin = ""
                        currentPin = ""
                        lockDialog = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { lockDialog = false }) { Text("取消") } },
        )
    }
    if (showDailyTime) {
        val timeState = rememberTimePickerState(
            initialHour = settings.dailyReminderHour,
            initialMinute = settings.dailyReminderMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showDailyTime = false },
            title = { Text("每日提醒时间") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val hour = timeState.hour
                    val minute = timeState.minute
                    showDailyTime = false
                    scope.launch { applyDailyReminder(container, true, hour, minute) }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showDailyTime = false }) { Text("取消") } },
        )
    }
}

private suspend fun saveAppLock(container: AppContainer, pin: String) {
    val salt = CryptoEngine.newSalt()
    val hash = CryptoEngine.hashPassword(pin.toCharArray(), salt)
    container.settings.saveLock(
        android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP),
        android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP),
    )
    container.session.unlockApp()
}

private suspend fun applyDailyReminder(container: AppContainer, enabled: Boolean, hour: Int, minute: Int) {
    container.settings.setDailyReminder(enabled, hour, minute)
    val existing = container.repo.dailyReminder()
    if (enabled) {
        val reminder = ReminderEntity(
            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
            noteUuid = null,
            type = ReminderTypes.DAILY_WRITE,
            eventAt = ReminderMath.nextDaily(hour, minute),
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.DAILY,
            enabled = true,
            requestCode = ReminderMath.DAILY_REQUEST_CODE,
            updatedAt = System.currentTimeMillis(),
        )
        container.repo.upsertReminder(reminder)
        container.scheduler.schedule(reminder)
    } else if (existing != null) {
        container.repo.upsertReminder(existing.copy(enabled = false, updatedAt = System.currentTimeMillis()))
        container.scheduler.cancel(existing.requestCode)
    }
}

@Composable
private fun SettingsNavRow(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}