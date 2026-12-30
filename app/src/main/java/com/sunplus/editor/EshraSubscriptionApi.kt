package com.sunplus.editor

import android.content.Context
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Client for the public ESHRA SAT PRO Edge Function. Never place a service-role key in the APK. */
object EshraSubscriptionApi {
    const val SUPABASE_URL = "https://ouwrwhuuzzqwlapsgghr.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_dGVSbA9VwQTeESU8K_0GRA_qMEIARYj"
    private const val FUNCTION_URL = "$SUPABASE_URL/functions/v1/eshra-api"

    fun deviceId(context: Context): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return androidId.ifBlank { "eshra-${Build.FINGERPRINT.hashCode()}-${Build.MODEL.hashCode()}" }
    }

    fun appVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (_: Exception) { "unknown" }

    @Throws(Exception::class)
    fun call(action: String, payload: JSONObject = JSONObject(), accessToken: String? = null): JSONObject {
        val request = JSONObject(payload.toString()).put("action", action)
        val conn = (URL(FUNCTION_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("apikey", PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer ${accessToken?.takeIf { it.isNotBlank() } ?: PUBLISHABLE_KEY}")
        }
        try {
            conn.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject().put("error", raw.ifBlank { "HTTP $code" }) }
            if (code !in 200..299 || json.optBoolean("success", true).not()) {
                throw Exception(json.optString("error", json.optString("message", "تعذر إكمال الطلب (HTTP $code)")))
            }
            return json
        } finally { conn.disconnect() }
    }

    fun register(context: Context): JSONObject {
        val session = EshraAccountAuth.validSession(context)
        val payload = JSONObject()
            .put("device_id", deviceId(context))
            .put("device_name", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            .put("app_version", appVersion(context))
            .put("android_version", Build.VERSION.RELEASE)
        return if (session != null) call("account_register_device", payload, session.accessToken)
               else call("register_device", payload)
    }

    fun checkSubscription(context: Context): JSONObject {
        val session = EshraAccountAuth.validSession(context)
        val payload = JSONObject().put("device_id", deviceId(context))
        return if (session != null) call("account_check_subscription", payload, session.accessToken)
               else call("check_subscription", payload)
    }

    fun checkMessages(context: Context): JSONObject {
        val session = EshraAccountAuth.validSession(context)
        return call("get_messages", JSONObject().put("device_id", deviceId(context)), session?.accessToken)
    }

    fun checkUpdate(context: Context): JSONObject = call(
        "check_update", JSONObject()
            .put("device_id", deviceId(context))
            .put("app_version", appVersion(context))
    )

    fun messagesFrom(result: JSONObject): JSONArray = result.optJSONArray("messages") ?: JSONArray()
}
