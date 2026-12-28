package app.superbook.notes.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import app.superbook.notes.ui.components.pressFeedback
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.backup.BackupScreen
import app.superbook.notes.ui.countdown.CountdownScreen
import app.superbook.notes.ui.editor.EditorScreen
import app.superbook.notes.ui.home.NotebookNotesScreen
import app.superbook.notes.ui.home.NotebooksScreen
import app.superbook.notes.ui.home.TimelineScreen
import app.superbook.notes.ui.icons.IconCompose
import app.superbook.notes.ui.icons.IconCountdown
import app.superbook.notes.ui.icons.IconNotebook
import app.superbook.notes.ui.icons.IconSearch
import app.superbook.notes.ui.icons.IconSettings
import app.superbook.notes.ui.icons.IconTimeline
import app.superbook.notes.ui.lock.LockScreen
import app.superbook.notes.ui.migration.MigrationScreen
import app.superbook.notes.ui.search.SearchScreen
import app.superbook.notes.ui.settings.SettingsScreen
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
    val nav = rememberNavController()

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
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (gateReady) {
    SharedTransitionLayout {
    val sharedScope = this
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            val homeVisibility = this
            HomeScaffold(
                settings = settings,
                requestedTab = requestedTab,
                onSearch = { nav.navigate("search") },
                onSettings = { nav.navigate("settings") },
                onNew = {
                    scope.launch {
                        val note = container.repo.createNote()
                        nav.navigate("editor/${note.uuid}")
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
                notebooks = {
                    NotebooksScreen(container, onOpenNotebook = { nav.navigate("notebook/$it") })
                },
                countdown = { CountdownScreen(container, focusCountdown) },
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
                onBackup = { nav.navigate("backup") },
                onMigrate = { nav.navigate("migrate") },
            )
        }
        composable("trash") { TrashScreen(container, onBack = { nav.popBackStack() }) }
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
                onNew = {
                    scope.launch {
                        val note = container.repo.createNote(notebookUuid = id)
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
                sharedTransitionScope = sharedScope,
                animatedVisibilityScope = this,
            )
        }
    }
    }
    if (locked) {
        BackHandler { }
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        ) {
            LockScreen(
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
            )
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
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onNew: () -> Unit,
    timeline: @Composable () -> Unit,
    notebooks: @Composable () -> Unit,
    countdown: @Composable () -> Unit,
) {
    val tabs = buildList {
        if (settings.showTimeline) add("timeline")
        if (settings.showNotebooks) add("notebooks")
        if (settings.showCountdown || requestedTab == "countdown") add("countdown")
    }.ifEmpty { listOf("timeline") }
    var tab by remember { mutableStateOf(requestedTab?.takeIf { it in tabs } ?: tabs.first()) }
    if (tab !in tabs) tab = tabs.first()
    LaunchedEffect(requestedTab) {
        if (requestedTab != null && requestedTab in tabs) tab = requestedTab
    }

    val title = when (tab) {
        "notebooks" -> "笔记本"
        "countdown" -> "倒数日"
        else -> "时间线"
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                scrollBehavior = scroll,
                actions = {
                    IconButton(onClick = onSearch, modifier = Modifier.semantics { contentDescription = "搜索" }) {
                        IconSearch(tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onSettings, modifier = Modifier.semantics { contentDescription = "设置" }) {
                        IconSettings(tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                ),
            )
        },
        floatingActionButton = {
            if (tab != "countdown") {
                val fabInteraction = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = onNew,
                    modifier = Modifier
                        .semantics { contentDescription = "新建笔记" }
                        .pressFeedback(fabInteraction),
                    interactionSource = fabInteraction,
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    IconCompose(tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
                tabs.forEach { item ->
                    val selected = tab == item
                    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    NavigationBarItem(
                        selected = selected,
                        onClick = { tab = item },
                        icon = {
                            when (item) {
                                "notebooks" -> IconNotebook(tint = tint)
                                "countdown" -> IconCountdown(tint = tint)
                                else -> IconTimeline(tint = tint)
                            }
                        },
                        label = {
                            Text(
                                when (item) {
                                    "notebooks" -> "笔记本"
                                    "countdown" -> "倒数日"
                                    else -> "时间线"
                                },
                            )
                        },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                "notebooks" -> notebooks()
                "countdown" -> countdown()
                else -> timeline()
            }
        }
    }
}