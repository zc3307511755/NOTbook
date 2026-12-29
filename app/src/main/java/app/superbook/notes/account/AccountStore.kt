package app.superbook.notes.account

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

interface AccountStore {
    fun load(): AccountSession?
    fun save(session: AccountSession)
    fun clear()
}

class MemoryAccountStore : AccountStore {
    @Volatile
    private var session: AccountSession? = null

    override fun load(): AccountSession? = session

    override fun save(session: AccountSession) {
        this.session = session
    }

    override fun clear() {
        session = null
    }
}

class EncryptedAccountStore(context: Context) : AccountStore {
    private val prefs: SharedPreferences? = createPrefs(context.applicationContext)
    private val memory = MemoryAccountStore()

    override fun load(): AccountSession? {
        val stored = prefs ?: return memory.load()
        val userId = stored.getString(KEY_USER_ID, null) ?: return null
        val email = stored.getString(KEY_EMAIL, null) ?: return null
        val access = stored.getString(KEY_ACCESS, null) ?: return null
        val refresh = stored.getString(KEY_REFRESH, null) ?: return null
        val expires = stored.getLong(KEY_EXPIRES, 0L)
        if (userId.isBlank() || email.isBlank() || access.isBlank() || refresh.isBlank()) return null
        return AccountSession(userId, email, access, refresh, expires)
    }

    override fun save(session: AccountSession) {
        memory.save(session)
        prefs?.edit()
            ?.putString(KEY_USER_ID, session.userId)
            ?.putString(KEY_EMAIL, session.email)
            ?.putString(KEY_ACCESS, session.accessToken)
            ?.putString(KEY_REFRESH, session.refreshToken)
            ?.putLong(KEY_EXPIRES, session.expiresAtEpochMs)
            ?.apply()
    }

    override fun clear() {
        memory.clear()
        prefs?.edit()?.clear()?.apply()
    }

    companion object {
        private const val PREFS = "superbook_account_session"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_EXPIRES = "expires_at"

        private fun createPrefs(context: Context): SharedPreferences? {
            return runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    PREFS,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            }.getOrNull()
        }
    }
}
