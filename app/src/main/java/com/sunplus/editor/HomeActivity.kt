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
import androidx.appcompat.app.AppCompatActivity

/** Redesigned ESHRA SAT launcher. */
class HomeActivity : AppCompatActivity() {
    private var darkTheme = false
    private val accent get() = if (darkTheme) Color.rgb(74, 216, 232) else Color.rgb(8, 126, 155)
    private val ink get() = if (darkTheme) Color.rgb(242, 246, 252) else Color.rgb(24, 32, 48)
    private val muted get() = if (darkTheme) Color.rgb(163, 177, 194) else Color.rgb(105, 121, 139)
    private val bg get() = if (darkTheme) Color.rgb(10, 17, 27) else Color.rgb(238, 243, 248)
    private val surface get() = if (darkTheme) Color.rgb(21, 34, 51) else Color.rgb(249, 252, 255)
    private val soft get() = if (darkTheme) Color.rgb(28, 44, 64) else Color.rgb(226, 237, 246)

    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        darkTheme = theme == "dark"
        setTheme(if (darkTheme) R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(if (darkTheme) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg; window.navigationBarColor = bg
        window.decorView.systemUiVisibility = if (darkTheme) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(24)); setBackgroundColor(bg) }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }

        // Brand header with a prominent emblem and theme control.
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val emblem = TextView(this).apply { text = "✦"; textSize = 27f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); background = gradient(intArrayOf(accent, Color.rgb(0, 92, 178)), 20); layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)) }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(txt("ESHRA SAT", 22f, ink, true)); brand.addView(txt("SATELLITE CHANNEL STUDIO", 10f, muted, true))
        val profilePrefs = getSharedPreferences("user_profile", MODE_PRIVATE)
        val savedUserName = profilePrefs.getString("name", "").orEmpty()
        if (savedUserName.isNotBlank()) brand.addView(txt("مرحبًا، $savedUserName", 12f, accent, true))
        header.addView(emblem); header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pill(if (darkTheme) "☾  داكن" else "☀  فاتح", soft, ink).apply { setOnClickListener { switchTheme() } })
        content.addView(header)

        val hero = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = gradient(if (darkTheme) intArrayOf(Color.rgb(23, 52, 82), Color.rgb(20, 31, 48)) else intArrayOf(Color.rgb(0, 126, 207), Color.rgb(0, 91, 174)), 26); setPadding(dp(20), dp(22), dp(20), dp(22)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24); bottomMargin = dp(22) } }
        hero.addView(txt("مساحة إدارة ملفات الرسيفر", 22f, Color.WHITE, true).apply { gravity = Gravity.END })
        hero.addView(txt("اختار محرر الملفات المناسب وابدأ التعديل مباشرة.", 13f, Color.rgb(220, 238, 255), false).apply { gravity = Gravity.END; setPadding(0, dp(7), 0, dp(16)) })
        val heroActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        heroActions.addView(pill("＋  فتح ملف قنوات", Color.WHITE, accent).apply { setOnClickListener { showEnginePicker("فتح ملف قنوات") } }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        heroActions.addView(pill("ملفاتي  ›", Color.rgb(35, 145, 220), Color.WHITE).apply { setOnClickListener { showEnginePicker("اختيار ملف من ملفاتي") } }, LinearLayout.LayoutParams(0, -2, 1f))
        hero.addView(heroActions); content.addView(hero)

        content.addView(section("المحررات", "اختار نوع الملف"))
        content.addView(editorCard("SUNPLUS", "محرر صن بلص", "BIN / ABS • DB15 / DB15S", "تحرير القنوات الفضائية وترتيبها وتعديل بياناتها", "▤", Color.rgb(87, 61, 137), "الأكثر استخدامًا", action = { openSunplus() }))
        content.addView(editorCard("M3U • M3U8", "محرر قوائم IPTV", "PLAYLIST • M3U / M3U8", "إضافة القنوات وروابط البث، تعديل الأسماء والنقل الجماعي", "▶", accent, "محرر مستقل", action = {
            try {
                startActivity(Intent(this, M3uEditorActivity::class.java))
            } catch (_: Throwable) {
                android.widget.Toast.makeText(this, "تعذر فتح محرر IPTV حاليًا", android.widget.Toast.LENGTH_LONG).show()
            }
        }, params = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }))

        val footer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = rounded(surface, 18); setPadding(dp(14), dp(14), dp(14), dp(14)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) } }
        footer.addView(txt("أدواتك في مكان واحد", 15f, ink, true).apply { gravity = Gravity.CENTER })
        footer.addView(txt("ملفات القنوات • التعديل • التصدير", 12f, muted, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0) })
        content.addView(footer)
        setContentView(scroll)
        showFirstLaunchProfile()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runLicenseCheck() }, 1800)

    }


    private fun runLicenseCheck() {
        val prefs = getSharedPreferences("eshra_license", MODE_PRIVATE)
        if (prefs.getBoolean("check_running", false)) return
        prefs.edit().putBoolean("check_running", true).apply()
        Thread {
            var result = EshraLicenseClient.check(this)
            if (result.status == "not_registered") result = EshraLicenseClient.register(this)
            runOnUiThread {
                prefs.edit().putBoolean("check_running", false).apply()
                if (result.updateRequired) {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("تحديث إجباري")
                        .setMessage(result.message + "\n" + (result.adminMessage ?: ""))
                        .setCancelable(false).setPositiveButton("حسنًا", null).show()
                } else if (result.status == "expired" || result.status == "blocked") {
                    showActivationDialog(result.message)
                } else if (result.status == "network_error" || result.status == "server_error" || result.status == "server_config") {
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("تعذر التحقق")
                        .setMessage(result.message).setPositiveButton("إعادة المحاولة") { _, _ -> runLicenseCheck() }
                        .setNegativeButton("لاحقًا", null).show()
                } else if (result.ok) {
                    if (!result.adminMessage.isNullOrBlank()) androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("رسالة من الإدارة").setMessage(result.adminMessage).setPositiveButton("حسنًا", null).show()
                }
            }
        }.start()
    }

    private fun showActivationDialog(message: String) {
        val input = android.widget.EditText(this).apply {
            hint = "كود التفعيل"
            setSingleLine(true)
            textDirection = View.TEXT_DIRECTION_LTR
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0); addView(input) }
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("تفعيل ESHRA SAT")
            .setMessage(message).setView(box).setCancelable(false)
            .setPositiveButton("تفعيل", null).setNegativeButton("إعادة التحقق", null).create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val code = input.text.toString().trim()
                        if (code.isBlank()) { input.error = "أدخل كود التفعيل"; return@setOnClickListener }
                        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        Thread {
                            val result = EshraLicenseClient.redeem(this, code)
                            runOnUiThread {
                                dialog.dismiss()
                                if (result.ok) androidx.appcompat.app.AlertDialog.Builder(this).setTitle("تم التفعيل")
                                    .setMessage(result.message).setPositiveButton("متابعة", null).show()
                                else showActivationDialog(result.message)
                            }
                        }.start()
                    }
                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                        dialog.dismiss(); runLicenseCheck()
                    }
                }
                dialog.show()
            }
    }

    private fun showFirstLaunchProfile() {
        val prefs = getSharedPreferences("user_profile", MODE_PRIVATE)
        if (!prefs.getString("name", null).isNullOrBlank() && !prefs.getString("phone", null).isNullOrBlank()) return

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(20))
            background = rounded(surface, 28)
        }
        val emblem = TextView(this).apply {
            text = "✦"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = gradient(intArrayOf(accent, Color.rgb(0, 83, 174)), 22)
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(68)).apply { gravity = Gravity.CENTER; bottomMargin = dp(14) }
        }
        panel.addView(emblem)
        panel.addView(txt("مرحبًا بك في ESHRA SAT", 21f, ink, true).apply { gravity = Gravity.CENTER })
        panel.addView(txt("خلّينا نجهّز تجربتك قبل البداية", 13f, muted, false).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(18))
        })

        fun inputField(hintText: String, phone: Boolean = false): android.widget.EditText {
            return android.widget.EditText(this).apply {
                hint = hintText
                setSingleLine(true)
                textSize = 16f
                setTextColor(ink)
                setHintTextColor(muted)
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                setPadding(dp(16), 0, dp(16), 0)
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    if (darkTheme) intArrayOf(Color.rgb(30, 46, 66), Color.rgb(23, 36, 53))
                    else intArrayOf(Color.WHITE, Color.rgb(239, 246, 251))).apply {
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), if (darkTheme) Color.rgb(72, 101, 130) else Color.rgb(190, 213, 229))
                }
                if (phone) inputType = android.text.InputType.TYPE_CLASS_PHONE
                layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(12) }
            }
        }
        val nameInput = inputField("الاسم")
        val phoneInput = inputField("رقم الهاتف", true)
        panel.addView(nameInput)
        panel.addView(phoneInput)
        panel.addView(txt("بياناتك تُحفظ على هذا الجهاز لعرض الترحيب بك", 11f, muted, false).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(14))
        })
        val startButton = TextView(this).apply {
            text = "ابدأ الاستخدام  ←"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accent, Color.rgb(0, 91, 174))).apply {
                cornerRadius = dp(17).toFloat()
                setStroke(dp(1), if (darkTheme) Color.rgb(105, 221, 240) else Color.rgb(0, 112, 177))
            }
            elevation = dp(4).toFloat()
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(2) }
        }
        panel.addView(startButton)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this).setView(panel).setCancelable(false).create()
        startButton.setOnClickListener {
            val name = nameInput.text.toString().trim()
            val phone = phoneInput.text.toString().trim()
            if (name.isBlank()) { nameInput.error = "اكتب اسمك"; return@setOnClickListener }
            if (phone.filter { it.isDigit() }.length < 7) { phoneInput.error = "اكتب رقم هاتف صحيح"; return@setOnClickListener }
            prefs.edit().putString("name", name).putString("phone", phone).apply()
            dialog.dismiss()
            showWelcomeSuccess(name)
        }
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
    }

    private fun showWelcomeSuccess(name: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(22)); background = rounded(surface, 26)
        }
        card.addView(TextView(this).apply {
            text = "✓"; textSize = 34f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = gradient(intArrayOf(Color.rgb(34, 184, 130), Color.rgb(16, 128, 104)), 40)
            layoutParams = LinearLayout.LayoutParams(dp(70), dp(70)).apply { gravity = Gravity.CENTER; bottomMargin = dp(14) }
        })
        card.addView(txt("أهلًا $name!", 22f, ink, true).apply { gravity = Gravity.CENTER })
        card.addView(txt("تم حفظ بياناتك بنجاح. نورت ESHRA SAT", 13f, muted, false).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(14))
        })
        val done = androidx.appcompat.app.AlertDialog.Builder(this).setView(card).setCancelable(false).create()
        card.addView(pill("متابعة", soft, accent).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setOnClickListener { done.dismiss(); recreate() }
        })
        done.show()
        done.window?.setBackgroundDrawableResource(android.R.color.transparent)
        done.window?.setLayout((resources.displayMetrics.widthPixels * 0.9f).toInt(), -2)
    }

    /** Modern engine chooser used by both home shortcuts before opening the system file picker. */
    private fun showEnginePicker(title: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = rounded(surface, 26)
        }
        panel.addView(txt(title, 21f, ink, true).apply { gravity = Gravity.END })
        panel.addView(txt("حدد نوع الملف والمحرك المناسب قبل التصفح", 12f, muted, false).apply {
            gravity = Gravity.END; setPadding(0, dp(5), 0, dp(16))
        })
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this).setView(panel).create()
        fun option(symbol: String, name: String, formats: String, note: String, tint: Int, onClick: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    if (darkTheme) intArrayOf(Color.rgb(31, 48, 68), Color.rgb(18, 30, 45))
                    else intArrayOf(Color.rgb(255, 255, 255), Color.rgb(231, 242, 250))).apply {
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), if (darkTheme) Color.rgb(68, 91, 116) else Color.rgb(190, 213, 231))
                }
                setPadding(dp(14), dp(13), dp(14), dp(13))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
                elevation = dp(3).toFloat()
                setOnClickListener { dialog.dismiss(); onClick() }
            }
            val badge = TextView(this).apply {
                text = symbol; textSize = 23f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = gradient(intArrayOf(tint, blend(tint, Color.BLACK)), 16)
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(12) }
            }
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
            details.addView(txt(name, 17f, ink, true).apply { gravity = Gravity.END })
            details.addView(txt(formats, 11f, accent, true).apply { gravity = Gravity.END; setPadding(0, dp(4), 0, dp(3)) })
            details.addView(txt(note, 11f, muted, false).apply { gravity = Gravity.END })
            card.addView(badge); card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            panel.addView(card)
        }
        option("▤", "محرر صن بلص SUNPLUS", "BIN • ABS • DB15 / DB15S", "فتح ملفات إعدادات الرسيفر", Color.rgb(91, 68, 153)) { openSunplus() }
        option("▶", "محرر قوائم IPTV", "M3U • M3U8", "فتح قوائم تشغيل IPTV فقط", accent) { openM3u() }
        panel.addView(pill("إلغاء", soft, ink).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) }
            setOnClickListener { dialog.dismiss() }
        })
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
        }
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
    }

    private fun openM3u() = startActivity(Intent(this, M3uEditorActivity::class.java).putExtra("pick_file_on_start", true))

    private fun switchTheme() {
        val value = if (darkTheme) "light" else "dark"
        getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("theme", value).apply()
        recreate()
    }
    private fun openSunplus() = startActivity(Intent(this, MainActivity::class.java).putExtra("pick_file_on_start", true).putExtra("appearance_theme", getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"))
    private fun section(title: String, sub: String) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(txt(title, 20f, ink, true).apply { gravity = Gravity.END }); addView(txt(sub, 12f, muted, false).apply { gravity = Gravity.END; setPadding(0, dp(4), 0, dp(14)) }) }
    private fun editorCard(tag: String, title: String, formats: String, detail: String, symbol: String, color: Int, badge: String, action: () -> Unit, params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(surface, 24); setPadding(dp(16), dp(17), dp(16), dp(17)); elevation = dp(2).toFloat(); layoutParams = params; setOnClickListener { action() }
        val info = LinearLayout(this@HomeActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        info.addView(pill(tag, soft, if (darkTheme) Color.rgb(125, 195, 255) else accent).apply { gravity = Gravity.END })
        info.addView(txt(title, 20f, ink, true).apply { gravity = Gravity.END; setPadding(0, dp(9), 0, dp(4)) })
        info.addView(txt(formats, 10f, muted, true).apply { gravity = Gravity.END })
        info.addView(txt(detail, 12f, muted, false).apply { gravity = Gravity.END; maxLines = 2; setPadding(0, dp(7), 0, dp(9)) })
        info.addView(pill("●  $badge", if (darkTheme) Color.rgb(39, 69, 62) else Color.rgb(230, 246, 239), Color.rgb(46, 151, 106)).apply { gravity = Gravity.END })
        val icon = TextView(this@HomeActivity).apply { text = symbol; textSize = 30f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE); background = gradient(intArrayOf(color, Color.rgb((Color.red(color)*0.75).toInt(), (Color.green(color)*0.75).toInt(), (Color.blue(color)*0.75).toInt())), 20); layoutParams = LinearLayout.LayoutParams(dp(72), dp(112)).apply { marginStart = dp(14) } }
        addView(icon); addView(info, LinearLayout.LayoutParams(0, -2, 1f))
    }
    private fun txt(s: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }
    private fun pill(s: String, color: Int, fg: Int) = TextView(this).apply { text = s; textSize = 12f; gravity = Gravity.CENTER; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; background = rounded(color, 14); setPadding(dp(13), dp(10), dp(13), dp(10)) }
    private fun rounded(color: Int, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, blend(color, if (darkTheme) Color.rgb(24, 42, 60) else Color.rgb(235, 244, 250)))).apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), if (darkTheme) Color.rgb(54, 78, 100) else Color.rgb(199, 216, 231)) }
    private fun blend(a: Int, b: Int): Int { val ratio = 0.22f; return Color.rgb((Color.red(a)*(1-ratio)+Color.red(b)*ratio).toInt(), (Color.green(a)*(1-ratio)+Color.green(b)*ratio).toInt(), (Color.blue(a)*(1-ratio)+Color.blue(b)*ratio).toInt()) }
    private fun gradient(colors: IntArray, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(radius).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
