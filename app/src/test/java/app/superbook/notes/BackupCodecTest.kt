package app.superbook.notes

import app.superbook.notes.backup.BackupAttachment
import app.superbook.notes.backup.BackupCodec
import app.superbook.notes.backup.BackupNote
import app.superbook.notes.backup.BackupNotebook
import app.superbook.notes.backup.BackupPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    @Test
    fun encryptsWholeArchiveIncludingAttachments() {
        val secret = "attachment-plain-bytes-should-not-leak".encodeToByteArray()
        val payload = BackupPayload(
            notes = listOf(
                BackupNote("n1", "标题", "{}", null, 1, 2, null, null, "sand", 2, 1, false, 1, "dev")
            ),
            notebooks = listOf(
                BackupNotebook("b1", "日记", 0, 1, 1, null, false, null, null, 210000, 1)
            ),
            attachments = listOf(
                BackupAttachment("a1", "n1", "IMAGE", "n1/a1.jpg", "image/jpeg", secret.size.toLong(), 1, false, "n1/a1.jpg")
            ),
            reminders = emptyList(),
            countdowns = emptyList(),
        )
        val blob = BackupCodec.encode("backup-pass".toCharArray(), payload, mapOf("n1/a1.jpg" to secret))
        assertTrue(BackupCodec.looksEncrypted(blob))
        val asText = blob.decodeToString()
        assertFalse(asText.contains("attachment-plain-bytes-should-not-leak"))
        assertFalse(blob.toList().windowed(secret.size).any { it.toByteArray().contentEquals(secret) })
        val (decoded, files) = BackupCodec.decode("backup-pass".toCharArray(), blob)
        assertEquals("标题", decoded.notes.single().title)
        assertTrue(files.getValue("n1/a1.jpg").contentEquals(secret))
    }

    @Test(expected = IllegalArgumentException::class)
    fun wrongPasswordFails() {
        val payload = BackupPayload(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val blob = BackupCodec.encode("right".toCharArray(), payload, emptyMap())
        BackupCodec.decode("wrong".toCharArray(), blob)
    }

    @Test(expected = IllegalArgumentException::class)
    fun truncatedHeaderFailsCleanly() {
        val payload = BackupPayload(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val blob = BackupCodec.encode("backup-pass".toCharArray(), payload, emptyMap())
        BackupCodec.decode("backup-pass".toCharArray(), blob.copyOf(10))
    }
}
