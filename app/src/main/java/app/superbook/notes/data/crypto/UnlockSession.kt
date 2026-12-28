package app.superbook.notes.data.crypto

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.crypto.SecretKey

/**
 * In-memory unlock state. Encrypted notebook keys never persist in plaintext.
 */
class UnlockSession {
    @Volatile
    var appUnlocked: Boolean = false
        private set

    private val notebookKeys = mutableMapOf<String, SecretKey>()
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    fun unlockApp() {
        appUnlocked = true
        bump()
    }

    fun lockApp() {
        appUnlocked = false
        notebookKeys.clear()
        bump()
    }

    fun unlockNotebook(uuid: String, key: SecretKey) {
        notebookKeys[uuid] = key
        bump()
    }

    fun lockNotebook(uuid: String) {
        notebookKeys.remove(uuid)
        bump()
    }

    private fun bump() {
        _revision.value = _revision.value + 1
    }

    fun notebookKey(uuid: String): SecretKey? = notebookKeys[uuid]

    fun isNotebookUnlocked(uuid: String): Boolean = notebookKeys.containsKey(uuid)

    fun unlockedNotebookIds(): Set<String> = notebookKeys.keys.toSet()
}
