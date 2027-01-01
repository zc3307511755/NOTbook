package app.superbook.notes.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.superbook.notes.data.crypto.CryptoEngine
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Wraps the recovery passphrase with an Android Keystore AES key.
 * Preferences store only the wrapped blob, never the passphrase or a raw key.
 */
class AutoBackupSecretStore(private val context: Context) {
    fun wrapAndStore(passphrase: CharArray): Boolean {
        return try {
            val key = getOrCreateKey() ?: return false
            val plain = passphrase.concatToString().encodeToByteArray()
            val wrapped = CryptoEngine.encrypt(plain, key)
            plain.fill(0)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun unwrap(): CharArray? {
        return try {
            val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_WRAPPED, null)
                ?: return null
            val key = existingKey() ?: return null
            val plain = CryptoEngine.decrypt(Base64.decode(stored, Base64.NO_WRAP), key)
            val chars = plain.decodeToString().toCharArray()
            plain.fill(0)
            chars
        } catch (_: Exception) {
            null
        }
    }

    fun hasWrappedSecret(): Boolean {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_WRAPPED, null)
        return !stored.isNullOrBlank() && existingKey() != null
    }

    fun clear() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_WRAPPED).apply()
        runCatching {
            val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey? {
        existingKey()?.let { return it }
        return try {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun existingKey(): SecretKey? {
        return try {
            val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            store.getKey(ALIAS, null) as? SecretKey
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "superbook_auto_backup"
        private const val PREFS = "superbook_auto_backup_secret"
        private const val KEY_WRAPPED = "wrapped"
    }
}
