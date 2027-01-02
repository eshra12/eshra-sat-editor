package com.sunplus.editor

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import java.util.Locale

/** Routes files shared by Android file managers to the editor matching their extension. */
class FileOpenRouterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        route(intent)
    }

    private fun route(source: Intent?) {
        val uri: Uri? = source?.data ?: source?.getParcelableExtra(Intent.EXTRA_STREAM)
        if (uri == null) {
            reject("لم يصل ملف صالح إلى التطبيق")
            return
        }

        val displayName = queryName(uri).orEmpty()
        val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val target = when (extension) {
            "bin", "abs" -> MainActivity::class.java
            "m3u", "m3u8" -> M3uEditorActivity::class.java
            else -> when (source?.type?.lowercase(Locale.ROOT)) {
                "audio/x-mpegurl", "application/vnd.apple.mpegurl", "application/x-mpegurl" -> M3uEditorActivity::class.java
                else -> null
            }
        }

        if (target == null) {
            reject("صيغة الملف غير مدعومة. الصيغ المدعومة: BIN / ABS / M3U / M3U8")
            return
        }

        try {
            val forward = Intent(this, target).apply {
                action = Intent.ACTION_VIEW
                data = uri
                clipData = source?.clipData ?: android.content.ClipData.newUri(contentResolver, displayName.ifBlank { "file" }, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(forward)
        } catch (error: Exception) {
            reject("تعذر فتح الملف: ${error.localizedMessage ?: "خطأ غير معروف"}")
        }
        finish()
    }

    private fun queryName(uri: Uri): String? = try {
        if (uri.scheme == "content") {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } else uri.lastPathSegment
    } catch (_: Exception) { uri.lastPathSegment }

    private fun reject(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
