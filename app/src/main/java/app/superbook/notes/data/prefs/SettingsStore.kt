package app.superbook.notes.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.superbook.notes.domain.CountdownWidgetMath
import app.superbook.notes.domain.NotesWidgetMath
import app.superbook.notes.domain.EditorLineSpacing
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.ListDensity
import app.superbook.notes.domain.ListTextSize
import app.superbook.notes.domain.RecentOpenEntry
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.RecentSearchMath
import app.superbook.notes.domain.ReminderSnoozeRecord
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownListSort
import app.superbook.notes.domain.FavoriteSort
import app.superbook.notes.domain.NotebookListSort
import app.superbook.notes.domain.RecentOpenSort
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagNotesSort
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TimelineSort
import app.superbook.notes.domain.TrashSort
import app.superbook.notes.domain.UnfinishedTodoSort
import app.superbook.notes.domain.UpcomingReminderSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore("superbook_settings")

data class AppSettings(
    val darkMode: String = "system",
    val indentFirstLine: Boolean = false,
    val hideDivider: Boolean = false,
    val useCustomSignature: Boolean = false,
    val signaturePath: String? = null,
    val showTimeline: Boolean = true,
    val showNotebooks: Boolean = true,
    val showCountdown: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Int = 21,
    val dailyReminderMinute: Int = 0,
    val lockTimeoutMinutes: Int = 1,
    val lockEnabled: Boolean = false,
    val biometricUnlock: Boolean = false,
    val defaultPaper: String = "sand",
    val appBackgroundPath: String? = null,
    val deviceId: String = "",
    val seeded: Boolean = false,
    val lastSuccessfulBackupAt: Long = 0L,
    val lastScheduleResult: String = "",
    val lastScheduleAt: Long = 0L,
    val autoBackupFrequency: String = "off",
    val autoBackupFolderUri: String? = null,
    val autoBackupLastAt: Long = 0L,
    val autoBackupExplained: Boolean = false,
    val listDensity: String = ListDensity.COMFORTABLE,
    val listTextSize: String = ListTextSize.STANDARD,
    val recentSearches: List<String> = emptyList(),
    val localBackupNoticeDismissed: Boolean = false,
    val timelineSort: String = TimelineSort.UPDATED,
    val recentOpens: List<RecentOpenEntry> = emptyList(),
    val countdownWidgetDefault: String = CountdownWidgetMath.AUTO,
    val countdownWidgetChoices: Map<String, String> = emptyMap(),
    val notesWidgetDefault: String = NotesWidgetMath.AUTO,
    val notesWidgetChoices: Map<String, String> = emptyMap(),
    val editorTextSize: String = EditorTextSize.STANDARD,
    val editorLineSpacing: String = EditorLineSpacing.STANDARD,
    val keepScreenOnWhileWriting: Boolean = false,
    val reminderSnoozes: List<ReminderSnoozeRecord> = emptyList(),
    val defaultNewNoteNotebook: String = "",
    val lastMainTab: String = "",
    val moveCompletedTodosDown: Boolean = false,
    val favoritesSort: String = FavoriteSort.DEFAULT,
    val tagNotesSort: String = TagNotesSort.DEFAULT,
    val archiveSort: String = ArchiveSort.DEFAULT,
    val trashSort: String = TrashSort.DEFAULT,
    val calendarWeekStart: String = CalendarWeekStart.DEFAULT,
    val notebookListSort: String = NotebookListSort.DEFAULT,
    val countdownListSort: String = CountdownListSort.DEFAULT,
    val unfinishedTodoSort: String = UnfinishedTodoSort.DEFAULT,
    val upcomingReminderSort: String = UpcomingReminderSort.DEFAULT,
    val tagListSort: String = TagListSort.DEFAULT,
    val templateListSort: String = TemplateListSort.DEFAULT,
    val recentOpenSort: String = RecentOpenSort.DEFAULT,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val darkMode = stringPreferencesKey("dark_mode")
        val indent = booleanPreferencesKey("indent_first_line")
        val hideDivider = booleanPreferencesKey("hide_divider")
        val useSign = booleanPreferencesKey("use_custom_signature")
        val signPath = stringPreferencesKey("signature_path")
        val showTimeline = booleanPreferencesKey("tab_timeline")
        val showNotebooks = booleanPreferencesKey("tab_notebooks")
        val showCountdown = booleanPreferencesKey("tab_countdown")
        val dailyEnabled = booleanPreferencesKey("daily_reminder")
        val dailyHour = intPreferencesKey("daily_hour")
        val dailyMinute = intPreferencesKey("daily_minute")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val paper = stringPreferencesKey("default_paper")
        val appBackground = stringPreferencesKey("app_background_path")
        val deviceId = stringPreferencesKey("device_id")
        val seeded = booleanPreferencesKey("seeded")
        val lockSalt = stringPreferencesKey("lock_salt")
        val lockHash = stringPreferencesKey("lock_hash")
        val lockEnabled = booleanPreferencesKey("lock_enabled")
        val biometricUnlock = booleanPreferencesKey("biometric_unlock")
        val lastBackupAt = longPreferencesKey("last_successful_backup_at")
        val lastScheduleResult = stringPreferencesKey("last_schedule_result")
        val lastScheduleAt = longPreferencesKey("last_schedule_at")
        val autoBackupFrequency = stringPreferencesKey("auto_backup_frequency")
        val autoBackupFolder = stringPreferencesKey("auto_backup_folder")
        val autoBackupLastAt = longPreferencesKey("auto_backup_last_at")
        val autoBackupExplained = booleanPreferencesKey("auto_backup_explained")
        val listDensity = stringPreferencesKey("list_density")
        val listTextSize = stringPreferencesKey("list_text_size")
        val recentSearches = stringPreferencesKey("recent_searches")
        val localBackupNoticeDismissed = booleanPreferencesKey("local_backup_notice_dismissed")
        val timelineSort = stringPreferencesKey("timeline_sort")
        val recentOpens = stringPreferencesKey("recent_opens")
        val countdownWidgetDefault = stringPreferencesKey("countdown_widget_default")
        val countdownWidgetChoices = stringPreferencesKey("countdown_widget_choices")
        val notesWidgetDefault = stringPreferencesKey("notes_widget_default")
        val notesWidgetChoices = stringPreferencesKey("notes_widget_choices")
        val editorTextSize = stringPreferencesKey("editor_text_size")
        val editorLineSpacing = stringPreferencesKey("editor_line_spacing")
        val keepScreenOnWhileWriting = booleanPreferencesKey("keep_screen_on_while_writing")
        val reminderSnoozes = stringPreferencesKey("reminder_snoozes")
        val defaultNewNoteNotebook = stringPreferencesKey("default_new_note_notebook")
        val lastMainTab = stringPreferencesKey("last_main_tab")
        val moveCompletedTodosDown = booleanPreferencesKey("move_completed_todos_down")
        val favoritesSort = stringPreferencesKey("favorites_sort")
        val tagNotesSort = stringPreferencesKey("tag_notes_sort")
        val archiveSort = stringPreferencesKey("archive_sort")
        val trashSort = stringPreferencesKey("trash_sort")
        val calendarWeekStart = stringPreferencesKey("calendar_week_start")
        val notebookListSort = stringPreferencesKey("notebook_list_sort")
        val countdownListSort = stringPreferencesKey("countdown_list_sort")
        val unfinishedTodoSort = stringPreferencesKey("unfinished_todo_sort")
        val upcomingReminderSort = stringPreferencesKey("upcoming_reminder_sort")
        val tagListSort = stringPreferencesKey("tag_list_sort")
        val templateListSort = stringPreferencesKey("template_list_sort")
        val recentOpenSort = stringPreferencesKey("recent_open_sort")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            darkMode = p[Keys.darkMode] ?: "system",
            indentFirstLine = p[Keys.indent] ?: false,
            hideDivider = p[Keys.hideDivider] ?: false,
            useCustomSignature = p[Keys.useSign] ?: false,
            signaturePath = p[Keys.signPath],
            showTimeline = p[Keys.showTimeline] ?: true,
            showNotebooks = p[Keys.showNotebooks] ?: true,
            showCountdown = p[Keys.showCountdown] ?: true,
            dailyReminderEnabled = p[Keys.dailyEnabled] ?: false,
            dailyReminderHour = p[Keys.dailyHour] ?: 21,
            dailyReminderMinute = p[Keys.dailyMinute] ?: 0,
            lockTimeoutMinutes = p[Keys.lockTimeout] ?: 1,
            lockEnabled = p[Keys.lockEnabled] ?: false,
            biometricUnlock = p[Keys.biometricUnlock] ?: false,
            defaultPaper = p[Keys.paper] ?: "sand",
            appBackgroundPath = p[Keys.appBackground],
            deviceId = p[Keys.deviceId] ?: "",
            seeded = p[Keys.seeded] ?: false,
            lastSuccessfulBackupAt = p[Keys.lastBackupAt] ?: 0L,
            lastScheduleResult = p[Keys.lastScheduleResult] ?: "",
            lastScheduleAt = p[Keys.lastScheduleAt] ?: 0L,
            autoBackupFrequency = p[Keys.autoBackupFrequency] ?: "off",
            autoBackupFolderUri = p[Keys.autoBackupFolder],
            autoBackupLastAt = p[Keys.autoBackupLastAt] ?: 0L,
            autoBackupExplained = p[Keys.autoBackupExplained] ?: false,
            listDensity = ListDensity.normalize(p[Keys.listDensity]),
            listTextSize = ListTextSize.normalize(p[Keys.listTextSize]),
            recentSearches = decodeRecentSearches(p[Keys.recentSearches]),
            localBackupNoticeDismissed = p[Keys.localBackupNoticeDismissed] ?: false,
            timelineSort = TimelineSort.normalize(p[Keys.timelineSort]),
            recentOpens = decodeRecentOpens(p[Keys.recentOpens]),
            countdownWidgetDefault = CountdownWidgetMath.normalizeChoice(p[Keys.countdownWidgetDefault]),
            countdownWidgetChoices = decodeWidgetChoices(p[Keys.countdownWidgetChoices]),
            notesWidgetDefault = NotesWidgetMath.normalizeChoice(p[Keys.notesWidgetDefault]),
            notesWidgetChoices = decodeWidgetChoices(p[Keys.notesWidgetChoices]),
            editorTextSize = EditorTextSize.normalize(p[Keys.editorTextSize]),
            editorLineSpacing = EditorLineSpacing.normalize(p[Keys.editorLineSpacing]),
            keepScreenOnWhileWriting = p[Keys.keepScreenOnWhileWriting] ?: false,
            reminderSnoozes = decodeSnoozes(p[Keys.reminderSnoozes]),
            defaultNewNoteNotebook = app.superbook.notes.domain.DefaultNewNoteNotebook.normalize(p[Keys.defaultNewNoteNotebook]),
            lastMainTab = app.superbook.notes.domain.LastMainTab.normalize(p[Keys.lastMainTab]).orEmpty(),
            moveCompletedTodosDown = p[Keys.moveCompletedTodosDown] ?: false,
            favoritesSort = FavoriteSort.normalize(p[Keys.favoritesSort]),
            tagNotesSort = TagNotesSort.normalize(p[Keys.tagNotesSort]),
            archiveSort = ArchiveSort.normalize(p[Keys.archiveSort]),
            trashSort = TrashSort.normalize(p[Keys.trashSort]),
            calendarWeekStart = CalendarWeekStart.normalize(p[Keys.calendarWeekStart]),
            notebookListSort = NotebookListSort.normalize(p[Keys.notebookListSort]),
            countdownListSort = CountdownListSort.normalize(p[Keys.countdownListSort]),
            unfinishedTodoSort = UnfinishedTodoSort.normalize(p[Keys.unfinishedTodoSort]),
            upcomingReminderSort = UpcomingReminderSort.normalize(p[Keys.upcomingReminderSort]),
            tagListSort = TagListSort.normalize(p[Keys.tagListSort]),
            templateListSort = TemplateListSort.normalize(p[Keys.templateListSort]),
            recentOpenSort = RecentOpenSort.normalize(p[Keys.recentOpenSort]),
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun ensureDeviceId(): String {
        val existing = current().deviceId
        if (existing.isNotBlank()) return existing
        val id = UUID.randomUUID().toString()
        context.dataStore.edit { it[Keys.deviceId] = id }
        return id
    }

    suspend fun setDarkMode(value: String) = context.dataStore.edit { it[Keys.darkMode] = value }
    suspend fun setIndent(value: Boolean) = context.dataStore.edit { it[Keys.indent] = value }
    suspend fun setHideDivider(value: Boolean) = context.dataStore.edit { it[Keys.hideDivider] = value }
    suspend fun setUseSignature(value: Boolean) = context.dataStore.edit { it[Keys.useSign] = value }
    suspend fun setSignaturePath(path: String?) = context.dataStore.edit {
        if (path == null) it.remove(Keys.signPath) else it[Keys.signPath] = path
    }
    suspend fun setDefaultPaper(id: String) = context.dataStore.edit { it[Keys.paper] = id }
    suspend fun setAppBackgroundPath(path: String?) = context.dataStore.edit {
        if (path.isNullOrBlank()) it.remove(Keys.appBackground) else it[Keys.appBackground] = path
    }
    suspend fun setSeeded() = context.dataStore.edit { it[Keys.seeded] = true }
    suspend fun setLockTimeout(minutes: Int) = context.dataStore.edit {
        it[Keys.lockTimeout] = minutes.coerceIn(0, 24 * 60)
    }

    suspend fun setDailyReminder(enabled: Boolean, hour: Int, minute: Int) = context.dataStore.edit {
        it[Keys.dailyEnabled] = enabled
        it[Keys.dailyHour] = hour
        it[Keys.dailyMinute] = minute
    }

    suspend fun setTabs(timeline: Boolean, notebooks: Boolean, countdown: Boolean) {
        val visible = listOf(timeline, notebooks, countdown).count { it }
        require(visible >= 1) { "至少保留一个栏目" }
        context.dataStore.edit {
            it[Keys.showTimeline] = timeline
            it[Keys.showNotebooks] = notebooks
            it[Keys.showCountdown] = countdown
        }
    }

    suspend fun lockEnabled(): Boolean = context.dataStore.data.first()[Keys.lockEnabled] ?: false

    suspend fun saveLock(saltB64: String, hashB64: String) = context.dataStore.edit {
        it[Keys.lockSalt] = saltB64
        it[Keys.lockHash] = hashB64
        it[Keys.lockEnabled] = true
    }

    suspend fun clearLock() = context.dataStore.edit {
        it.remove(Keys.lockSalt)
        it.remove(Keys.lockHash)
        it[Keys.lockEnabled] = false
        it[Keys.biometricUnlock] = false
    }

    suspend fun setBiometricUnlock(enabled: Boolean) = context.dataStore.edit {
        it[Keys.biometricUnlock] = enabled
    }

    suspend fun recordSuccessfulBackup(at: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[Keys.lastBackupAt] = at
    }

    suspend fun setAutoBackupFrequency(value: String) = context.dataStore.edit {
        it[Keys.autoBackupFrequency] = value
    }

    suspend fun setAutoBackupFolderUri(uri: String?) = context.dataStore.edit {
        if (uri.isNullOrBlank()) it.remove(Keys.autoBackupFolder) else it[Keys.autoBackupFolder] = uri
    }

    suspend fun recordAutoBackupSuccess(at: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[Keys.autoBackupLastAt] = at
        it[Keys.lastBackupAt] = at
    }

    suspend fun setAutoBackupExplained() = context.dataStore.edit {
        it[Keys.autoBackupExplained] = true
    }

    suspend fun setListDensity(value: String) = context.dataStore.edit {
        it[Keys.listDensity] = ListDensity.normalize(value)
    }

    suspend fun setListTextSize(value: String) = context.dataStore.edit {
        it[Keys.listTextSize] = ListTextSize.normalize(value)
    }

    suspend fun setEditorTextSize(value: String) = context.dataStore.edit {
        it[Keys.editorTextSize] = EditorTextSize.normalize(value)
    }

    suspend fun setEditorLineSpacing(value: String) = context.dataStore.edit {
        it[Keys.editorLineSpacing] = EditorLineSpacing.normalize(value)
    }

    suspend fun setKeepScreenOnWhileWriting(value: Boolean) = context.dataStore.edit {
        it[Keys.keepScreenOnWhileWriting] = value
    }

    suspend fun setDefaultNewNoteNotebook(uuid: String?) = context.dataStore.edit { prefs ->
        val choice = app.superbook.notes.domain.DefaultNewNoteNotebook.normalize(uuid)
        if (choice.isEmpty()) prefs.remove(Keys.defaultNewNoteNotebook)
        else prefs[Keys.defaultNewNoteNotebook] = choice
    }

    suspend fun setMoveCompletedTodosDown(value: Boolean) = context.dataStore.edit {
        it[Keys.moveCompletedTodosDown] = value
    }

    suspend fun setLastMainTab(tab: String) = context.dataStore.edit { prefs ->
        val remembered = app.superbook.notes.domain.LastMainTab.normalize(tab)
        if (remembered == null) prefs.remove(Keys.lastMainTab)
        else prefs[Keys.lastMainTab] = remembered
    }

    suspend fun reminderSnoozes(): List<ReminderSnoozeRecord> = current().reminderSnoozes

    suspend fun saveReminderSnooze(record: ReminderSnoozeRecord) = context.dataStore.edit { prefs ->
        val next = decodeSnoozes(prefs[Keys.reminderSnoozes])
            .filterNot { it.reminderUuid == record.reminderUuid } + record
        prefs[Keys.reminderSnoozes] = encodeSnoozes(next)
    }

    suspend fun removeReminderSnooze(reminderUuid: String) = context.dataStore.edit { prefs ->
        val next = decodeSnoozes(prefs[Keys.reminderSnoozes]).filterNot { it.reminderUuid == reminderUuid }
        if (next.isEmpty()) prefs.remove(Keys.reminderSnoozes) else prefs[Keys.reminderSnoozes] = encodeSnoozes(next)
    }

    suspend fun removeReminderSnoozesByRequestCode(requestCode: Int): List<ReminderSnoozeRecord> {
        val removed = mutableListOf<ReminderSnoozeRecord>()
        context.dataStore.edit { prefs ->
            val current = decodeSnoozes(prefs[Keys.reminderSnoozes])
            removed += current.filter { it.originalRequestCode == requestCode }
            val next = current.filterNot { it.originalRequestCode == requestCode }
            if (next.isEmpty()) prefs.remove(Keys.reminderSnoozes) else prefs[Keys.reminderSnoozes] = encodeSnoozes(next)
        }
        return removed
    }

    suspend fun rememberRecentSearch(query: String, lockedNotebookNames: Collection<String> = emptyList()) {
        if (!RecentSearchMath.shouldRetain(query, lockedNotebookNames)) return
        context.dataStore.edit { prefs ->
            val next = RecentSearchMath.remember(decodeRecentSearches(prefs[Keys.recentSearches]), query)
            prefs[Keys.recentSearches] = encodeRecentSearches(next)
        }
    }

    suspend fun clearRecentSearches() = context.dataStore.edit {
        it.remove(Keys.recentSearches)
    }

    suspend fun dismissLocalBackupNotice() = context.dataStore.edit {
        it[Keys.localBackupNoticeDismissed] = true
    }

    suspend fun setTimelineSort(value: String) = context.dataStore.edit {
        it[Keys.timelineSort] = TimelineSort.normalize(value)
    }

    suspend fun setFavoritesSort(value: String) = context.dataStore.edit {
        it[Keys.favoritesSort] = FavoriteSort.normalize(value)
    }

    suspend fun setTagNotesSort(value: String) = context.dataStore.edit {
        it[Keys.tagNotesSort] = TagNotesSort.normalize(value)
    }

    suspend fun setArchiveSort(value: String) = context.dataStore.edit {
        it[Keys.archiveSort] = ArchiveSort.normalize(value)
    }

    suspend fun setTrashSort(value: String) = context.dataStore.edit {
        it[Keys.trashSort] = TrashSort.normalize(value)
    }

    suspend fun setCalendarWeekStart(value: String) = context.dataStore.edit {
        it[Keys.calendarWeekStart] = CalendarWeekStart.normalize(value)
    }

    suspend fun setNotebookListSort(value: String) = context.dataStore.edit {
        it[Keys.notebookListSort] = NotebookListSort.normalize(value)
    }

    suspend fun setCountdownListSort(value: String) = context.dataStore.edit {
        it[Keys.countdownListSort] = CountdownListSort.normalize(value)
    }

    suspend fun setUnfinishedTodoSort(value: String) = context.dataStore.edit {
        it[Keys.unfinishedTodoSort] = UnfinishedTodoSort.normalize(value)
    }

    suspend fun setUpcomingReminderSort(value: String) = context.dataStore.edit {
        it[Keys.upcomingReminderSort] = UpcomingReminderSort.normalize(value)
    }

    suspend fun setTagListSort(value: String) = context.dataStore.edit {
        it[Keys.tagListSort] = TagListSort.normalize(value)
    }

    suspend fun setTemplateListSort(value: String) = context.dataStore.edit {
        it[Keys.templateListSort] = TemplateListSort.normalize(value)
    }

    suspend fun setRecentOpenSort(value: String) = context.dataStore.edit {
        it[Keys.recentOpenSort] = RecentOpenSort.normalize(value)
    }

    suspend fun rememberRecentOpen(uuid: String, openedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            val next = RecentOpenMath.remember(decodeRecentOpens(prefs[Keys.recentOpens]), uuid, openedAt)
            prefs[Keys.recentOpens] = encodeRecentOpens(next)
        }
    }

    suspend fun clearRecentOpens() = context.dataStore.edit {
        it.remove(Keys.recentOpens)
    }

    suspend fun removeRecentOpens(ids: Collection<String>) {
        val drop = ids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (drop.isEmpty()) return
        context.dataStore.edit { prefs ->
            val next = RecentOpenMath.remove(decodeRecentOpens(prefs[Keys.recentOpens]), drop)
            if (next.isEmpty()) {
                prefs.remove(Keys.recentOpens)
            } else {
                prefs[Keys.recentOpens] = encodeRecentOpens(next)
            }
        }
    }

    suspend fun setCountdownWidgetDefault(uuid: String?) = context.dataStore.edit { prefs ->
        val choice = CountdownWidgetMath.normalizeChoice(uuid)
        if (choice.isEmpty()) prefs.remove(Keys.countdownWidgetDefault) else prefs[Keys.countdownWidgetDefault] = choice
        val current = decodeWidgetChoices(prefs[Keys.countdownWidgetChoices]).toMutableMap()
        current.keys.toList().forEach { id ->
            if (choice.isEmpty()) current.remove(id) else current[id] = choice
        }
        if (current.isEmpty()) prefs.remove(Keys.countdownWidgetChoices)
        else prefs[Keys.countdownWidgetChoices] = encodeWidgetChoices(current)
    }

    suspend fun setCountdownWidgetChoice(appWidgetId: Int, uuid: String?) = context.dataStore.edit { prefs ->
        val current = decodeWidgetChoices(prefs[Keys.countdownWidgetChoices]).toMutableMap()
        val choice = CountdownWidgetMath.normalizeChoice(uuid)
        if (choice.isEmpty()) current.remove(appWidgetId.toString()) else current[appWidgetId.toString()] = choice
        if (current.isEmpty()) prefs.remove(Keys.countdownWidgetChoices)
        else prefs[Keys.countdownWidgetChoices] = encodeWidgetChoices(current)
    }

    suspend fun clearCountdownWidgetChoice(appWidgetId: Int) = setCountdownWidgetChoice(appWidgetId, null)

    fun countdownChoiceFor(settings: AppSettings, appWidgetId: Int): String =
        CountdownWidgetMath.choiceForWidget(
            settings.countdownWidgetChoices[appWidgetId.toString()],
            settings.countdownWidgetDefault,
        )

    suspend fun setNotesWidgetDefault(uuid: String?) = context.dataStore.edit { prefs ->
        val choice = NotesWidgetMath.normalizeChoice(uuid)
        if (choice.isEmpty()) prefs.remove(Keys.notesWidgetDefault) else prefs[Keys.notesWidgetDefault] = choice
        val current = decodeWidgetChoices(prefs[Keys.notesWidgetChoices]).toMutableMap()
        current.keys.toList().forEach { id ->
            if (choice.isEmpty()) current.remove(id) else current[id] = choice
        }
        if (current.isEmpty()) prefs.remove(Keys.notesWidgetChoices)
        else prefs[Keys.notesWidgetChoices] = encodeWidgetChoices(current)
    }

    suspend fun setNotesWidgetChoice(appWidgetId: Int, uuid: String?) = context.dataStore.edit { prefs ->
        val current = decodeWidgetChoices(prefs[Keys.notesWidgetChoices]).toMutableMap()
        val choice = NotesWidgetMath.normalizeChoice(uuid)
        if (choice.isEmpty()) current.remove(appWidgetId.toString()) else current[appWidgetId.toString()] = choice
        if (current.isEmpty()) prefs.remove(Keys.notesWidgetChoices)
        else prefs[Keys.notesWidgetChoices] = encodeWidgetChoices(current)
    }

    suspend fun clearNotesWidgetChoice(appWidgetId: Int) = setNotesWidgetChoice(appWidgetId, null)

    fun notesChoiceFor(settings: AppSettings, appWidgetId: Int): String =
        NotesWidgetMath.choiceForWidget(
            settings.notesWidgetChoices[appWidgetId.toString()],
            settings.notesWidgetDefault,
        )

    suspend fun recordScheduleResult(result: String, at: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[Keys.lastScheduleResult] = result
        it[Keys.lastScheduleAt] = at
    }

    suspend fun lockMaterial(): Pair<String, String>? {
        val p = context.dataStore.data.first()
        val salt = p[Keys.lockSalt] ?: return null
        val hash = p[Keys.lockHash] ?: return null
        return salt to hash
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val recentSerializer = ListSerializer(String.serializer())
        private val recentOpenSerializer = ListSerializer(RecentOpenEntry.serializer())
        private val widgetChoiceSerializer = MapSerializer(String.serializer(), String.serializer())
        private val snoozeSerializer = ListSerializer(ReminderSnoozeRecord.serializer())

        internal fun decodeRecentSearches(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { json.decodeFromString(recentSerializer, raw) }.getOrDefault(emptyList())
                .mapNotNull { RecentSearchMath.normalize(it) }
                .distinctBy { it.lowercase() }
                .take(RecentSearchMath.MAX_ITEMS)
        }

        internal fun encodeRecentSearches(items: List<String>): String =
            json.encodeToString(recentSerializer, items)

        internal fun decodeRecentOpens(raw: String?): List<RecentOpenEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { json.decodeFromString(recentOpenSerializer, raw) }.getOrDefault(emptyList())
                .mapNotNull { entry ->
                    val id = entry.uuid.trim()
                    if (id.isEmpty()) null else RecentOpenEntry(id, entry.openedAt)
                }
                .distinctBy { it.uuid }
                .take(RecentOpenMath.MAX_ITEMS)
        }

        internal fun encodeRecentOpens(items: List<RecentOpenEntry>): String =
            json.encodeToString(recentOpenSerializer, items)

        internal fun decodeWidgetChoices(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching { json.decodeFromString(widgetChoiceSerializer, raw) }.getOrDefault(emptyMap())
                .mapNotNull { (id, uuid) ->
                    val widgetId = id.trim()
                    val choice = CountdownWidgetMath.normalizeChoice(uuid)
                    if (widgetId.isEmpty() || choice.isEmpty()) null else widgetId to choice
                }
                .toMap()
        }

        internal fun encodeWidgetChoices(items: Map<String, String>): String =
            json.encodeToString(widgetChoiceSerializer, items)

        internal fun decodeSnoozes(raw: String?): List<ReminderSnoozeRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { json.decodeFromString(snoozeSerializer, raw) }.getOrDefault(emptyList())
                .filter { it.reminderUuid.isNotBlank() && it.fireAt > 0L }
                .distinctBy { it.reminderUuid }
        }

        internal fun encodeSnoozes(items: List<ReminderSnoozeRecord>): String =
            json.encodeToString(snoozeSerializer, items)
    }
}
