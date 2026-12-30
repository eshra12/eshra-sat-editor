package com.sunplus.editor

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.util.concurrent.Executors

class MessagesUpdatesActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var state: TextView
    private val bg = Color.rgb(10, 17, 27); private val cardColor = Color.rgb(21, 34, 51)
    private val cyan = Color.rgb(74, 216, 232); private val muted = Color.rgb(163, 177, 194)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg; window.navigationBarColor = bg
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(22)); setBackgroundColor(bg) }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        content.addView(label("مركز الرسائل والتحديثات", 23f, Color.WHITE, true).apply { gravity = Gravity.END })
        content.addView(label("رسائل الإدارة وآخر إصدارات التطبيق", 13f, muted, false).apply { gravity = Gravity.END; setPadding(0, dp(5), 0, dp(15)) })
        state = label("جاري تحميل البيانات…", 13f, cyan, true); content.addView(state)
        content.addView(label("رسائل الإدارة", 19f, Color.WHITE, true).apply { gravity = Gravity.END; setPadding(0, dp(16), 0, dp(8)) })
        content.addView(label("التحديثات", 19f, Color.WHITE, true).apply { gravity = Gravity.END; setPadding(0, dp(16), 0, dp(8)) })
        content.addView(button("إعادة تحميل") { load() }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(18) } })
        content.addView(button("رجوع") { finish() }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(9) } })
        setContentView(scroll); load()
    }
    private fun load() {
        state.text = "جاري الاتصال بالخادم…"
        worker.execute {
            try {
                val msgs = EshraSubscriptionApi.messagesFrom(EshraSubscriptionApi.checkMessages(this))
                val updateResponse = EshraSubscriptionApi.checkUpdate(this)
                val update = updateResponse.optJSONObject("update") ?: updateResponse.optJSONObject("data") ?: updateResponse
                runOnUiThread {
                    while (content.childCount > 5) content.removeViewAt(5)
                    state.text = "تم الاتصال • ${msgs.length()} رسالة"
                    if (msgs.length() == 0) addCardAt(3, "لا توجد رسائل", "ستظهر رسائل الإدارة هنا.")
                    else for (i in 0 until msgs.length()) {
                        val m = msgs.optJSONObject(i) ?: JSONObject()
                        val title = m.optString("title", "رسالة من الإدارة")
                        val body = m.optString("body", m.optString("message", ""))
                        val date = m.optString("created_at", "")
                        addCardAt(3 + i, title, body + if (date.isNotBlank()) "\n$date" else "")
                    }
                    val available = updateResponse.optBoolean("update_available", update.optBoolean("update_available", false))
                    val version = update.optString("latest_version", updateResponse.optString("latest_version", ""))
                    val title = update.optString("title", if (available) "إصدار جديد $version" else "التطبيق محدث")
                    val desc = update.optString("description", if (available) "يتوفر تحديث جديد." else "لا يوجد تحديث جديد متاح.")
                    val mandatory = update.optBoolean("mandatory", updateResponse.optBoolean("mandatory", false))
                    val url = update.optString("download_url", updateResponse.optString("download_url", ""))
                    addCardAt(content.childCount - 2, title + if (mandatory) " • إجباري" else "", desc)
                    if (available && url.isNotBlank()) {
                        val b = button("تحميل التحديث $version") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        content.addView(b, content.childCount - 2)
                    }
                }
            } catch (e: Exception) { runOnUiThread { state.text = "فشل الاتصال: ${e.message ?: "تحقق من الإنترنت"}" } }
        }
    }
    private fun addCardAt(index: Int, title: String, body: String) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; background = rounded(cardColor, 17); setPadding(dp(14), dp(13), dp(14), dp(13)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) } }
        card.addView(label(title, 16f, cyan, true).apply { gravity = Gravity.END })
        card.addView(label(body.ifBlank { "—" }, 13f, Color.WHITE, false).apply { gravity = Gravity.END; setPadding(0, dp(6), 0, 0); setLineSpacing(dp(3).toFloat(), 1f) })
        content.addView(card, index.coerceIn(0, content.childCount))
    }
    private fun button(t: String, click: () -> Unit) = TextView(this).apply { text=t; textSize=14f; setTextColor(Color.rgb(4,20,31)); gravity=Gravity.CENTER; background=rounded(cyan,15); isClickable=true; isFocusable=true; setOnClickListener { click() } }
    private fun label(t: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text=t; textSize=size; setTextColor(color); if (bold) typeface=android.graphics.Typeface.DEFAULT_BOLD }
    private fun rounded(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius=dp(r).toFloat(); setStroke(dp(1), Color.rgb(38,53,75)) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
