package app.superbook.notes.account

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class AccountException(message: String) : Exception(message)

class AccountClient(
    private val baseUrl: String,
    private val publishableKey: String,
) {
    fun signUp(email: String, password: String): AccountSession {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = post("/auth/v1/signup", payload, bearer = publishableKey)
        parseSession(response)?.let { return it }
        return signIn(email, password)
    }

    fun signIn(email: String, password: String): AccountSession {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = post("/auth/v1/token?grant_type=password", payload, bearer = publishableKey)
        return parseSession(response) ?: throw AccountException("登录成功但未返回会话")
    }

    fun refresh(refreshToken: String): AccountSession {
        val payload = JSONObject().put("refresh_token", refreshToken)
        val response = post("/auth/v1/token?grant_type=refresh_token", payload, bearer = publishableKey)
        return parseSession(response) ?: throw AccountException("无法刷新登录状态")
    }

    fun signOut(accessToken: String) {
        runCatching {
            post("/auth/v1/logout", JSONObject(), bearer = accessToken)
        }
    }

    fun updatePassword(accessToken: String, newPassword: String) {
        val payload = JSONObject().put("password", newPassword)
        request("PUT", "/auth/v1/user", payload, bearer = accessToken)
    }

    private fun parseSession(json: JSONObject): AccountSession? {
        val access = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
        val refresh = json.optString("refresh_token").takeIf { it.isNotBlank() } ?: return null
        val user = json.optJSONObject("user") ?: JSONObject()
        val userId = user.optString("id").ifBlank { json.optString("user_id") }
        val email = user.optString("email")
        if (userId.isBlank() || email.isBlank()) return null
        val expiresAt = when {
            json.has("expires_at") && json.optLong("expires_at") > 0L -> json.optLong("expires_at") * 1000L
            json.has("expires_in") -> System.currentTimeMillis() + json.optLong("expires_in") * 1000L
            else -> System.currentTimeMillis() + 3_600_000L
        }
        return AccountSession(userId, email, access, refresh, expiresAt)
    }

    private fun post(path: String, body: JSONObject, bearer: String): JSONObject =
        request("POST", path, body, bearer)

    private fun request(method: String, path: String, body: JSONObject, bearer: String): JSONObject {
        val target = URL(baseUrl.trimEnd('/') + path)
        if (!target.protocol.equals("https", ignoreCase = true) ||
            target.host != "xsvfkuwlmrarneezkmmj.supabase.co"
        ) {
            throw AccountException("账号服务地址无效")
        }
        val connection = (target.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 15_000
            requestMethod = method
            doOutput = true
            setRequestProperty("apikey", publishableKey)
            setRequestProperty("Authorization", "Bearer $bearer")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { if (raw.isBlank()) JSONObject() else JSONObject(raw) }.getOrElse { JSONObject() }
            if (code !in 200..299) {
                val errorCode = json.optString("error_code").ifBlank { json.optString("error") }
                val message = json.optString("msg").ifBlank {
                    json.optString("error_description").ifBlank { json.optString("message") }
                }
                throw AccountException(AccountErrors.fromAuth(errorCode, message, code))
            }
            return json
        } catch (error: AccountException) {
            throw error
        } catch (_: IOException) {
            throw AccountException(AccountErrors.network())
        } finally {
            connection.disconnect()
        }
    }
}
