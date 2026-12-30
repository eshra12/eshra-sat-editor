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
import java.util.concurrent.Executors
import org.json.JSONObject
import androidx.appcompat.app.AppCompatActivity

/** Redesigned ESHRA SAT launcher. */
class HomeActivity : AppCompatActivity() {
    private val accessWorker = Executors.newSingleThreadExecutor()
    private var accessCheckRunning = false
    private var accessCheckStarted = false
    private var extrasChecked = false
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

        val accountCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(if (darkTheme) Color.rgb(18, 39, 58) else Color.rgb(226, 242, 251), 22)
            setPadding(dp(16), dp(15), dp(16), dp(15))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) }
            isClickable = true; isFocusable = true
            setOnClickListener { startActivity(Intent(this@HomeActivity, SubscriptionActivity::class.java)) }
        }
        val accountInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        accountInfo.addView(txt("الاشتراك والحساب", 17f, ink, true).apply { gravity = Gravity.END })
        accountInfo.addView(txt("عرض حالة الجهاز وتجديد الاشتراك", 12f, muted, false).apply { gravity = Gravity.END; setPadding(0, dp(5), 0, 0) })
        accountCard.addView(txt("◈", 28f, accent, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginStart = dp(12) } })
        accountCard.addView(accountInfo, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(accountCard)
        val authCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(if (darkTheme) Color.rgb(24, 45, 62) else Color.rgb(230, 248, 250), 20)
            setPadding(dp(15), dp(13), dp(15), dp(13)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            isClickable = true; isFocusable = true
            setOnClickListener { startActivity(Intent(this@HomeActivity, AccountActivity::class.java)) }
        }
        authCard.addView(txt("◎", 26f, accent, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(10) } })
        authCard.addView(txt("حساب المستخدم  •  تسجيل / دخول / استعادة كلمة السر", 14f, ink, true), LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(authCard)
        val messagesCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(if (darkTheme) Color.rgb(25,35,57) else Color.rgb(235,241,255), 20)
            setPadding(dp(15), dp(14), dp(15), dp(14)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
            isClickable = true; isFocusable = true
            setOnClickListener { startActivity(Intent(this@HomeActivity, MessagesUpdatesActivity::class.java)) }
        }
        val messagesInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        messagesInfo.addView(txt("مركز الرسائل والتحديثات", 17f, ink, true).apply { gravity = Gravity.END })
        messagesInfo.addView(txt("رسائل الإدارة • آخر الإصدارات", 12f, muted, false).apply { gravity = Gravity.END; setPadding(0, dp(5), 0, 0) })
        messagesCard.addView(txt("✉", 26f, accent, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(10) } })
        messagesCard.addView(messagesInfo, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(messagesCard)

        val footer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = rounded(surface, 18); setPadding(dp(14), dp(14), dp(14), dp(14)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) } }
        footer.addView(txt("أدواتك في مكان واحد", 15f, ink, true).apply { gravity = Gravity.CENTER })
        footer.addView(txt("ملفات القنوات • التعديل • التصدير", 12f, muted, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0) })
        content.addView(footer)
        setContentView(scroll)
        showFirstLaunchProfile()

    }

    override fun onResume() {
        super.onResume()
        if (!accessCheckStarted) {
            accessCheckStarted = true
            checkSubscriptionGate()
        }
    }

    private fun checkSubscriptionGate() {
        val profile = getSharedPreferences("user_profile", MODE_PRIVATE)
        if (profile.getString("name", "").isNullOrBlank() || profile.getString("phone", "").isNullOrBlank()) return
        if (accessCheckRunning) return
        accessCheckRunning = true
        accessWorker.execute {
            try {
                EshraSubscriptionApi.register(this)
                val result = EshraSubscriptionApi.checkSubscription(this)
                val status = result.optString("status", result.optJSONObject("subscription")?.optString("status", "unknown") ?: "unknown").lowercase()
                runOnUiThread {
                    accessCheckRunning = false
                    if (status == "trial" || status == "subscribed" || status == "active") {
                        if (!extrasChecked) {
                            extrasChecked = true
                            checkMessagesAndUpdates()
                        }
                    } else {
                        accessCheckStarted = false
                        startActivity(Intent(this, SubscriptionActivity::class.java))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    accessCheckRunning = false
                    accessCheckStarted = false
                    startActivity(Intent(this, SubscriptionActivity::class.java).putExtra("network_error", e.message ?: ""))
                }
            }
        }
    }

    private fun checkMessagesAndUpdates() {
        accessWorker.execute {
            try {
                val update = EshraSubscriptionApi.checkUpdate(this)
                val updateData = update.optJSONObject("update") ?: update.optJSONObject("data") ?: update
                val available = update.optBoolean("update_available", updateData.optBoolean("update_available", false))
                if (available) {
                    val mandatory = update.optBoolean("mandatory", updateData.optBoolean("mandatory", false))
                    val version = updateData.optString("latest_version", update.optString("latest_version", ""))
                    val title = updateData.optString("title", "تحديث جديد لـ ESHRA SAT")
                    val description = updateData.optString("description", "يتوفر إصدار أحدث من التطبيق.")
                    val url = updateData.optString("download_url", update.optString("download_url", ""))
                    runOnUiThread {
                        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle(if (mandatory) "تحديث إجباري $version" else "$title $version")
                            .setMessage(description)
                            .setPositiveButton("تحميل التحديث") { _, _ ->
                                if (url.isNotBlank()) {
                                    try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                                    catch (_: Exception) { android.widget.Toast.makeText(this, "رابط التحديث غير صالح", android.widget.Toast.LENGTH_LONG).show() }
                                } else android.widget.Toast.makeText(this, "الإدارة لم تضف رابط التحميل بعد", android.widget.Toast.LENGTH_LONG).show()
                            }
                        if (!mandatory) dialog.setNegativeButton("لاحقًا", null)
                        val shown = dialog.create()
                        shown.setCancelable(!mandatory)
                        shown.setCanceledOnTouchOutside(!mandatory)
                        shown.show()
                    }
                }
            } catch (_: Exception) { /* A failed optional check must not crash the editor. */ }

            try {
                val response = EshraSubscriptionApi.checkMessages(this)
                val messages = EshraSubscriptionApi.messagesFrom(response)
                if (messages.length() > 0) {
                    val first = messages.optJSONObject(0) ?: JSONObject()
                    val title = first.optString("title", "رسالة من الإدارة")
                    val body = first.optString("body", first.optString("message", ""))
                    val mandatory = first.optBoolean("mandatory", false)
                    runOnUiThread {
                        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle(title).setMessage(body).setPositiveButton("حسنًا", null)
                        val dialog = builder.create()
                        dialog.setCancelable(!mandatory)
                        dialog.setCanceledOnTouchOutside(!mandatory)
                        dialog.show()
                    }
                }
            } catch (_: Exception) { /* Messages are non-blocking if the network is unavailable. */ }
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
