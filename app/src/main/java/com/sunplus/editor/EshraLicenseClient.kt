package com.sunplus.editor

import android.content.Context
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Calls the ESHRA SAT licensing Edge Function; no privileged Supabase key is shipped in the APK. */
object EshraLicenseClient {
    private const val SUPABASE_URL = "https://qiguhzwpjoytcpjcgjui.supabase.co"
    // Publishable/anon key is intentionally supplied as a build-time placeholder; the server
    // validates requests and keeps service_role exclusively in Edge Function secrets.
    private const val SUPABASE_ANON_KEY = "sb_publishable_-EUGs_uEqkHKsgO_UAJwng_r-b3UHTO"
    private const val FUNCTION_NAME = "eshra-api"

    data class Result(val ok: Boolean, val status: String, val message: String, val trialEndsAt: String? = null, val expiresAt: String? = null, val updateRequired: Boolean = false, val adminMessage: String? = null)

    fun fingerprint(context: Context): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        return sha256("ESHRA-SAT:$androidId")
    }

    fun check(context: Context): Result = request(context, "status")
    fun register(context: Context): Result = request(context, "register")
    fun redeem(context: Context, code: String): Result = request(context, "redeem", code.trim())

    private fun request(context: Context, action: String, code: String? = null): Result {
        val body = JSONObject()
            .put("action", action)
            .put("device_fingerprint", fingerprint(context))
            .put("app_version", "6.2.20")
            .put("version_code", 50)
            .put("device_model", android.os.Build.MODEL ?: "Android")
        if (!code.isNullOrBlank()) body.put("activation_code", code)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$SUPABASE_URL/functions/v1/$FUNCTION_NAME").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", SUPABASE_ANON_KEY)
                setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = JSONObject(text)
            return Result(
                ok = json.optBoolean("ok", conn.responseCode in 200..299),
                status = json.optString("status", "error"),
                message = json.optString("message", "تعذر التحقق من الترخيص"),
                trialEndsAt = json.optString("trial_ends_at").takeIf { it.isNotBlank() && it != "null" },
                expiresAt = json.optString("expires_at").takeIf { it.isNotBlank() && it != "null" },
                updateRequired = json.optBoolean("update_required", false),
                adminMessage = json.optString("admin_message").takeIf { it.isNotBlank() && it != "null" }
            )
        } catch (e: Exception) {
            return Result(false, "network_error", "تعذر الاتصال بخادم التفعيل. تحقق من الإنترنت ثم أعد المحاولة.")
        } finally { conn?.disconnect() }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
