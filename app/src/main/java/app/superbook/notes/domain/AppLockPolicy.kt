package app.superbook.notes.domain

object AppLockPolicy {
    const val LEGACY_MIN_LENGTH = 4
    const val NEW_MIN_LENGTH = 6

    fun existingPasswordAccepted(password: String): Boolean = password.length >= LEGACY_MIN_LENGTH

    fun newPasswordAccepted(password: String): Boolean = password.length >= NEW_MIN_LENGTH

    fun newPasswordError(password: String): String? =
        if (newPasswordAccepted(password)) null else "新密码至少 ${NEW_MIN_LENGTH} 位"

    fun canDisable(lockEnabled: Boolean, currentPasswordMatches: Boolean): Boolean =
        lockEnabled && currentPasswordMatches

    const val FORGET_WARNING =
        "如果忘记应用锁密码，只能卸载应用后重装，无法找回。卸载会删除本机全部笔记和附件。"
}
