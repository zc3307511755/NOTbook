package app.superbook.notes.domain

import app.superbook.notes.data.crypto.CryptoEngine
import java.util.Locale
import javax.crypto.SecretKey

/**
 * Notebook recovery keys wrap the same data key as the notebook password.
 * Only a salt and wrapped key are stored. The recovery key itself is shown once.
 */
object RecoveryKeys {
    const val RAW_BYTES = 16
    const val CONFIRM_HINT = "请先确认已经把恢复密钥保存在安全的地方。恢复密钥只显示这一次。"

    fun generateRaw(): ByteArray = CryptoEngine.randomBytes(RAW_BYTES)

    fun format(raw: ByteArray): String {
        val hex = raw.joinToString("") { byte -> "%02X".format(byte) }
        return hex.chunked(4).joinToString("-")
    }

    fun normalize(input: String): String =
        input.uppercase(Locale.US).filter { it in '0'..'9' || it in 'A'..'F' }

    fun parse(input: String): ByteArray? {
        val hex = normalize(input)
        if (hex.length != RAW_BYTES * 2) return null
        return runCatching {
            ByteArray(RAW_BYTES) { index ->
                hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    fun derive(raw: ByteArray, salt: ByteArray, iterations: Int = CryptoEngine.PBKDF2_ITERATIONS): SecretKey {
        val chars = format(raw).toCharArray()
        return try {
            CryptoEngine.deriveKey(chars, salt, iterations)
        } finally {
            chars.fill('\u0000')
        }
    }

    fun looksLikeRecoveryKey(input: String): Boolean = parse(input) != null
}
