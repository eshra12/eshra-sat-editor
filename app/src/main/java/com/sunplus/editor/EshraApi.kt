package com.sunplus.editor

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Client for the ESHRA SAT Edge Function. No service-role key is stored in the APK. */
object EshraApi {
    const val ENDPOINT = "https://gzdqkfpiwqyplluhsefb.supabase.co/functions/v1/eshra-api"
    private const val PREFS = "eshra_access"

    fun deviceId(context: Context): String {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = p.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = "ESHRA-" + UUID.randomUUID().toString().uppercase()
        p.edit().putString("device_id", created).apply()
        return created
    }

    fun ownerToken(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("owner_token", null)
    fun saveOwnerToken(context: Context, token: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("owner_token", token).apply() }

    fun pairOwner(context: Context, setupSecret: String): JSONObject {
        val request = devicePayload(context, "pair_owner")
            .put("setup_secret", setupSecret)
        val result = call(request)
        val token = result.optString("owner_token", "")
        if (result.optBoolean("success") && token.isNotBlank()) {
            saveOwnerToken(context, token)
        }
        return result
    }

    fun call(payload: JSONObject, bearer: String? = null): JSONObject {
        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $bearer")
        }
        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(body) } catch (_: Exception) { JSONObject().put("error", body.ifBlank { "HTTP ${conn.responseCode}" }) }
            if (conn.responseCode !in 200..299 && !json.has("error")) json.put("error", "HTTP ${conn.responseCode}")
            json
        } finally { conn.disconnect() }
    }

    fun devicePayload(context: Context, action: String): JSONObject = JSONObject()
        .put("action", action)
        .put("device_id", deviceId(context))
        .put("device_name", "${Build.MANUFACTURER} ${Build.MODEL}".take(100))

    fun error(json: JSONObject): String = json.optString("error", json.optString("message", "حدث خطأ في الاتصال"))
}
