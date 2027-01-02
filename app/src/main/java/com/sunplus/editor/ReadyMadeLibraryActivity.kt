package com.sunplus.editor

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Public ready-made library. The backend's open_mode/editor_engine are authoritative. */
class ReadyMadeLibraryActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private val ink = Color.rgb(28, 39, 55)
    private val muted = Color.rgb(105, 121, 139)
    private val accent = Color.rgb(8, 126, 155)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(238, 243, 248)
        window.navigationBarColor = Color.rgb(238, 243, 248)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(24)); setBackgroundColor(Color.rgb(238,243,248)) }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        setContentView(scroll)
        content.addView(text("مكتبة الملفات الجاهزة", 23f, ink, true))
        content.addView(text("اختار الملف لفتحه في المحرر أو تنزيله حسب إعداد الإدارة.", 13f, muted, false).apply { setPadding(0,dp(6),0,dp(16)) })
        loadLibrary()
    }

    private fun loadLibrary() {
        content.addView(text("جارٍ تحميل المكتبة…", 15f, accent, true).apply { tag = "loading" })
        worker.execute {
            try {
                val result = EshraPublicServiceApi.call("get_library")
                val categories = result.optJSONArray("categories") ?: org.json.JSONArray()
                val files = result.optJSONArray("files") ?: org.json.JSONArray()
                runOnUiThread {
                    content.removeAllViews()
                    content.addView(text("مكتبة الملفات الجاهزة", 23f, ink, true))
                    content.addView(text("اختار الملف لفتحه في المحرر أو تنزيله حسب إعداد الإدارة.", 13f, muted, false).apply { setPadding(0,dp(6),0,dp(16)) })
                    if (files.length() == 0) content.addView(text("لا توجد ملفات متاحة حاليًا.", 15f, muted, true))
                    for (i in 0 until categories.length()) {
                        val category = categories.optJSONObject(i) ?: continue
                        val id = category.optString("id")
                        val matching = (0 until files.length()).mapNotNull { files.optJSONObject(it) }.filter { it.optString("category_id") == id }
                        if (matching.isEmpty()) continue
                        content.addView(text(category.optString("name"), 19f, accent, true).apply { setPadding(0,dp(15),0,dp(8)) })
                        category.optString("description").takeIf { it.isNotBlank() }?.let { content.addView(text(it,12f,muted,false)) }
                        matching.forEach { file -> addFileCard(file) }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    content.removeAllViews()
                    content.addView(text("تعذر تحميل المكتبة", 21f, ink, true))
                    content.addView(text(e.message ?: "تحقق من الاتصال وحاول مرة أخرى.", 14f, muted, false).apply { setPadding(0,dp(10),0,dp(12)) })
                    content.addView(button("إعادة المحاولة") { loadLibrary() })
                }
            }
        }
    }

    private fun addFileCard(file: JSONObject) {
        val title = file.optString("title", "ملف بدون اسم")
        val desc = file.optString("description")
        val ext = file.optString("file_extension").lowercase()
        val mode = file.optString("open_mode")
        val engine = file.optString("editor_engine")
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(15),dp(13),dp(15),dp(13)); background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.WHITE); cornerRadius=dp(18).toFloat() }; elevation=dp(2).toFloat(); layoutParams=LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(9) } }
        card.addView(text(title,16f,ink,true))
        if (desc.isNotBlank()) card.addView(text(desc,12f,muted,false).apply { setPadding(0,dp(5),0,dp(8)) })
        val action = if (mode == "open") "فتح في ${if (engine == "sunplus") "محرر Sunplus" else "محرر IPTV"}" else "تنزيل الملف"
        card.addView(button("$ext • $action") { handleFile(file, ext, mode, engine) })
        content.addView(card)
    }

    private fun handleFile(file: JSONObject, ext: String, mode: String, engine: String) {
        val link = file.optString("file_url")
        if (!link.startsWith("https://") || ext !in listOf("bin","abs","m3u","m3u8")) { toast("بيانات الملف غير صالحة"); return }
        if (mode == "download") {
            try {
                val request = DownloadManager.Request(Uri.parse(link)).setTitle(file.optString("title", "ESHRA SAT file"))
                    .setDescription("تنزيل من مكتبة ESHRA SAT").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName(file.optString("title"), ext))
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                toast("بدأ تنزيل الملف")
            } catch (e: Exception) { toast("تعذر بدء التنزيل: ${e.message}") }
            return
        }
        if ((ext in listOf("bin","abs") && engine != "sunplus") || (ext in listOf("m3u","m3u8") && engine != "iptv")) { toast("إعداد المحرر لهذا الملف غير صحيح"); return }
        toast("جارٍ تجهيز الملف…")
        worker.execute {
            try {
                val conn = URL(link).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000; conn.readTimeout = 60000
                val fileName = safeName(file.optString("title"), ext)
                val target = File(cacheDir, "ready_library").apply { mkdirs() }.resolve(fileName)
                conn.inputStream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                conn.disconnect()
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", target)
                runOnUiThread {
                    val destination = if (engine == "sunplus") MainActivity::class.java else M3uEditorActivity::class.java
                    startActivity(Intent(this, destination).apply { action=Intent.ACTION_VIEW; data=uri; addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
                }
            } catch (e: Exception) { runOnUiThread { toast("فشل تجهيز الملف: ${e.message}") } }
        }
    }

    private fun safeName(title: String, ext: String): String {
        val base = title.trim().replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").take(90).ifBlank { "eshra_file" }
        return if (base.substringAfterLast('.', "").equals(ext,true)) base else "$base.$ext"
    }
    private fun button(label: String, action: () -> Unit) = TextView(this).apply { text=label; textSize=13f; gravity=Gravity.CENTER; setTextColor(Color.WHITE); setPadding(dp(12),dp(11),dp(12),dp(11)); background=android.graphics.drawable.GradientDrawable().apply { setColor(accent); cornerRadius=dp(12).toFloat() }; isClickable=true; isFocusable=true; setOnClickListener { action() } }
    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text=value; textSize=size; setTextColor(color); if(bold) setTypeface(typeface, android.graphics.Typeface.BOLD) }
    private fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
