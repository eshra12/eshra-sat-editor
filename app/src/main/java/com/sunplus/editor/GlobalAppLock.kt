package com.sunplus.editor

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import java.util.WeakHashMap
import java.util.concurrent.Executors

/** Full-screen global lock driven by the NOVA get_app_status control. */
object GlobalAppLock {
    private const val POLL_INTERVAL_MS = 15_000L
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newCachedThreadPool()
    private val states = WeakHashMap<AppCompatActivity, State>()

    private class State(val activity: AppCompatActivity) {
        var overlay: View? = null
        // Fail closed until the server confirms that the app is enabled.
        var locked = true
        var verified = false
        var message = "جارٍ التحقق من حالة التطبيق من الخادم…"
        var requestRunning = false
        val backBlocker = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() { /* Keep the user on the lock screen. */ }
        }
        val poll = object : Runnable {
            override fun run() {
                if (activity.isFinishing || activity.isDestroyed) return
                checkNow()
                main.postDelayed(this, POLL_INTERVAL_MS)
            }
        }

        fun checkNow() {
            synchronized(this) {
                if (requestRunning) return
                requestRunning = true
            }
            worker.execute {
                try {
                    val result = EshraPublicServiceApi.checkAppStatus(activity)
                    val data = result.optJSONObject("data")
                    val hasStatus = result.has("app_enabled") || (data?.has("app_enabled") == true)
                    if (!hasStatus) throw IllegalStateException("استجابة حالة التطبيق غير مكتملة")
                    val enabled = if (result.has("app_enabled")) result.getBoolean("app_enabled") else data!!.getBoolean("app_enabled")
                    val serverMessage = result.optString("message", data?.optString("message", "") ?: "")
                    main.post {
                        verified = true
                        locked = !enabled
                        message = if (serverMessage.isNotBlank()) serverMessage else if (enabled) "" else "التطبيق متوقف مؤقتًا من الإدارة."
                        render()
                    }
                } catch (_: Exception) {
                    // Fail closed if the server cannot confirm the current app status.
                    main.post {
                        if (!verified) {
                            locked = true
                            message = "تعذر التحقق من حالة التطبيق. تأكد من اتصال الإنترنت ثم انتظر إعادة المحاولة."
                            render()
                        }
                    }
                } finally {
                    synchronized(this) { requestRunning = false }
                }
            }
        }

        fun render() {
            if (activity.isFinishing || activity.isDestroyed) return
            val decor = activity.window.decorView as? FrameLayout ?: return
            if (locked && overlay == null) {
                val panel = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(28), dp(30), dp(28), dp(30))
                    setBackgroundColor(Color.rgb(7, 12, 24))
                }
                val mark = TextView(activity).apply {
                    text = "✦  ESHRA SAT PRO  ✦"
                    textSize = 17f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.rgb(76, 211, 235))
                    gravity = Gravity.CENTER
                }
                val title = TextView(activity).apply {
                    text = if (verified) "التطبيق متوقف مؤقتًا" else "جاري التحقق من حالة التطبيق"
                    textSize = 25f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(28), 0, dp(16))
                }
                val body = TextView(activity).apply {
                    text = message
                    textSize = 16f
                    setTextColor(Color.rgb(211, 222, 238))
                    gravity = Gravity.CENTER
                }
                val note = TextView(activity).apply {
                    text = if (verified) "سيعود التطبيق للعمل تلقائيًا عند إعادة تفعيله من الإدارة." else "سيتم فتح التطبيق تلقائيًا بعد نجاح التحقق من الخادم."
                    textSize = 13f
                    setTextColor(Color.rgb(76, 211, 235))
                    gravity = Gravity.CENTER
                    setPadding(0, dp(26), 0, 0)
                }
                panel.addView(mark); panel.addView(title); panel.addView(body); panel.addView(note)
                overlay = FrameLayout(activity).apply {
                    setBackgroundColor(Color.rgb(7, 12, 24))
                    isClickable = true
                    isFocusable = true
                    isFocusableInTouchMode = true
                    addView(panel, FrameLayout.LayoutParams(-1, -1))
                }
                decor.addView(overlay, FrameLayout.LayoutParams(-1, -1))
                backBlocker.isEnabled = true
            } else if (!locked && overlay != null) {
                decor.removeView(overlay)
                overlay = null
                backBlocker.isEnabled = false
            } else if (locked && overlay != null) {
                val panel = (overlay as? FrameLayout)?.getChildAt(0) as? LinearLayout
                (panel?.getChildAt(1) as? TextView)?.text = if (verified) "التطبيق متوقف مؤقتًا" else "جاري التحقق من حالة التطبيق"
                (panel?.getChildAt(2) as? TextView)?.text = message
                (panel?.getChildAt(3) as? TextView)?.text = if (verified) "سيعود التطبيق للعمل تلقائيًا عند إعادة تفعيله من الإدارة." else "سيتم فتح التطبيق تلقائيًا بعد نجاح التحقق من الخادم."
            }
        }

        private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density + 0.5f).toInt()
    }

    @Synchronized
    fun attach(activity: AppCompatActivity) {
        val state = states[activity] ?: State(activity).also {
            states[activity] = it
            activity.onBackPressedDispatcher.addCallback(activity, it.backBlocker)
        }
        main.removeCallbacks(state.poll)
        state.render() // Cover the screen before any engine or navigation can be used.
        state.checkNow()
        main.postDelayed(state.poll, POLL_INTERVAL_MS)
    }
}
