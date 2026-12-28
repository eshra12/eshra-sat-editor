package com.sunplus.editor

import android.app.Application

/** Application entry point; crash-log recording has been intentionally removed. */
class CrashLoggerApplication : Application() {
    override fun onCreate() { super.onCreate() }
}
