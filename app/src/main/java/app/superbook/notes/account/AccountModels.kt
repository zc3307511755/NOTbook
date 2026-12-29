package app.superbook.notes.account

data class AccountSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
) {
    fun expiresSoon(nowMs: Long = System.currentTimeMillis(), skewMs: Long = 60_000L): Boolean {
        return expiresAtEpochMs <= nowMs + skewMs
    }

    override fun toString(): String = "AccountSession(userId=$userId, email=$email)"
}

data class AccountState(
    val ready: Boolean = false,
    val signedIn: Boolean = false,
    val email: String? = null,
    val userId: String? = null,
)

object AccountValidation {
    private val emailPattern = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun normalizeEmail(raw: String): String = raw.trim()

    fun emailError(raw: String): String? {
        val email = normalizeEmail(raw)
        if (email.isEmpty()) return "请输入邮箱"
        if (!emailPattern.matches(email)) return "邮箱格式不正确"
        return null
    }

    fun passwordError(raw: String): String? {
        if (raw.isEmpty()) return "请输入密码"
        if (raw.length < 6) return "密码至少 6 位"
        return null
    }

    fun confirmError(password: String, confirm: String): String? {
        if (confirm.isEmpty()) return "请再次输入密码"
        if (password != confirm) return "两次输入的密码不一致"
        return null
    }
}

object AccountErrors {
    fun fromAuth(code: String?, message: String?, httpStatus: Int): String {
        val raw = listOfNotNull(code, message).joinToString(" ").lowercase()
        return when {
            raw.contains("invalid login") || raw.contains("invalid_credentials") ||
                raw.contains("invalid grant") -> "邮箱或密码不正确"
            raw.contains("already registered") || raw.contains("user_already_exists") ||
                raw.contains("already been registered") -> "该邮箱已注册，请直接登录"
            raw.contains("email not confirmed") || raw.contains("email_not_confirmed") ->
                "邮箱尚未确认，请稍后再试"
            raw.contains("signup_disabled") -> "当前未开放注册"
            raw.contains("over_request_rate_limit") || raw.contains("rate limit") ||
                httpStatus == 429 -> "尝试次数过多，请稍后再试"
            raw.contains("weak_password") || raw.contains("password should be") -> "密码至少 6 位"
            raw.contains("unable to validate email") || raw.contains("invalid email") -> "邮箱格式不正确"
            httpStatus == 401 || httpStatus == 403 -> "登录已失效，请重新登录"
            httpStatus in 500..599 -> "账号服务暂时不可用"
            else -> "无法完成账号操作，请稍后重试"
        }
    }

    fun network(): String = "网络不可用，请检查连接后重试"
}
