package app.superbook.notes

import app.superbook.notes.account.AccountErrors
import app.superbook.notes.account.AccountSession
import app.superbook.notes.account.AccountValidation
import app.superbook.notes.account.MemoryAccountStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountValidationTest {
    @Test
    fun emailAndPasswordRules() {
        assertEquals("请输入邮箱", AccountValidation.emailError(" "))
        assertEquals("邮箱格式不正确", AccountValidation.emailError("not-an-email"))
        assertNull(AccountValidation.emailError("  user@example.com "))
        assertEquals("密码至少 6 位", AccountValidation.passwordError("123"))
        assertNull(AccountValidation.passwordError("123456"))
        assertEquals("两次输入的密码不一致", AccountValidation.confirmError("abcdef", "abcdeg"))
    }

    @Test
    fun authErrorsStayUserFacing() {
        assertEquals("邮箱或密码不正确", AccountErrors.fromAuth("invalid_credentials", "Invalid login credentials", 400))
        assertEquals("该邮箱已注册，请直接登录", AccountErrors.fromAuth("user_already_exists", "User already registered", 422))
        assertEquals("网络不可用，请检查连接后重试", AccountErrors.network())
    }

    @Test
    fun sessionStoreRoundTripHidesTokensInToString() {
        val store = MemoryAccountStore()
        val session = AccountSession(
            userId = "user-1",
            email = "user@example.com",
            accessToken = "access-secret",
            refreshToken = "refresh-secret",
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L,
        )
        store.save(session)
        assertEquals("user@example.com", store.load()?.email)
        assertFalse(session.toString().contains("access-secret"))
        assertFalse(session.toString().contains("refresh-secret"))
        store.clear()
        assertNull(store.load())
        assertTrue(session.expiresSoon(nowMs = session.expiresAtEpochMs))
    }
}
