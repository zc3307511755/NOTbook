package app.superbook.notes.account

import app.superbook.notes.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AccountRepository(
    private val store: AccountStore,
    private val client: AccountClient = AccountClient(
        baseUrl = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    ),
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state.asStateFlow()

    suspend fun restore() = mutex.withLock {
        val stored = store.load()
        if (stored == null) {
            _state.value = AccountState(ready = true)
            return
        }
        val session = if (stored.expiresSoon()) {
            runCatching { client.refresh(stored.refreshToken) }.getOrElse {
                store.clear()
                _state.value = AccountState(ready = true)
                return
            }
        } else {
            stored
        }
        store.save(session)
        publish(session)
    }

    suspend fun signIn(email: String, password: String) = mutex.withLock {
        val session = client.signIn(AccountValidation.normalizeEmail(email), password)
        store.save(session)
        publish(session)
    }

    suspend fun signUp(email: String, password: String) = mutex.withLock {
        val session = client.signUp(AccountValidation.normalizeEmail(email), password)
        store.save(session)
        publish(session)
    }

    suspend fun changePassword(newPassword: String) = mutex.withLock {
        val current = store.load() ?: throw AccountException("请先登录")
        val session = if (current.expiresSoon()) {
            runCatching { client.refresh(current.refreshToken) }.getOrElse {
                store.clear()
                _state.value = AccountState(ready = true)
                throw AccountException("登录已失效，请重新登录")
            }
        } else {
            current
        }
        store.save(session)
        publish(session)
        client.updatePassword(session.accessToken, newPassword)
    }

    suspend fun signOut() = mutex.withLock {
        val current = store.load()
        if (current != null) {
            client.signOut(current.accessToken)
        }
        store.clear()
        _state.value = AccountState(ready = true)
    }

    private fun publish(session: AccountSession) {
        _state.value = AccountState(
            ready = true,
            signedIn = true,
            email = session.email,
            userId = session.userId,
        )
    }
}
