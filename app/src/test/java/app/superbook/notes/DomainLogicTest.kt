package app.superbook.notes

import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.CountdownMath
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.domain.TrashPolicy
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DomainLogicTest {
    @Test
    fun titleComesFromFirstLine() {
        val doc = NoteDocument(listOf(NoteBlock.Paragraph(text = "第一行标题\n第二行")))
        assertEquals("第一行标题", doc.titleFromFirstLine())
    }

    @Test
    fun documentRoundTrip() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "正文", firstLineIndent = true),
                NoteBlock.Todo(text = "买牛奶", checked = true),
            )
        )
        val parsed = NoteDocument.parse(NoteDocument.stringify(doc))
        assertEquals(2, parsed.blocks.size)
        assertTrue((parsed.blocks[1] as NoteBlock.Todo).checked)
    }

    @Test
    fun reminderRepeatAdvances() {
        val start = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = start + 3 * 86_400_000L
        val next = ReminderMath.nextEventAt(start, RepeatRules.DAILY, now)
        assertTrue(next > now)
    }

    @Test
    fun pastOneShotReminderIsExpired() {
        val now = 1_000_000L
        assertTrue(ReminderMath.oneShotExpired(now - 60_000L, 0, RepeatRules.NONE, now))
        assertFalse(ReminderMath.oneShotExpired(now + 60_000L, 0, RepeatRules.NONE, now))
        assertFalse(ReminderMath.oneShotExpired(now - 60_000L, 0, RepeatRules.DAILY, now))
    }

    @Test
    fun repeatingReminderWithLeadAdvancesPastCurrentFire() {
        val eventAt = 1_000_000L
        val lead = 15
        val fireAt = ReminderMath.fireAt(eventAt, lead)
        val next = ReminderMath.nextEventToFire(eventAt, lead, RepeatRules.DAILY, fireAt)
        assertTrue(next != null && next > eventAt)
        assertEquals(null, ReminderMath.nextEventToFire(eventAt, lead, RepeatRules.NONE, fireAt))
    }

    @Test
    fun trashExpiresAfterThirtyDays() {
        val deleted = 1_000_000L
        assertFalse(TrashPolicy.isExpired(deleted, deleted + 29 * 86_400_000L))
        assertTrue(TrashPolicy.isExpired(deleted, deleted + 30 * 86_400_000L))
    }

    @Test
    fun countdownCountsDown() {
        val now = CountdownMath.startOfDay(System.currentTimeMillis())
        val event = now + 5 * 86_400_000L
        assertEquals(5, CountdownMath.daysBetween(event, now, countDown = true, repeatYearly = false))
        assertEquals(-5, CountdownMath.daysBetween(event, now, countDown = false, repeatYearly = false))
    }
}
