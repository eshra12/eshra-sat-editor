package com.sunplus.editor

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashLoggerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                File(filesDir, "eshra_crash_log.txt").writeText(
                    "ESHRA SAT crash at $stamp\\nThread: ${thread.name}\\n\\n$sw",
                    Charsets.UTF_8
                )
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
    }
}
