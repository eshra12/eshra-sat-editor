package com.sunplus.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.util.concurrent.Executors

/** Modern, Arabic subscription/access screen for trial, paid, expired and blocked devices. */
class SubscriptionActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var stateTitle: TextView
    private lateinit var stateBody: TextView
    private lateinit var progress: TextView
    private lateinit var refreshButton: TextView
    private lateinit var deviceIdText: TextView
    private var checking = false

    private val bg = Color.rgb(8, 14, 25)
    private val card = Color.rgb(17, 27, 44)
    private val accent = Color.rgb(56, 189, 248)
    private val muted = Color.rgb(151, 169, 190)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        buildUi()
        refreshStatus()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(24)) }
        header.addView(TextView(this).apply {
            text = "✦"; textSize = 35f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = gradient(intArrayOf(Color.rgb(0, 130, 210), Color.rgb(67, 78, 210)), 24)
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76)).apply { gravity = Gravity.CENTER; bottomMargin = dp(15) }
        })
        header.addView(text("ESHRA SAT PRO", 23f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        header.addView(text("حسابك • الاشتراك • حالة الجهاز", 13f, muted, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        root.addView(header)

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(22), dp(20), dp(20)); background = rounded(card, 25)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(15) }
        }
        statusCard.addView(text("حالة الوصول", 13f, muted, true).apply { gravity = Gravity.END })
        stateTitle = text("جاري التحقق…", 24f, accent, true).apply { gravity = Gravity.END; setPadding(0, dp(8), 0, dp(8)) }
        stateBody = text("بنراجع حالة جهازك واشتراكك بأمان.", 14f, Color.WHITE, false).apply { gravity = Gravity.END; setLineSpacing(dp(4).toFloat(), 1f) }
        progress = text("◌  جاري الاتصال بالخادم", 12f, accent, true).apply { gravity = Gravity.END; setPadding(0, dp(16), 0, 0) }
        statusCard.addView(stateTitle); statusCard.addView(stateBody); statusCard.addView(progress)
        root.addView(statusCard)

        val idCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(18)); background = rounded(card, 22)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(15) }
        }
        idCard.addView(text("معرّف جهازك Device ID", 13f, muted, true).apply { gravity = Gravity.END })
        deviceIdText = text(EshraSubscriptionApi.deviceId(this), 13f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), dp(13), dp(8), dp(13)); setTextIsSelectable(true)
        }
        idCard.addView(deviceIdText)
        idCard.addView(button("نسخ معرّف الجهاز", accent, Color.rgb(4, 20, 31)) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("ESHRA SAT Device ID", EshraSubscriptionApi.deviceId(this)))
            Toast.makeText(this, "تم نسخ Device ID", Toast.LENGTH_SHORT).show()
        })
        root.addView(idCard)

        val help = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(18)); background = rounded(Color.rgb(14, 34, 51), 22)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(15) }
        }
        help.addView(text("تفعيل الاشتراك", 17f, Color.WHITE, true).apply { gravity = Gravity.END })
        help.addView(text("لو جهازك مش عليه اشتراك فعال، ابعت Device ID للإدارة علشان تضيف أو تجدد اشتراكك. بعد التفعيل اضغط «إعادة التحقق».", 13f, muted, false).apply {
            gravity = Gravity.END; setPadding(0, dp(9), 0, dp(14)); setLineSpacing(dp(4).toFloat(), 1f)
        })
        root.addView(help)

        refreshButton = button("إعادة التحقق", accent, Color.rgb(4, 20, 31)) { refreshStatus() }
        root.addView(refreshButton, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(10) })
        root.addView(button("إغلاق التطبيق", Color.rgb(35, 48, 67), Color.WHITE) { finishAffinity() }, LinearLayout.LayoutParams(-1, dp(50)))
        setContentView(scroll)
    }

    private fun refreshStatus() {
        if (checking) return
        checking = true
        refreshButton.isEnabled = false
        refreshButton.alpha = .55f
        progress.text = "◌  جاري الاتصال بالخادم…"
        stateTitle.text = "جاري التحقق"
        stateBody.text = "تسجيل الجهاز وفحص التجربة والاشتراك."

        worker.execute {
            try {
                // First register this installation, then request its authoritative access state.
                EshraSubscriptionApi.register(this)
                val result = EshraSubscriptionApi.checkSubscription(this)
                val status = result.optString("status", result.optJSONObject("subscription")?.optString("status", "unknown") ?: "unknown")
                val details = result.optJSONObject("subscription") ?: result.optJSONObject("device") ?: result
                val endDate = details.optString("expires_at", details.optString("trial_ends_at", ""))
                runOnUiThread {
                    checking = false
                    refreshButton.isEnabled = true; refreshButton.alpha = 1f
                    when (status.lowercase()) {
                        "trial" -> {
                            stateTitle.text = "الفترة التجريبية فعّالة ✓"
                            stateTitle.setTextColor(Color.rgb(74, 222, 128))
                            stateBody.text = "تقدر تستخدم التطبيق خلال الفترة التجريبية.\n${if (endDate.isNotBlank()) "تنتهي: $endDate" else ""}"
                            progress.text = "تم التحقق بنجاح"
                            // Keep this screen open so the user can read the active status.
                            setResult(RESULT_OK, intent.putExtra("access_status", status))
                        }
                        "subscribed", "active" -> {
                            stateTitle.text = "الاشتراك فعّال ✓"
                            stateTitle.setTextColor(Color.rgb(74, 222, 128))
                            val plan = details.optString("plan_name", details.optString("name", "اشتراك نشط"))
                            stateBody.text = "$plan\n${if (endDate.isNotBlank()) "تاريخ الانتهاء: $endDate" else "اشتراكك متاح."}"
                            progress.text = "تم التحقق بنجاح"
                            // Keep this screen open so the user can read the active status.
                            setResult(RESULT_OK, intent.putExtra("access_status", status))
                        }
                        "blocked" -> showDenied("الجهاز محظور", "تم إيقاف هذا الجهاز من لوحة الإدارة. تواصل مع الإدارة لإعادة تفعيله.")
                        "disabled" -> showDenied("الجهاز موقوف", "حالة الجهاز موقوفة حاليًا. تواصل مع الإدارة.")
                        "expired", "unregistered", "inactive", "unknown" -> showDenied("الاشتراك غير فعّال", "انتهت التجربة أو لا يوجد اشتراك مرتبط بالجهاز. ابعت Device ID للإدارة لتفعيل اشتراكك.")
                        else -> showDenied("تعذر تحديد الحالة", "رد الخادم: $status\nاضغط إعادة التحقق أو تواصل مع الإدارة.")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    checking = false
                    refreshButton.isEnabled = true; refreshButton.alpha = 1f
                    showDenied("تعذر الاتصال", "${e.message ?: "راجع اتصال الإنترنت"}\nلن نقدر نثبت حالة الاشتراك دون الاتصال بالخادم.")
                }
            }
        }
    }

    private fun showDenied(title: String, body: String) {
        stateTitle.text = title
        stateTitle.setTextColor(Color.rgb(251, 146, 60))
        stateBody.text = body
        progress.text = "الجهاز: ${EshraSubscriptionApi.deviceId(this)}"
    }

    private fun button(label: String, color: Int, fg: Int, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(fg)
        background = rounded(color, 16); isClickable = true; isFocusable = true; setOnClickListener { action() }
    }
    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), Color.rgb(38, 53, 75)) }
    private fun gradient(colors: IntArray, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(radius).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
