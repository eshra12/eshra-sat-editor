package com.sunplus.editor

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.util.concurrent.Executors

/** Modern glassmorphism message and update center. */
class MessagesUpdatesActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var messagesBox: LinearLayout
    private lateinit var updatesBox: LinearLayout
    private lateinit var reload: TextView

    private val navy = Color.rgb(7, 13, 27)
    private val cyan = Color.rgb(89, 226, 245)
    private val blue = Color.rgb(91, 143, 255)
    private val white = Color.rgb(244, 249, 255)
    private val muted = Color.rgb(166, 184, 207)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        window.decorView.systemUiVisibility = 0

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(navy, Color.rgb(12, 26, 48), Color.rgb(9, 17, 34)))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root) }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            background = glass(intArrayOf(Color.rgb(30, 74, 113), Color.rgb(19, 38, 66)), 26, cyan)
            setPadding(dp(19), dp(20), dp(19), dp(18))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }
        }
        hero.addView(label("✦  مركز الرسائل والتحديثات", 22f, white, true).apply { gravity = Gravity.END })
        hero.addView(label("واجهة الإدارة والإصدارات بتصميم زجاجي", 13f, muted, false).apply {
            gravity = Gravity.END; setPadding(0, dp(8), 0, dp(13))
        })
        status = label("◌  جاري تحميل البيانات…", 12f, cyan, true).apply { gravity = Gravity.END }
        hero.addView(status)
        root.addView(hero)

        root.addView(section("✉", "رسائل الإدارة"))
        messagesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(messagesBox)

        root.addView(section("↻", "التحديثات"))
        updatesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(updatesBox)

        reload = actionButton("⟳  إعادة تحميل", cyan) { load() }
        root.addView(reload, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(17) })
        root.addView(actionButton("رجوع", Color.rgb(40, 58, 83)) { finish() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) })

        setContentView(scroll)
        load()
    }

    private fun load() {
        if (!::status.isInitialized) return
        status.text = "◌  جاري الاتصال بخادم SAT Studio…"
        reload.isEnabled = false
        reload.alpha = .6f
        worker.execute {
            try {
                val msgResponse = EshraPublicServiceApi.checkMessages(this)
                val msgs = EshraPublicServiceApi.messagesFrom(msgResponse)
                val updateResponse = EshraPublicServiceApi.checkUpdate(this)
                val update = updateResponse.optJSONObject("update") ?: updateResponse.optJSONObject("data") ?: updateResponse
                runOnUiThread {
                    messagesBox.removeAllViews()
                    updatesBox.removeAllViews()
                    status.text = "●  متصل بالخادم  •  ${msgs.length()} رسالة"
                    if (msgs.length() == 0) {
                        messagesBox.addView(infoCard("لا توجد رسائل جديدة", "هنا هتظهر رسائل الإدارة أول ما يتم نشرها."))
                    } else {
                        for (i in 0 until msgs.length()) {
                            val item = msgs.optJSONObject(i) ?: JSONObject()
                            val title = item.optString("title", "رسالة من الإدارة")
                            val body = item.optString("body", item.optString("message", ""))
                            val date = item.optString("created_at", "")
                            messagesBox.addView(infoCard(title, body, date, item.optBoolean("mandatory", false)))
                        }
                    }

                    val installedCode = EshraPublicServiceApi.appVersionCode(this)
                    val latestCode = update.optLong("version_code", updateResponse.optLong("version_code", 0L))
                    val serverAvailable = updateResponse.optBoolean("update_available", update.optBoolean("update_available", false))
                    val available = serverAvailable && latestCode > installedCode
                    // Never render update cards when this build is already installed, even if the server flags it mandatory.
                    if (available) {
                        val version = update.optString("latest_version", updateResponse.optString("latest_version", ""))
                        val title = update.optString("title", "إصدار جديد $version")
                        val description = update.optString("description", "يتوفر تحديث جديد للتطبيق.")
                        val mandatory = update.optBoolean("mandatory", updateResponse.optBoolean("mandatory", false))
                        val url = update.optString("download_url", updateResponse.optString("download_url", ""))
                        updatesBox.addView(infoCard(title, description, if (version.isNotBlank()) "الإصدار $version" else "", mandatory, "تحديث متاح"))
                        if (url.isNotBlank()) {
                            updatesBox.addView(actionButton("⬇  تحميل التحديث $version", cyan) {
                                UpdateInstaller.downloadAndInstall(this, url, version)
                            }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(7) })
                        }
                    } else {
                        // No update card or button when this app is already up to date.
                        updatesBox.removeAllViews()
                    }
                    reload.isEnabled = true
                    reload.alpha = 1f
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "!  تعذر الاتصال — تحقق من الإنترنت ثم أعد المحاولة"
                    reload.isEnabled = true
                    reload.alpha = 1f
                    messagesBox.removeAllViews()
                    messagesBox.addView(infoCard("تعذر تحميل الرسائل", "الرسائل لم تُحذف. أعد المحاولة عند توفر اتصال الإنترنت."))
                }
            }
        }
    }

    private fun section(icon: String, title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(2), dp(9), dp(2), dp(9))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) }
        addView(label(icon, 19f, cyan, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(35), dp(35)) })
        addView(label(title, 18f, white, true).apply { gravity = Gravity.END })
    }

    private fun infoCard(title: String, body: String, foot: String = "", mandatory: Boolean = false, badge: String = "رسالة") = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.END
        background = glass(if (mandatory) intArrayOf(Color.rgb(61, 43, 68), Color.rgb(24, 31, 54)) else intArrayOf(Color.rgb(30, 48, 73), Color.rgb(17, 29, 49)), 20,
            if (mandatory) Color.rgb(255, 142, 173) else Color.rgb(105, 177, 255))
        setPadding(dp(15), dp(14), dp(15), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        addView(label("${if (mandatory) "⚠  " else "✧  "}$badge", 11f, if (mandatory) Color.rgb(255, 166, 190) else cyan, true).apply { gravity = Gravity.END })
        addView(label(title, 17f, white, true).apply { gravity = Gravity.END; setPadding(0, dp(6), 0, dp(4)) })
        // High-contrast message panel: keep the content readable on every
        // Android theme (dark or light) instead of placing white text directly
        // over a dark gradient card.
        addView(TextView(this@MessagesUpdatesActivity).apply {
            text = body.ifBlank { "—" }
            textSize = 15f
            setTextColor(Color.rgb(18, 31, 49))
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            gravity = Gravity.END
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            setLineSpacing(dp(5).toFloat(), 1.08f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(247, 251, 255), Color.rgb(225, 239, 250))
            ).apply {
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), Color.rgb(151, 190, 220))
            }
            setTextIsSelectable(true)
            this.layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
                bottomMargin = dp(3)
            }
        })
        if (foot.isNotBlank()) addView(label(foot, 11f, muted, false).apply { gravity = Gravity.END; setPadding(0, dp(5), 0, 0) })
    }

    private fun actionButton(text: String, color: Int, click: () -> Unit) = TextView(this).apply {
        this.text = text; textSize = 14f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(if (color == cyan) Color.rgb(5, 20, 35) else white)
        gravity = Gravity.CENTER
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            if (color == cyan) intArrayOf(cyan, blue) else intArrayOf(Color.rgb(42, 61, 88), Color.rgb(28, 42, 65))).apply {
            cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.argb(105, 164, 211, 255))
        }
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun glass(colors: IntArray, radius: Int, stroke: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.argb(150, Color.red(stroke), Color.green(stroke), Color.blue(stroke)))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }

    override fun onResume() {
        super.onResume()
        GlobalAppLock.attach(this)
    }
}
