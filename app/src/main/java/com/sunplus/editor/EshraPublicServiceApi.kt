package com.sunplus.editor

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Client for the public ESHRA SAT PRO Edge Function. Never place a service-role key in the APK. */
object EshraPublicServiceApi {
    const val SUPABASE_URL = "https://ouwrwhuuzzqwlapsgghr.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_dGVSbA9VwQTeESU8K_0GRA_qMEIARYj"
    private const val FUNCTION_URL = "$SUPABASE_URL/functions/v1/eshra-api"



    fun appVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (_: Exception) { "unknown" }

    fun appVersionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (_: Exception) { 0L }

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

    // Public app access: no account/device registration and no subscription checks.
    fun checkAppStatus(context: Context): JSONObject = call("get_app_status")

    fun checkMessages(context: Context): JSONObject = call("get_messages", JSONObject())

    fun checkUpdate(context: Context): JSONObject = call(
        "check_update", JSONObject()
            .put("app_version", appVersion(context))
            .put("version_code", appVersionCode(context))
    )

    fun messagesFrom(result: JSONObject): JSONArray = result.optJSONArray("messages") ?: JSONArray()
}
