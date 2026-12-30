package com.sunplus.editor

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Supabase Auth REST client. Stores user session locally; privileged keys are never included. */
object EshraAccountAuth {
    private const val PREFS = "eshra_account_session"
    private const val BASE = EshraSubscriptionApi.SUPABASE_URL
    private const val KEY = EshraSubscriptionApi.PUBLISHABLE_KEY

    data class Session(val accessToken: String, val refreshToken: String, val userId: String, val email: String)

    fun session(context: Context): Session? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val access = p.getString("access", "").orEmpty()
        val uid = p.getString("uid", "").orEmpty()
        if (access.isBlank() || uid.isBlank()) return null
        return Session(access, p.getString("refresh", "").orEmpty(), uid, p.getString("email", "").orEmpty())
    }

    fun signUp(context: Context, email: String, password: String): JSONObject = auth(context, "signup", email, password, true)
    fun signIn(context: Context, email: String, password: String): JSONObject = auth(context, "token?grant_type=password", email, password, true)

    fun resetPassword(email: String): JSONObject {
        val payload = JSONObject().put("email", email.trim())
        return request("/auth/v1/recover", payload)
    }

    fun validSession(context: Context): Session? {
        val current = session(context) ?: return null
        // Validate token via Auth getUser; if expired, refresh using stored refresh token.
        try {
            val conn = (URL("$BASE/auth/v1/user").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 10000; readTimeout = 12000
                setRequestProperty("apikey", KEY); setRequestProperty("Authorization", "Bearer ${current.accessToken}")
            }
            val code = conn.responseCode; conn.disconnect()
            if (code in 200..299) return current
        } catch (_: Exception) { /* try refresh below */ }
        if (current.refreshToken.isBlank()) { signOut(context); return null }
        return try {
            val result = request("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", current.refreshToken))
            val user = result.optJSONObject("user") ?: JSONObject()
            val refreshed = Session(result.optString("access_token"), result.optString("refresh_token"), user.optString("id",current.userId), user.optString("email",current.email))
            if (refreshed.accessToken.isBlank()) { signOut(context); null } else {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("access",refreshed.accessToken).putString("refresh",refreshed.refreshToken).putString("uid",refreshed.userId).putString("email",refreshed.email).apply()
                refreshed
            }
        } catch (_: Exception) { null }
    }

    fun signOut(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }

    private fun auth(context: Context, path: String, email: String, password: String, persist: Boolean): JSONObject {
        val json = request("/auth/v1/$path", JSONObject().put("email", email.trim()).put("password", password))
        if (persist && json.has("access_token")) {
            val user = json.optJSONObject("user") ?: JSONObject()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("access", json.optString("access_token"))
                .putString("refresh", json.optString("refresh_token"))
                .putString("uid", user.optString("id"))
                .putString("email", user.optString("email", email.trim())).apply()
        }
        return json
    }

    private fun request(path: String, body: JSONObject): JSONObject {
        val conn = (URL("$BASE$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 20000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", KEY); setRequestProperty("Authorization", "Bearer $KEY")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val result = JSONObject(raw.ifBlank { "{}" })
            if (code !in 200..299) throw Exception(result.optString("msg", result.optString("message", result.optString("error_description", "فشل طلب الحساب (HTTP $code)"))))
            return result
        } finally { conn.disconnect() }
    }
}
