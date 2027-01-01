package app.superbook.notes

import app.superbook.notes.backup.BackupAttachment
import app.superbook.notes.backup.BackupCheckStatus
import app.superbook.notes.backup.BackupCodec
import app.superbook.notes.backup.BackupIntegrity
import app.superbook.notes.backup.BackupNote
import app.superbook.notes.backup.BackupNotebook
import app.superbook.notes.backup.BackupPayload
import app.superbook.notes.domain.AppLockPolicy
import app.superbook.notes.domain.BackupReminder
import app.superbook.notes.domain.CountdownMath
import app.superbook.notes.domain.DataIntegrity
import app.superbook.notes.domain.TrashRestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseLogicTest {
    @Test
    fun backupIntegrityRejectsWrongPasswordAndCorruptFile() {
        val payload = BackupPayload(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val blob = BackupCodec.encode("right-pass".toCharArray(), payload, emptyMap())
        val wrong = BackupIntegrity.verify("wrong-pass".toCharArray(), blob)
        assertEquals(BackupCheckStatus.WRONG_PASSWORD, wrong.status)
        val corrupt = BackupIntegrity.verify("right-pass".toCharArray(), blob.copyOf(12))
        assertEquals(BackupCheckStatus.CORRUPT, corrupt.status)
        val tampered = blob.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0x01).toByte()
        val auth = BackupIntegrity.verify("right-pass".toCharArray(), tampered)
        assertTrue(auth.status == BackupCheckStatus.WRONG_PASSWORD || auth.status == BackupCheckStatus.CORRUPT)
        assertFalse(auth.ok)
    }

    @Test
    fun backupIntegrityRejectsMissingAttachmentAndChecksumMismatch() {
        val secret = "payload-bytes".encodeToByteArray()
        val payload = BackupPayload(
            notes = listOf(BackupNote("n1", "标题", "{}", null, 1, 2, null, null, "sand", 2, 1, false, 1, "dev")),
            notebooks = listOf(BackupNotebook("b1", "日记", 0, 1, 1, null, false, null, null, 210000, 1)),
            attachments = listOf(
                BackupAttachment(
                    "a1", "n1", "IMAGE", "n1/a1.jpg", "image/jpeg", secret.size.toLong(), 1, false, "n1/a1.jpg",
                    BackupIntegrity.sha256B64(secret),
                ),
            ),
            reminders = emptyList(),
            countdowns = emptyList(),
        )
        val missing = BackupIntegrity.verifyPayload(payload, emptyMap())
        assertEquals(BackupCheckStatus.MISSING_ATTACHMENT, missing.status)
        val mismatch = BackupIntegrity.verifyPayload(payload, mapOf("n1/a1.jpg" to "other".encodeToByteArray()))
        assertEquals(BackupCheckStatus.CHECKSUM_MISMATCH, mismatch.status)
        val ok = BackupIntegrity.verifyPayload(payload, mapOf("n1/a1.jpg" to secret))
        assertTrue(ok.ok)
    }

    @Test
    fun oldBackupWithoutChecksumStillVerifiesWhenAttachmentPresent() {
        val secret = "legacy".encodeToByteArray()
        val payload = BackupPayload(
            notes = emptyList(),
            notebooks = emptyList(),
            attachments = listOf(
                BackupAttachment("a1", "n1", "IMAGE", "n1/a1.jpg", "image/jpeg", secret.size.toLong(), 1, false, "n1/a1.jpg"),
            ),
            reminders = emptyList(),
            countdowns = emptyList(),
        )
        val blob = BackupCodec.encode("backup-pass".toCharArray(), payload, mapOf("n1/a1.jpg" to secret))
        val checked = BackupIntegrity.verify("backup-pass".toCharArray(), blob)
        assertTrue(checked.ok)
    }

    @Test
    fun trashNotebookRestoreRules() {
        assertEquals(
            TrashRestore.NoteRestoreAction.RESTORE_NOTE,
            TrashRestore.noteAction(null, notebookExists = false, notebookDeleted = false),
        )
        assertEquals(
            TrashRestore.NoteRestoreAction.RESTORE_NOTE_AND_NOTEBOOK,
            TrashRestore.noteAction("nb", notebookExists = true, notebookDeleted = true),
        )
        assertEquals(
            TrashRestore.NoteRestoreAction.NOTEBOOK_MISSING,
            TrashRestore.noteAction("nb", notebookExists = false, notebookDeleted = false),
        )
        assertEquals(30, TrashRestore.remainingDays(1_000L, 1_000L))
        assertEquals(0, TrashRestore.remainingDays(1_000L, 1_000L + 30 * 86_400_000L))
    }

    @Test
    fun countdownWordingWhenCountdownOff() {
        assertEquals("5 天了", CountdownMath.wording(-5, countDown = false))
        assertEquals("5 天后", CountdownMath.wording(5, countDown = true))
        assertEquals("2 天前", CountdownMath.wording(-2, countDown = true))
    }

    @Test
    fun lockOffRequiresCurrentPasswordAndNewPasswordsAreLonger() {
        assertTrue(AppLockPolicy.existingPasswordAccepted("1234"))
        assertFalse(AppLockPolicy.newPasswordAccepted("1234"))
        assertTrue(AppLockPolicy.newPasswordAccepted("123456"))
        assertTrue(AppLockPolicy.canDisable(lockEnabled = true, currentPasswordMatches = true))
        assertFalse(AppLockPolicy.canDisable(lockEnabled = true, currentPasswordMatches = false))
        assertFalse(AppLockPolicy.canDisable(lockEnabled = false, currentPasswordMatches = true))
    }

    @Test
    fun backupReminderAfterSevenDays() {
        val now = 10_000_000_000L
        assertTrue(BackupReminder.needsReminder(null, now))
        assertTrue(BackupReminder.needsReminder(now - BackupReminder.INTERVAL_MS, now))
        assertFalse(BackupReminder.needsReminder(now - BackupReminder.INTERVAL_MS + 1, now))
    }

    @Test
    fun integrityCheckFindsMissingAndOrphanWithoutDeleting() {
        val report = DataIntegrity.evaluate(
            attachmentPaths = listOf("n1/a.jpg", "n1/missing.jpg"),
            existingAttachmentFiles = listOf("n1/a.jpg", "orphan.bin"),
            referencedBackgrounds = listOf("/tmp/bg.jpg"),
            existingBackgrounds = emptyList(),
        )
        assertEquals(1, report.missingAttachments.size)
        assertEquals(1, report.orphanFiles.size)
        assertEquals(1, report.missingBackgrounds.size)
        assertTrue(report.chineseSummary().contains("没有自动删除"))
    }
}
