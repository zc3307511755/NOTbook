package app.superbook.notes.data.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Real authenticated encryption for app lock, notebooks, backups and LAN payloads.
 * Passwords are stretched with PBKDF2-HMAC-SHA256; payloads use AES-256-GCM.
 */
object CryptoEngine {
    const val PBKDF2_ITERATIONS = 210_000
    const val KEY_BITS = 256
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val random = SecureRandom()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { random.nextBytes(it) }

    fun newSalt(): ByteArray = randomBytes(SALT_BYTES)

    fun newIv(): ByteArray = randomBytes(IV_BYTES)

    fun newDek(): ByteArray = randomBytes(KEY_BITS / 8)

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun hashPassword(password: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        return deriveKey(password, salt, iterations).encoded
    }

    fun passwordMatches(password: CharArray, salt: ByteArray, expected: ByteArray, iterations: Int = PBKDF2_ITERATIONS): Boolean {
        val actual = hashPassword(password, salt, iterations)
        return constantTimeEquals(actual, expected)
    }

    fun encrypt(plain: ByteArray, key: SecretKey, iv: ByteArray = newIv()): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherText = cipher.doFinal(plain)
        return iv + cipherText
    }

    fun decrypt(blob: ByteArray, key: SecretKey): ByteArray {
        require(blob.size > IV_BYTES) { "ciphertext too short" }
        val iv = blob.copyOfRange(0, IV_BYTES)
        val cipherText = blob.copyOfRange(IV_BYTES, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    fun wrapKey(dek: ByteArray, wrappingKey: SecretKey): ByteArray = encrypt(dek, wrappingKey)

    fun unwrapKey(wrapped: ByteArray, wrappingKey: SecretKey): SecretKey =
        SecretKeySpec(decrypt(wrapped, wrappingKey), "AES")

    fun aesKey(raw: ByteArray): SecretKey = SecretKeySpec(raw, "AES")

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}
