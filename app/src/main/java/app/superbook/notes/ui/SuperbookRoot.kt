package app.superbook.notes.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperbookRoot(container: AppContainer, startIntent: Intent?) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    var lockReady by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    val nav = rememberNavController()

    LaunchedEffect(Unit) {
        container.repo.seedIfNeeded()
        locked = container.settings.lockEnabled() && !container.session.appUnlocked
        lockReady = true
    }

    if (!lockReady) return
    if (locked) {
        LockScreen(
            onUnlock = { pin ->
                val material = container.settings.lockMaterial() ?: return@LockScreen false
                val salt = android.util.Base64.decode(material.first, android.util.Base64.NO_WRAP)
                val hash = android.util.Base64.decode(material.second, android.util.Base64.NO_WRAP)
                val ok = app.superbook.notes.data.crypto.CryptoEngine.passwordMatches(pin.toCharArray(), salt, hash)
                if (ok) {
                    container.session.unlockApp()
                    locked = false
                }
                ok
            },
        )
        return
    }

    val startMode = startIntent?.data?.getQueryParameter("mode")
    val startNote = startIntent?.data?.pathSegments?.getOrNull(0)?.takeIf { it != "new" }
        ?: startIntent?.getStringExtra("note_uuid")
    LaunchedEffect(startMode, startNote) {
        when {
            startNote != null && startNote != "new" -> nav.navigate("editor/$startNote")
            startMode != null -> {
                val doc = when (startMode) {
                    "todo" -> NoteDocument.empty(todo = true)
                    else -> NoteDocument.empty()
                }
                val note = container.repo.createNote(document = doc)
                nav.navigate("editor/${note.uuid}?mode=$startMode")
            }
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScaffold(
                settings = settings,
                onSearch = { nav.navigate("search") },
                onSettings = { nav.navigate("settings") },
                onNew = {
                    scope.launch {
                        val note = container.repo.createNote()
                        nav.navigate("editor/${note.uuid}")
                    }
                },
                timeline = {
                    TimelineScreen(container) { nav.navigate("editor/$it") }
                },
                notebooks = {
                    NotebooksScreen(container, onOpenNotebook = { nav.navigate("notebook/$it") })
                },
                countdown = { CountdownScreen(container) },
            )
        }
        composable("search") { SearchScreen(container, onBack = { nav.popBackStack() }, onOpen = { nav.navigate("editor/$it") }) }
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
            )
        }
        composable(
            "editor/{id}?mode={mode}",
            arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("mode") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            EditorScreen(
                container = container,
                noteId = entry.arguments?.getString("id").orEmpty(),
                startMode = entry.arguments?.getString("mode").orEmpty(),
                onBack = { nav.popBackStack() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScaffold(
    settings: AppSettings,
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
        if (settings.showCountdown) add("countdown")
    }.ifEmpty { listOf("timeline") }
    var tab by remember { mutableStateOf(tabs.first()) }
    if (tab !in tabs) tab = tabs.first()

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
                    IconButton(onClick = onSearch) {
                        IconSearch(tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onSettings) {
                        IconSettings(tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            if (tab != "countdown") {
                FloatingActionButton(
                    onClick = onNew,
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    IconCompose(tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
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