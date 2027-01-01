package app.superbook.notes.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.DefaultNewNoteNotebook
import app.superbook.notes.domain.FileOpenIntake
import app.superbook.notes.domain.LastMainTab
import app.superbook.notes.domain.LocalBackupNotice
import app.superbook.notes.domain.ShareIntake
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.share.FileOpenImporter
import app.superbook.notes.share.ShareImporter
import app.superbook.notes.ui.theme.LocalListDensity
import app.superbook.notes.ui.theme.LocalListTextSize
import app.superbook.notes.ui.account.AccountScreen
import app.superbook.notes.ui.archive.ArchiveScreen
import app.superbook.notes.ui.backup.BackupScreen
import app.superbook.notes.ui.calendar.CalendarScreen
import app.superbook.notes.ui.countdown.CountdownScreen
import app.superbook.notes.ui.editor.EditorScreen
import app.superbook.notes.ui.favorites.FavoritesScreen
import app.superbook.notes.ui.home.NotebookNotesScreen
import app.superbook.notes.ui.home.NotebooksScreen
import app.superbook.notes.ui.home.TimelineScreen
import app.superbook.notes.ui.recent.RecentOpenScreen
import app.superbook.notes.ui.components.AppWallpaperLayer
import app.superbook.notes.ui.components.LocalBackupNoticeBanner
import app.superbook.notes.ui.components.HomeActionRow
import app.superbook.notes.ui.components.HomeBottomBar
import app.superbook.notes.ui.components.LargeScreenTitle
import app.superbook.notes.ui.components.LocalAppWallpaper
import app.superbook.notes.ui.components.PillTabItem
import app.superbook.notes.ui.components.appScreenBackground
import app.superbook.notes.ui.icons.IconCountdown
import app.superbook.notes.ui.icons.IconNotebook
import app.superbook.notes.ui.icons.IconRecent
import app.superbook.notes.ui.icons.IconSearch
import app.superbook.notes.ui.icons.IconSettings
import app.superbook.notes.ui.icons.IconTimeline
import app.superbook.notes.ui.lock.LockScreen
import app.superbook.notes.ui.migration.MigrationScreen
import app.superbook.notes.ui.search.SearchScreen
import app.superbook.notes.ui.settings.SettingsScreen
import app.superbook.notes.ui.reminders.UpcomingRemindersScreen
import app.superbook.notes.ui.tags.TagNotesScreen
import app.superbook.notes.ui.tags.TagsScreen
import app.superbook.notes.ui.templates.TemplatesScreen
import app.superbook.notes.ui.todos.UnfinishedTodosScreen
import app.superbook.notes.ui.trash.TrashScreen
import kotlinx.coroutines.launch

