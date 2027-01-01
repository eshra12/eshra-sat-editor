package com.sunplus.editor

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/** Downloads an update and opens Android's package installer when it is ready.
 * Android still requires the user to confirm the installation.
 */
object UpdateInstaller {
    private const val PREFS = "eshra_update_install"
    private const val KEY_DOWNLOAD_ID = "download_id"
    private const val KEY_VERSION = "version"
    private var receiverRegistered = false
    private var completionReceiver: BroadcastReceiver? = null

    @Synchronized
    fun downloadAndInstall(context: Context, url: String, version: String) {
        try {
            val uri = Uri.parse(url.trim())
            require(uri.scheme == "https" || uri.scheme == "http") { "رابط التحميل غير صالح" }
            val app = context.applicationContext
            val request = DownloadManager.Request(uri)
                .setTitle("ESHRA SAT PRO — تحديث $version")
                .setDescription("جارٍ تنزيل التحديث. سيتم فتح شاشة تثبيته تلقائيًا بعد اكتمال التنزيل.")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(app, null, "ESHRA_SAT_PRO_update.apk")
            val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_DOWNLOAD_ID, id).putString(KEY_VERSION, version).apply()
            registerReceiver(app)
            Toast.makeText(context, "بدأ تنزيل تحديث $version. ستظهر شاشة التثبيت تلقائيًا بعد اكتماله.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر بدء التحميل: ${e.message ?: "تحقق من رابط APK"}", Toast.LENGTH_LONG).show()
        }
    }

    @Synchronized
    private fun registerReceiver(context: Context) {
        if (receiverRegistered) return
        val app = context.applicationContext
        completionReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                val savedId = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DOWNLOAD_ID, -1L)
                if (completedId == savedId) handlePendingDownload(app)
            }
        }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(completionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            app.registerReceiver(completionReceiver, filter)
        }
        receiverRegistered = true
    }

    /** Call from an Activity's onResume to recover if Android killed the process during download. */
    fun resumePendingInstall(context: Context) {
        val app = context.applicationContext
        val id = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DOWNLOAD_ID, -1L)
        if (id > 0L) handlePendingDownload(app)
    }

    @Synchronized
    private fun handlePendingDownload(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        if (id <= 0L) return
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(id)
        val cursor = manager.query(query) ?: return
        val status: Int
        val reason: Int
        cursor.use {
            if (!it.moveToFirst()) return
            status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
        }
        when (status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                val apkUri = manager.getUriForDownloadedFile(id) ?: return
                if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    Toast.makeText(context, "اسمح للتطبيق بتثبيت التحديث من الإعدادات، ثم ارجع إليه.", Toast.LENGTH_LONG).show()
                    context.startActivity(settingsIntent)
                    return
                }
                val install = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(install)
                    prefs.edit().remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).apply()
                } catch (_: Exception) {
                    Toast.makeText(context, "اكتمل التنزيل. افتح إشعار التنزيل لتثبيت التحديث.", Toast.LENGTH_LONG).show()
                }
            }
            DownloadManager.STATUS_FAILED -> {
                prefs.edit().remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).apply()
                Toast.makeText(context, "فشل تنزيل التحديث (رمز $reason). حاول مرة أخرى.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
