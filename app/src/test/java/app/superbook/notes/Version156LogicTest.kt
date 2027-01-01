package app.superbook.notes

import app.superbook.notes.backup.BackupTag
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.ReadingMode
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TagColors
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminders
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version156LogicTest {
    @Test
    fun tagColorsStayOptionalAndReadable() {
        assertEquals("颜色", TagColors.PICK)
        assertTrue(TagColors.HINT.contains("标签名称始终显示"))
        assertNull(TagColors.normalize(null))
        assertNull(TagColors.normalize(""))
        assertEquals("blue", TagColors.normalize("blue"))
        assertNull(TagColors.normalize("not-a-color"))
        assertTrue(TagColors.palette.size >= 6)
        assertTrue(TagColors.palette.all { it.label.isNotBlank() })
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(
            BackupTag.serializer(),
            """{"uuid":"t1","name":"工作","nameKey":"工作","createdAt":1,"updatedAt":1}""",
        )
        assertNull(decoded.color)
        assertTrue(SettingsSearch.search("标签颜色").any { it.id == "tags" })
        assertTrue(SettingsSearch.search("颜色").any { it.id == "tags" })
    }

    @Test
    fun readingModeRefusesLockedNotesAndStaysLocal() {
        assertEquals("阅读模式", ReadingMode.MENU)
        assertEquals("退出阅读模式", ReadingMode.EXIT)
        assertTrue(ReadingMode.canEnter(locked = false, missing = false))
        assertFalse(ReadingMode.canEnter(locked = true, missing = false))
        assertEquals(ReadingMode.LOCKED, ReadingMode.refuseIfLocked(true, false))
        assertNull(ReadingMode.refuseIfLocked(false, false))
        assertTrue(ReadingMode.LOCKED.contains("锁定"))
        assertTrue(ReadingMode.LOCAL_ONLY.contains("不会上传"))
    }

    @Test
    fun upcomingRemindersHideLockedTitlesAndSkipFinishedOneShots() {
        val now = 1_800_000_000_000L
        val openNote = note("n1", "可见标题", encrypted = false)
        val lockedNote = note("n2", "秘密标题", encrypted = true, notebook = "locked-book")
        val upcoming = reminder("r1", "n1", now + 3_600_000L, RepeatRules.NONE)
        val finished = reminder("r2", "n1", now - 3_600_000L, RepeatRules.NONE)
        val locked = reminder("r3", "n2", now + 7_200_000L, RepeatRules.NONE)
        val daily = ReminderEntity(
            uuid = "daily",
            noteUuid = null,
            type = ReminderTypes.DAILY_WRITE,
            eventAt = now + 1_800_000L,
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.DAILY,
            enabled = true,
            requestCode = 1,
            updatedAt = now,
        )
        val countdown = CountdownEntity(
            uuid = "c1",
            title = "考试",
            eventAt = now + 86_400_000L,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = now,
            updatedAt = now,
            pinned = false,
        )
        val countdownReminder = ReminderEntity(
            uuid = "countdown:c1",
            noteUuid = null,
            type = ReminderTypes.COUNTDOWN,
            eventAt = now + 10_000_000L,
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.NONE,
            enabled = true,
            requestCode = 2,
            updatedAt = now,
        )
        val items = UpcomingReminders.collect(
            reminders = listOf(upcoming, finished, locked, daily, countdownReminder),
            notes = mapOf(openNote.uuid to openNote, lockedNote.uuid to lockedNote),
            countdowns = mapOf(countdown.uuid to countdown),
            noteTitle = { it.title },
            notebookLocked = { it.uuid == lockedNote.uuid },
            appLockOn = false,
            now = now,
        )
        assertTrue(items.none { it.id == finished.uuid })
        assertEquals("可见标题", items.first { it.id == upcoming.uuid }.title)
        assertEquals(UpcomingReminders.GENERIC_NOTE, items.first { it.id == locked.uuid }.title)
        assertTrue(items.first { it.id == locked.uuid }.titleHidden)
        assertFalse(items.first { it.id == locked.uuid }.canOpen)
        assertEquals(UpcomingReminderKind.DAILY, items.first { it.kind == UpcomingReminderKind.DAILY }.kind)
        assertEquals("考试", items.first { it.kind == UpcomingReminderKind.COUNTDOWN }.title)
        assertTrue(UpcomingReminders.DELIVERY_NOTICE.contains("不等于保证送达"))
        assertTrue(SettingsSearch.search("即将到来").any { it.id == "upcoming-reminders" })
        assertTrue(SettingsSearch.search("倒数日提醒").any { it.id == "upcoming-reminders" })

        val hidden = UpcomingReminders.collect(
            reminders = listOf(upcoming, countdownReminder),
            notes = mapOf(openNote.uuid to openNote),
            countdowns = mapOf(countdown.uuid to countdown),
            noteTitle = { it.title },
            notebookLocked = { false },
            appLockOn = true,
            now = now,
        )
        assertEquals(UpcomingReminders.GENERIC_NOTE, hidden.first { it.kind == UpcomingReminderKind.NOTE }.title)
        assertEquals(UpcomingReminders.GENERIC_COUNTDOWN, hidden.first { it.kind == UpcomingReminderKind.COUNTDOWN }.title)
        assertFalse(hidden.any { it.title.contains("可见") || it.title.contains("考试") })
    }

    private fun note(uuid: String, title: String, encrypted: Boolean, notebook: String? = null) = NoteEntity(
        uuid = uuid,
        title = title,
        bodyJson = "{}",
        notebookUuid = notebook,
        createdAt = 1,
        updatedAt = 1,
        pinnedAt = null,
        deletedAt = null,
        paperId = "sand",
        charCount = title.length,
        attachmentCount = 0,
        encrypted = encrypted,
        revision = 1,
        deviceId = "dev",
        dirty = false,
    )

    private fun reminder(uuid: String, noteUuid: String, eventAt: Long, repeat: String) = ReminderEntity(
        uuid = uuid,
        noteUuid = noteUuid,
        type = ReminderTypes.NOTE,
        eventAt = eventAt,
        leadTimeMinutes = 0,
        repeatRule = repeat,
        enabled = true,
        requestCode = uuid.hashCode(),
        updatedAt = 1,
    )
}