data class LaunchRequest(val token: Long, val intent: Intent?)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun SuperbookRoot(container: AppContainer, launchRequest: LaunchRequest) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sessionRev by container.session.revision.collectAsState()
    val superbookApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.superbook.notes.SuperbookApp
    androidx.compose.runtime.LaunchedEffect(settings.lockEnabled, settings.lockTimeoutMinutes) {
        superbookApp.lockEnabledCached = settings.lockEnabled
        superbookApp.lockTimeoutMinutesCached = settings.lockTimeoutMinutes
    }
    val scope = rememberCoroutineScope()
    var gateReady by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var requestedTab by remember { mutableStateOf<String?>(null) }
    var focusCountdown by remember { mutableStateOf<String?>(null) }
    var shareError by remember { mutableStateOf<String?>(null) }
    var fileOpenError by remember { mutableStateOf<String?>(null) }
    var pendingDefaultUnlockId by remember { mutableStateOf<String?>(null) }
    var pendingDefaultUnlockName by remember { mutableStateOf("") }
    var defaultUnlockPassword by remember { mutableStateOf("") }
    var defaultUnlockRecovery by remember { mutableStateOf("") }
    var defaultUnlockWithRecovery by remember { mutableStateOf(false) }
    var defaultUnlockError by remember { mutableStateOf<String?>(null) }
    var defaultNotebookNotice by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val nav = rememberNavController()
    val wallpaper = remember(settings.appBackgroundPath) {
        container.files.readableAppBackground(settings.appBackgroundPath)
    }
    LaunchedEffect(settings.appBackgroundPath, wallpaper) {
        if (!settings.appBackgroundPath.isNullOrBlank() && wallpaper == null) {
            container.settings.setAppBackgroundPath(null)
        }
    }

    LaunchedEffect(sessionRev) {
        container.repo.seedIfNeeded()
        val enabled = container.settings.lockEnabled()
        locked = enabled && !container.session.appUnlocked
        if (locked) container.files.clearSensitiveCache()
        gateReady = true
    }

    LaunchedEffect(gateReady, launchRequest.token, locked) {
        if (!gateReady || locked || launchRequest.token == 0L) return@LaunchedEffect
        val startIntent = launchRequest.intent ?: return@LaunchedEffect
        if (ShareIntake.isShareAction(startIntent.action)) {
            scope.launch {
                runCatching { ShareImporter.importFromIntent(context, container, startIntent) }
                    .onSuccess { note ->
                        shareError = null
                        nav.navigate("editor/${note.uuid}") { launchSingleTop = true }
                    }
                    .onFailure { shareError = it.message ?: "无法保存分享内容" }
            }
            return@LaunchedEffect
        }
        if (FileOpenIntake.isFileOpen(startIntent.action, startIntent.data?.scheme)) {
            scope.launch {
                runCatching { FileOpenImporter.importFromIntent(context, container, startIntent) }
                    .onSuccess { note ->
                        fileOpenError = null
                        nav.navigate("editor/${note.uuid}") { launchSingleTop = true }
                    }
                    .onFailure { fileOpenError = it.message ?: FileOpenIntake.UNREADABLE }
            }
            return@LaunchedEffect
        }
        val host = startIntent.data?.host
        val segment = startIntent.data?.pathSegments?.getOrNull(0)
        if (host == "countdown" || startIntent.getBooleanExtra("open_countdown", false)) {
            requestedTab = "countdown"
            focusCountdown = (startIntent.getStringExtra("countdown_uuid") ?: segment)
                ?.takeIf { it.isNotBlank() && it != "list" && it != "new" }
            if (!nav.popBackStack("home", inclusive = false)) {
                nav.navigate("home") { launchSingleTop = true }
            }
            return@LaunchedEffect
        }
        val startMode = startIntent.data?.getQueryParameter("mode")
        val startNewNote = (host == "note" && segment == "new") || startIntent.getBooleanExtra("new_note", false)
        val startNote = segment?.takeIf { host == "note" && it != "new" }
            ?: startIntent.getStringExtra("note_uuid")
        when {
            !startNote.isNullOrBlank() && startNote != "new" -> nav.navigate("editor/$startNote") { launchSingleTop = true }
            !startMode.isNullOrBlank() -> {
                val doc = when (startMode) {
                    "todo" -> NoteDocument.empty(todo = true)
                    else -> NoteDocument.empty()
                }
                val note = container.repo.createNote(document = doc)
                nav.navigate("editor/${note.uuid}?mode=$startMode")
            }
            startNewNote -> {
                scope.launch {
                    val requested = startIntent.data?.getQueryParameter("notebook")
                        ?: startIntent.getStringExtra("notebook_uuid")
                    val notebooks = container.repo.allNotebooks()
                    val target = app.superbook.notes.domain.NotesWidgetMath.notebookForNewNote(
                        selectedUuid = requested,
                        notebooks = notebooks,
                        unlockedIds = container.session.unlockedNotebookIds(),
                    )
                    val note = container.repo.createNote(notebookUuid = target)
                    nav.navigate("editor/${note.uuid}") { launchSingleTop = true }
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalAppWallpaper provides wallpaper,
        LocalListDensity provides settings.listDensity,
        LocalListTextSize provides settings.listTextSize,
    ) {
    Box(Modifier.fillMaxSize()) {
    AppWallpaperLayer(wallpaper)
    if (gateReady) {
    SharedTransitionLayout {
    val sharedScope = this
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            val homeVisibility = this
            HomeScaffold(
                settings = settings,
                requestedTab = requestedTab,
                lastMainTab = settings.lastMainTab,
                onRememberTab = { tab ->
                    if (LastMainTab.shouldRemember(tab)) {
                        scope.launch { container.settings.setLastMainTab(tab) }
                    }
                },
                onDismissBackupNotice = { scope.launch { container.settings.dismissLocalBackupNotice() } },
                onSearch = { nav.navigate("search") },
                onSettings = { nav.navigate("settings") },
                onCalendar = { nav.navigate("calendar") },
                onFavorites = { nav.navigate("favorites") },
                onRecent = { nav.navigate("recent") },
                onNew = {
                    scope.launch {
                        val current = container.settings.current()
                        val notebooks = container.repo.allNotebooks()
                        val destination = DefaultNewNoteNotebook.resolve(
                            selectedUuid = current.defaultNewNoteNotebook,
                            notebooks = notebooks,
                            unlockedIds = container.session.unlockedNotebookIds(),
                        )
                        if (current.defaultNewNoteNotebook.isNotBlank() &&
                            destination == DefaultNewNoteNotebook.Destination.Uncategorized
                        ) {
                            container.settings.setDefaultNewNoteNotebook(null)
                        }
                        when (destination) {
                            DefaultNewNoteNotebook.Destination.Uncategorized -> {
                                val note = container.repo.createNote()
                                nav.navigate("editor/${note.uuid}")
                            }
                            is DefaultNewNoteNotebook.Destination.Ready -> {
                                val note = container.repo.createNote(notebookUuid = destination.uuid)
                                nav.navigate("editor/${note.uuid}")
                            }
                            is DefaultNewNoteNotebook.Destination.NeedsUnlock -> {
                                pendingDefaultUnlockId = destination.uuid
                                pendingDefaultUnlockName = destination.name
                                defaultUnlockPassword = ""
                                defaultUnlockRecovery = ""
                                defaultUnlockWithRecovery = false
                                defaultUnlockError = null
                            }
                        }
                    }
                },
                timeline = {
                    TimelineScreen(
                        container = container,
                        onOpen = { nav.navigate("editor/$it") },
                        onSearch = { nav.navigate("search") },
                        sharedTransitionScope = sharedScope,
                        animatedVisibilityScope = homeVisibility,
                    )
                },
                notebooks = { createSignal ->
                    NotebooksScreen(
                        container,
                        onOpenNotebook = { nav.navigate("notebook/$it") },
                        createSignal = createSignal,
                    )
                },
                countdown = { createSignal -> CountdownScreen(container, focusCountdown, createSignal) },
            )
        }
        composable("calendar") {
            CalendarScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
                onCreated = { nav.navigate("editor/$it") },
            )
        }
        composable("favorites") {
            FavoritesScreen(container, onBack = { nav.popBackStack() }, onOpen = { nav.navigate("editor/$it") })
        }
        composable("recent") {
            RecentOpenScreen(
                container,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
                onUnfinishedTodos = { nav.navigate("unfinished-todos") },
            )
        }
        composable("unfinished-todos") {
            UnfinishedTodosScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
            )
        }
        composable("tags") {
            TagsScreen(
                container,
                onBack = { nav.popBackStack() },
                onOpenTag = { nav.navigate("tag-notes/$it") },
            )
        }
        composable(
            "tag-notes/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            TagNotesScreen(
                container = container,
                tagId = entry.arguments?.getString("id").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
            )
        }
        composable("templates") {
            TemplatesScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onUse = { templateId ->
                    scope.launch {
                        val note = container.repo.createNote(templateUuid = templateId)
                        nav.navigate("editor/${note.uuid}")
                    }
                },
            )
        }
        composable("search") {
            SearchScreen(
                container,
                onBack = { nav.popBackStack() },
                onOpen = { id, query ->
                    nav.navigate("editor/$id?q=${android.net.Uri.encode(query)}")
                },
            )
        }
        composable("settings") {
            SettingsScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onTrash = { nav.navigate("trash") },
                onArchive = { nav.navigate("archive") },
                onBackup = { nav.navigate("backup") },
                onMigrate = { nav.navigate("migrate") },
                onAccount = { nav.navigate("account") },
                onTags = { nav.navigate("tags") },
                onTemplates = { nav.navigate("templates") },
                onImportedNote = { nav.navigate("editor/$it") },
                onUnfinishedTodos = { nav.navigate("unfinished-todos") },
                onUpcomingReminders = { nav.navigate("upcoming-reminders") },
            )
        }
        composable("upcoming-reminders") {
            UpcomingRemindersScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onOpenNote = { nav.navigate("editor/$it") },
                onOpenCountdown = { id ->
                    requestedTab = "countdown"
                    focusCountdown = id
                    if (!nav.popBackStack("home", inclusive = false)) {
                        nav.navigate("home") { launchSingleTop = true }
                    }
                },
            )
        }
        composable("account") { AccountScreen(container, onBack = { nav.popBackStack() }) }
        composable("trash") { TrashScreen(container, onBack = { nav.popBackStack() }) }
        composable("archive") {
            ArchiveScreen(
                container = container,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
            )
        }
        composable("backup") { BackupScreen(container, onBack = { nav.popBackStack() }) }
        composable("migrate") { MigrationScreen(container, onBack = { nav.popBackStack() }) }
        composable(
            "notebook/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            NotebookNotesScreen(
                container = container,
                notebookId = id,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate("editor/$it") },
                onOpenNotebook = { nav.navigate("notebook/$it") },
                onNew = {
                    scope.launch {
                        val notebookUuid = if (id == app.superbook.notes.domain.NotebookLiveCount.UNCATEGORIZED_ID) null else id
                        val note = container.repo.createNote(notebookUuid = notebookUuid)
                        nav.navigate("editor/${note.uuid}")
                    }
                },
                sharedTransitionScope = sharedScope,
                animatedVisibilityScope = this,
            )
        }
        composable(
            "editor/{id}?mode={mode}&q={q}",
            arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("mode") { type = NavType.StringType; defaultValue = "" },
                navArgument("q") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            EditorScreen(
                container = container,
                noteId = entry.arguments?.getString("id").orEmpty(),
                startMode = entry.arguments?.getString("mode").orEmpty(),
                startQuery = entry.arguments?.getString("q").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenCopy = { copyId ->
                    nav.navigate("editor/$copyId") {
                        popUpTo("editor/{id}?mode={mode}&q={q}") { inclusive = true }
                    }
                },
                sharedTransitionScope = sharedScope,
                animatedVisibilityScope = this,
            )
        }
    }
    }
    if (pendingDefaultUnlockId != null && !locked) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                pendingDefaultUnlockId = null
                defaultUnlockPassword = ""
                defaultUnlockRecovery = ""
                defaultUnlockError = null
            },
            title = { androidx.compose.material3.Text(DefaultNewNoteNotebook.ASK_UNLOCK_TITLE) },
            text = {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        DefaultNewNoteNotebook.ASK_UNLOCK_BODY +
                            if (pendingDefaultUnlockName.isNotBlank()) "\n笔记本：${pendingDefaultUnlockName}" else "",
                    )
                    if (!defaultUnlockWithRecovery) {
                        androidx.compose.material3.OutlinedTextField(
                            value = defaultUnlockPassword,
                            onValueChange = { defaultUnlockPassword = it; defaultUnlockError = null },
                            label = { androidx.compose.material3.Text("密码") },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        )
                    } else {
                        androidx.compose.material3.OutlinedTextField(
                            value = defaultUnlockRecovery,
                            onValueChange = { defaultUnlockRecovery = it; defaultUnlockError = null },
                            label = { androidx.compose.material3.Text("恢复密钥") },
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = {
                        defaultUnlockWithRecovery = !defaultUnlockWithRecovery
                        defaultUnlockError = null
                    }) {
                        androidx.compose.material3.Text(
                            if (defaultUnlockWithRecovery) "改用笔记本密码" else "使用恢复密钥",
                        )
                    }
                    if (defaultUnlockError != null) {
                        androidx.compose.material3.Text(
                            defaultUnlockError!!,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val id = pendingDefaultUnlockId ?: return@TextButton
                    scope.launch {
                        val ok = if (defaultUnlockWithRecovery) {
                            container.repo.unlockNotebookWithRecovery(id, defaultUnlockRecovery)
                        } else {
                            container.repo.unlockNotebook(id, defaultUnlockPassword.toCharArray())
                        }
                        if (!ok) {
                            defaultUnlockError = if (defaultUnlockWithRecovery) "恢复密钥不正确" else "密码不正确"
                        } else {
                            pendingDefaultUnlockId = null
                            defaultUnlockPassword = ""
                            defaultUnlockRecovery = ""
                            val note = container.repo.createNote(notebookUuid = id)
                            nav.navigate("editor/${note.uuid}")
                        }
                    }
                }) { androidx.compose.material3.Text(DefaultNewNoteNotebook.UNLOCK) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.TextButton(onClick = {
                        pendingDefaultUnlockId = null
                        defaultUnlockPassword = ""
                        defaultUnlockRecovery = ""
                        defaultUnlockError = null
                    }) { androidx.compose.material3.Text("取消") }
                    androidx.compose.material3.TextButton(onClick = {
                        pendingDefaultUnlockId = null
                        defaultUnlockPassword = ""
                        defaultUnlockRecovery = ""
                        defaultUnlockError = null
                        scope.launch {
                            val note = container.repo.createNote()
                            defaultNotebookNotice = DefaultNewNoteNotebook.FALLBACK_UNCATEGORIZED
                            nav.navigate("editor/${note.uuid}")
                        }
                    }) { androidx.compose.material3.Text(DefaultNewNoteNotebook.USE_UNCATEGORIZED) }
                }
            },
        )
    }
    if (defaultNotebookNotice != null && !locked) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { defaultNotebookNotice = null },
            title = { androidx.compose.material3.Text("已放进未分类") },
            text = { androidx.compose.material3.Text(defaultNotebookNotice!!) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { defaultNotebookNotice = null }) {
                    androidx.compose.material3.Text("知道了")
                }
            },
        )
    }
    if (shareError != null && !locked) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { shareError = null },
            title = { androidx.compose.material3.Text("无法保存分享") },
            text = { androidx.compose.material3.Text(shareError!!) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { shareError = null }) {
                    androidx.compose.material3.Text("知道了")
                }
            },
        )
    }
    if (fileOpenError != null && !locked) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { fileOpenError = null },
            title = { androidx.compose.material3.Text(FileOpenIntake.ERROR_TITLE) },
            text = { androidx.compose.material3.Text(fileOpenError!!) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { fileOpenError = null }) {
                    androidx.compose.material3.Text("知道了")
                }
            },
        )
    }
    if (locked) {
        BackHandler { }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (wallpaper != null) MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                    else MaterialTheme.colorScheme.background,
                )
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        ) {
            LockScreen(
                biometricEnabled = settings.biometricUnlock,
                onUnlock = { pin ->
                    val material = container.settings.lockMaterial() ?: return@LockScreen false
                    val salt = android.util.Base64.decode(material.first, android.util.Base64.NO_WRAP)
                    val hash = android.util.Base64.decode(material.second, android.util.Base64.NO_WRAP)
                    val ok = app.superbook.notes.data.crypto.CryptoEngine.passwordMatches(pin.toCharArray(), salt, hash)
                    if (ok) {
                        container.session.unlockApp()
                        container.refreshWidgets()
                    }
                    ok
                },
                onBiometricUnlock = {
                    container.session.unlockApp()
                    container.refreshWidgets()
                },
            )
        }
    }
    }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScaffold(
    settings: AppSettings,
    requestedTab: String?,
    lastMainTab: String,
    onRememberTab: (String) -> Unit,
    onDismissBackupNotice: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onCalendar: () -> Unit,
    onFavorites: () -> Unit,
    onRecent: () -> Unit,
    onNew: () -> Unit,
    timeline: @Composable () -> Unit,
    notebooks: @Composable (Int) -> Unit,
    countdown: @Composable (Int) -> Unit,
) {
    val tabs = buildList {
        if (settings.showTimeline) add("timeline")
        if (settings.showNotebooks) add("notebooks")
        if (settings.showCountdown || requestedTab == "countdown") add("countdown")
    }.ifEmpty { listOf("timeline") }
    var tab by remember {
        mutableStateOf(
            requestedTab?.takeIf { it in tabs } ?: LastMainTab.resolve(lastMainTab, tabs),
        )
    }
    var userPickedTab by remember { mutableStateOf(false) }
    if (tab !in tabs) tab = tabs.first()
    LaunchedEffect(requestedTab) {
        if (requestedTab != null && requestedTab in tabs) tab = requestedTab
    }
    LaunchedEffect(lastMainTab, tabs, requestedTab) {
        if (requestedTab != null && requestedTab in tabs) return@LaunchedEffect
        if (!userPickedTab) tab = LastMainTab.resolve(lastMainTab, tabs)
    }

    val title = when (tab) {
        "notebooks" -> "笔记本"
        "countdown" -> "倒数日"
        else -> "时间线"
    }
    var notebookCreate by remember { mutableIntStateOf(0) }
    var countdownCreate by remember { mutableIntStateOf(0) }
    val plusDescription = when (tab) {
        "notebooks" -> "新建笔记本"
        "countdown" -> "添加日子"
        else -> "新建笔记"
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(appScreenBackground())
            .statusBarsPadding(),
    ) {
        HomeActionRow(
            onSearch = onSearch,
            onSettings = onSettings,
            searchIcon = { IconSearch(tint = MaterialTheme.colorScheme.onBackground) },
            settingsIcon = { IconSettings(tint = MaterialTheme.colorScheme.onBackground) },
            onCalendar = onCalendar,
            onFavorites = onFavorites,
            onRecent = onRecent,
            calendarIcon = { IconCountdown(tint = MaterialTheme.colorScheme.onBackground) },
            favoritesIcon = { IconNotebook(tint = MaterialTheme.colorScheme.onBackground) },
            recentIcon = { IconRecent(tint = MaterialTheme.colorScheme.onBackground) },
        )
        LargeScreenTitle(title)
        if (LocalBackupNotice.shouldShow(settings.localBackupNoticeDismissed)) {
            LocalBackupNoticeBanner(onDismiss = onDismissBackupNotice)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                "notebooks" -> notebooks(notebookCreate)
                "countdown" -> countdown(countdownCreate)
                else -> timeline()
            }
        }
        HomeBottomBar(
            plusDescription = plusDescription,
            onPlus = {
                when (tab) {
                    "notebooks" -> notebookCreate++
                    "countdown" -> countdownCreate++
                    else -> onNew()
                }
            },
        ) {
            tabs.forEach { item ->
                PillTabItem(
                    selected = tab == item,
                    label = when (item) {
                        "notebooks" -> "笔记本"
                        "countdown" -> "倒数日"
                        else -> "时间线"
                    },
                    onClick = {
                        tab = item
                        userPickedTab = true
                        onRememberTab(item)
                    },
                    modifier = Modifier.weight(1f),
                    icon = { tint ->
                        when (item) {
                            "notebooks" -> IconNotebook(tint = tint)
                            "countdown" -> IconCountdown(tint = tint)
                            else -> IconTimeline(tint = tint)
                        }
                    },
                )
            }
        }
    }
}