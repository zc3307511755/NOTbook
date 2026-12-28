package app.superbook.notes

import app.superbook.notes.data.crypto.CryptoEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoEngineTest {
    @Test
    fun aesGcmRoundTrip() {
        val key = CryptoEngine.aesKey(CryptoEngine.newDek())
        val plain = "超级本加密测试".encodeToByteArray()
        val blob = CryptoEngine.encrypt(plain, key)
        assertFalse(blob.contentEquals(plain))
        assertArrayEquals(plain, CryptoEngine.decrypt(blob, key))
    }

    @Test
    fun passwordHashIsNotMd5AndMatches() {
        val salt = CryptoEngine.newSalt()
        val hash = CryptoEngine.hashPassword("correct-horse".toCharArray(), salt)
        assertTrue(hash.size == 32)
        assertTrue(CryptoEngine.passwordMatches("correct-horse".toCharArray(), salt, hash))
        assertFalse(CryptoEngine.passwordMatches("wrong".toCharArray(), salt, hash))
    }

    @Test
    fun wrapAndUnwrapDek() {
        val kek = CryptoEngine.deriveKey("notebook-pass".toCharArray(), CryptoEngine.newSalt())
        val dek = CryptoEngine.newDek()
        val wrapped = CryptoEngine.wrapKey(dek, kek)
        val unwrapped = CryptoEngine.unwrapKey(wrapped, kek)
        assertArrayEquals(dek, unwrapped.encoded)
    }
}
