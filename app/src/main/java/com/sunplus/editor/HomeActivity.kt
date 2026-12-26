package com.sunplus.editor

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class HomeActivity : AppCompatActivity() {
    private val purple = Color.rgb(0, 126, 207)
    private val ink = Color.rgb(38, 35, 55)

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedTheme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        setTheme(if (savedTheme == "dark") R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            if (savedTheme == "dark") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(243, 240, 255)
        window.navigationBarColor = Color.rgb(239, 248, 255)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(235, 246, 252), Color.rgb(225, 248, 246))).apply { cornerRadius = 0f }
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }

        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val logo = TextView(this).apply {
            text = "✦"; textSize = 27f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = rounded(purple, 18); layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(label("ESHRA SAT", 21f, ink, true))
        brand.addView(label("محرر قنوات الرسيفر", 13f, Color.GRAY, false))
        top.addView(logo); top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(top)

        page.addView(label("اختر المظهر قبل الدخول", 16f, ink, true).apply {
            gravity = Gravity.END; setPadding(0, dp(22), 0, dp(10))
        })
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("فاتح" to "light", "داكن" to "dark").forEach { (caption, value) ->
            val choice = TextView(this).apply {
                text = (if (savedTheme == value) "✓  " else "") + caption
                textSize = 15f; gravity = Gravity.CENTER; setTextColor(if (value == "dark") Color.WHITE else ink)
                background = rounded(if (value == "dark") Color.rgb(48, 45, 62) else Color.WHITE, 16)
                setPadding(dp(12), dp(14), dp(12), dp(14))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) }
                setOnClickListener {
                    getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("theme", value).apply()
                    themeRow.getChildAt(0).let { (it as TextView).text = if (value == "light") "✓  فاتح" else "فاتح" }
                    themeRow.getChildAt(1).let { (it as TextView).text = if (value == "dark") "✓  داكن" else "داكن" }
                }
            }
            themeRow.addView(choice)
        }
        page.addView(themeRow)

        val search = label("⌕  البحث عن تحديث", 14f, purple, true).apply {
            gravity = Gravity.CENTER; background = rounded(Color.rgb(220, 239, 250), 22)
            setPadding(dp(14), dp(11), dp(14), dp(11)); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END; topMargin = dp(22) }
        }
        page.addView(search)
        page.addView(label("اختر نوع الرسيفر", 25f, ink, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(4)) })
        page.addView(label("اضغط على النوع لفتح ملف القنوات والبدء في التعديل", 13f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(20)) })

        val start = TextView(this).apply {
            text = "ابدأ بملف جاهز"; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); background = rounded(purple, 17); setPadding(0, dp(17), 0, dp(17))
            setOnClickListener { openSunplus() }
        }
        page.addView(start, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val files = TextView(this).apply {
            text = "✦   ملفاتي"; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ink)
            background = rounded(Color.WHITE, 18); setPadding(dp(18), dp(18), dp(18), dp(18))
            setOnClickListener { openSunplus() }
        }
        page.addView(files, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(20) })

        page.addView(label("الأجهزة المدعومة", 18f, ink, true).apply { setPadding(dp(4), 0, 0, dp(12)) })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.WHITE, 22); setPadding(dp(16), dp(18), dp(16), dp(18))
            setOnClickListener { openSunplus() }
        }
        val remote = TextView(this).apply {
            text = "▮\n●\n●\n●"; gravity = Gravity.CENTER; textSize = 19f; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(55, 43, 76), 18); layoutParams = LinearLayout.LayoutParams(dp(66), dp(132))
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; setPadding(dp(12), 0, 0, 0) }
        info.addView(label("صن بلص  Sunplus", 20f, ink, true).apply { gravity = Gravity.END })
        info.addView(label("يعمل الآن", 13f, Color.rgb(54, 145, 104), true).apply { gravity = Gravity.END; setPadding(0, dp(4), 0, dp(5)) })
        info.addView(label("محرر ملفات القنوات بصيغة BIN / ABS (DB15)", 12f, Color.GRAY, false).apply { gravity = Gravity.END })
        info.addView(label("BIN  •  DB15", 12f, purple, true).apply {
            gravity = Gravity.END; background = rounded(Color.rgb(220, 239, 250), 12)
            setPadding(dp(10), dp(7), dp(10), dp(7)); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) }
        })
        card.addView(remote)
        card.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        // Separate M3U/M3U8 engine card; Sunplus remains unchanged and independent.
        val m3uCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.WHITE, 22); setPadding(dp(16), dp(18), dp(16), dp(18))
            setOnClickListener { startActivity(Intent(this@HomeActivity, M3uEditorActivity::class.java)) }
        }
        val playlistIcon = TextView(this).apply {
            text = "≋\n▶"; gravity = Gravity.CENTER; textSize = 23f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); background = rounded(Color.rgb(0, 126, 207), 18)
            layoutParams = LinearLayout.LayoutParams(dp(66), dp(132))
        }
        val m3uInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; setPadding(dp(12), 0, 0, 0) }
        m3uInfo.addView(label("محرر قوائم IPTV  M3U", 20f, ink, true).apply { gravity = Gravity.END })
        m3uInfo.addView(label("جديد • مستقل عن صن بلص", 13f, Color.rgb(54, 145, 104), true).apply { gravity = Gravity.END; setPadding(0, dp(4), 0, dp(5)) })
        m3uInfo.addView(label("محرر ملفات قوائم القنوات بصيغة M3U / M3U8", 12f, Color.GRAY, false).apply { gravity = Gravity.END })
        m3uInfo.addView(label("M3U  •  M3U8", 12f, purple, true).apply {
            gravity = Gravity.END; background = rounded(Color.rgb(220, 239, 250), 12)
            setPadding(dp(10), dp(7), dp(10), dp(7)); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) }
        })
        m3uCard.addView(playlistIcon)
        m3uCard.addView(m3uInfo, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(m3uCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        page.addView(label("كل محرك يعمل بشكل منفصل.", 12f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        setContentView(scroll)
    }

    private fun openSunplus() {
        startActivity(Intent(this, MainActivity::class.java).putExtra("pick_file_on_start", true).putExtra("appearance_theme", getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"))
    }
    private fun label(textValue: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = textValue; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
