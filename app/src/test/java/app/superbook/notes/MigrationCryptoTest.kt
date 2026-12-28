package app.superbook.notes

import app.superbook.notes.migration.MigrationCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MigrationCryptoTest {
    @Test
    fun payloadIsEncryptedOnTheWire() {
        val receiver = MigrationCrypto.generateKeyPair()
        val sender = MigrationCrypto.generateKeyPair()
        val pin = "123456"
        val sendKey = MigrationCrypto.deriveSessionKey(sender.private, receiver.public, pin)
        val recvKey = MigrationCrypto.deriveSessionKey(receiver.private, sender.public, pin)
        val payload = "SBK1-secret-backup-bytes".encodeToByteArray()
        val wire = MigrationCrypto.encrypt(payload, sendKey)
        assertFalse(wire.decodeToString().contains("secret-backup"))
        assertArrayEquals(payload, MigrationCrypto.decrypt(wire, recvKey))
    }
}
