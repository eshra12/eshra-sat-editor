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
import android.widget.EditText
import android.widget.Toast
import org.json.JSONObject
import java.util.concurrent.Executors
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class HomeActivity : AppCompatActivity() {
    private val purple = Color.rgb(126, 76, 207)
    private val ink = Color.rgb(38, 35, 55)
    private val io = Executors.newSingleThreadExecutor()
    private var accessStatus = JSONObject()

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedTheme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        setTheme(if (savedTheme == "dark") R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            if (savedTheme == "dark") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        showLoading()
        io.execute {
            try {
                val device = EshraApi.devicePayload(this, "register")
                EshraApi.call(device)
                val status = EshraApi.call(EshraApi.devicePayload(this, "status"))
                runOnUiThread {
                    accessStatus = status
                    if (status.optBoolean("allowed", false)) {
                        val update = status.optJSONObject("update")
                        val minimum = update?.optString("minimum_version", "5.9.5") ?: "5.9.5"
                        if (update?.optBoolean("force_update", false) == true && compareVersions("5.9.5", minimum) < 0) showRequiredUpdate(update.optString("update_message", "يلزم تحديث التطبيق"), update.optString("download_url", ""))
                        else buildHome(savedTheme)
                    } else showActivation(status)
                }
            } catch (e: Exception) {
                runOnUiThread { showConnectionError(savedTheme, e.message ?: "تعذر الاتصال") }
            }
        }
    }

    private fun buildHome(savedTheme: String) {
        window.statusBarColor = Color.rgb(243, 240, 255)
        window.navigationBarColor = Color.rgb(239, 248, 255)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(244, 240, 255), Color.rgb(232, 248, 250))).apply { cornerRadius = 0f }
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
            gravity = Gravity.CENTER; background = rounded(Color.rgb(235, 226, 250), 22)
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
            gravity = Gravity.END; background = rounded(Color.rgb(239, 231, 250), 12)
            setPadding(dp(10), dp(7), dp(10), dp(7)); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) }
        })
        card.addView(remote)
        card.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        page.addView(label("سيتم إضافة أنواع الرسيفرات الأخرى لاحقًا.", 12f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })

        // Allow an already-active user to redeem a new code before the current subscription expires.
        val addSubscriptionCode = TextView(this).apply {
            text = "＋  إضافة كود اشتراك / تجديد"
            textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(54, 145, 104), 16)
            setPadding(dp(12), dp(15), dp(12), dp(15))
            setOnClickListener { showRedeemDialog() }
        }
        page.addView(addSubscriptionCode, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        if (EshraApi.ownerToken(this@HomeActivity).isNullOrBlank()) {
            val pair = TextView(this).apply {
                text = "🔐  ربط جهاز المالك"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(Color.rgb(45, 105, 125), 16)
                setPadding(dp(12), dp(15), dp(12), dp(15))
                setOnClickListener { showOwnerPairDialog() }
            }
            page.addView(pair, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(18)
            })
        }

        // Owner controls are shown only on the tablet that already holds the owner token.
        if (!EshraApi.ownerToken(this@HomeActivity).isNullOrBlank()) {
            val admin = TextView(this).apply {
                text = "⚙  لوحة تحكم المالك"
                textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = rounded(Color.rgb(45, 105, 125), 16); setPadding(dp(12), dp(15), dp(12), dp(15))
                setOnClickListener { openOwnerPanel() }
            }
            page.addView(admin, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        }
        val trialInfo = label("حالة الترخيص: ${accessStatus.optString("status", "غير معروف")}  •  الأيام المتبقية: ${accessStatus.optInt("days_left", 0)}", 12f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
        page.addView(trialInfo)
        setContentView(scroll)
    }

    private fun showLoading() {
        val t = TextView(this).apply { text = "ESHRA SAT\nجارٍ التحقق من الترخيص..."; gravity = Gravity.CENTER; textSize = 20f; setPadding(dp(24), dp(80), dp(24), dp(80)) }
        setContentView(t)
    }

    private fun showConnectionError(theme: String, message: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(24), dp(24), dp(24), dp(24)) }
        box.addView(label("تعذر التحقق من الترخيص", 21f, ink, true))
        box.addView(label(message, 13f, Color.GRAY, false).apply { setPadding(0, dp(12), 0, dp(18)) })
        val retry = Button(this).apply { text = "إعادة المحاولة"; setOnClickListener { recreate() } }
        box.addView(retry)
        setContentView(box)
    }

    private fun showRedeemDialog() {
        val code = EditText(this).apply {
            hint = "أدخل كود الاشتراك الجديد"
            textSize = 16f
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle("إضافة كود اشتراك")
            .setMessage("يمكنك إدخال كود جديد حتى لو كان اشتراكك الحالي ما زال فعالًا.")
            .setView(code)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("تفعيل الكود", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val value = code.text.toString().trim()
                        if (value.isBlank()) {
                            code.error = "أدخل كود الاشتراك"
                            return@setOnClickListener
                        }
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        io.execute {
                            try {
                                val request = EshraApi.devicePayload(this@HomeActivity, "redeem")
                                    .put("code", value)
                                val result = EshraApi.call(request)
                                runOnUiThread {
                                    if (result.optBoolean("success", false)) {
                                        Toast.makeText(this@HomeActivity, "تم قبول كود الاشتراك", Toast.LENGTH_LONG).show()
                                        dialog.dismiss()
                                        recreate()
                                    } else {
                                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                        Toast.makeText(this@HomeActivity, EshraApi.error(result), Toast.LENGTH_LONG).show()
                                    }
                                }
                            } catch (e: Exception) {
                                runOnUiThread {
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                    Toast.makeText(this@HomeActivity, e.message ?: "فشل الاتصال", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun showActivation(status: JSONObject) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(24), dp(28), dp(24), dp(28)) }
        box.addView(label("ESHRA SAT", 25f, ink, true).apply { gravity = Gravity.CENTER })
        box.addView(label("انتهت التجربة أو يلزم تفعيل الجهاز", 16f, ink, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(8)) })
        box.addView(label("معرّف الجهاز: ${EshraApi.deviceId(this)}", 11f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(18)) })
        val code = EditText(this).apply { hint = "أدخل كود التفعيل"; textSize = 16f }
        box.addView(code, LinearLayout.LayoutParams(-1, -2))
        val activate = Button(this).apply { text = "تفعيل الآن"; setOnClickListener {
            val value = code.text.toString().trim()
            if (value.isBlank()) { code.error = "أدخل كود التفعيل"; return@setOnClickListener }
            isEnabled = false
            io.execute {
                try {
                    val req = EshraApi.devicePayload(this@HomeActivity, "redeem").put("code", value)
                    val result = EshraApi.call(req)
                    runOnUiThread { if (result.optBoolean("success")) recreate() else { isEnabled = true; Toast.makeText(this@HomeActivity, EshraApi.error(result), Toast.LENGTH_LONG).show() } }
                } catch (e: Exception) { runOnUiThread { isEnabled = true; Toast.makeText(this@HomeActivity, e.message ?: "فشل الاتصال", Toast.LENGTH_LONG).show() } }
            }
        } }
        box.addView(activate, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        setContentView(box)
    }

    private fun showOwnerPairDialog() {
        val secret = EditText(this).apply {
            hint = "رمز الربط السري"
            isSingleLine = true
            textSize = 16f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        AlertDialog.Builder(this)
            .setTitle("ربط جهاز المالك")
            .setMessage("أدخل رمز الربط الذي أعددته في إعدادات السيرفر.")
            .setView(secret)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("ربط", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val value = secret.text.toString()
                        if (value.isBlank()) {
                            secret.error = "أدخل رمز الربط"
                            return@setOnClickListener
                        }

                        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        button.isEnabled = false

                        io.execute {
                            try {
                                val result = EshraApi.pairOwner(this@HomeActivity, value)
                                runOnUiThread {
                                    if (result.optString("owner_token").isNotBlank()) {
                                        dialog.dismiss()
                                        Toast.makeText(
                                            this@HomeActivity,
                                            "تم ربط جهاز المالك بنجاح",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        recreate()
                                    } else {
                                        button.isEnabled = true
                                        Toast.makeText(
                                            this@HomeActivity,
                                            EshraApi.error(result),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            } catch (e: Exception) {
                                runOnUiThread {
                                    button.isEnabled = true
                                    Toast.makeText(
                                        this@HomeActivity,
                                        e.message ?: "فشل الاتصال",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun openOwnerPanel() {
        val token = EshraApi.ownerToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "هذه اللوحة مخصصة لجهاز المالك المرتبط فقط", Toast.LENGTH_LONG).show()
            return
        }
        showAdminDashboard(token)
    }

    private fun showAdminDashboard(token: String) {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(244, 240, 255), Color.rgb(232, 248, 250)))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }
        page.addView(label("لوحة تحكم ESHRA SAT", 24f, ink, true).apply { gravity = Gravity.END })
        page.addView(label("إدارة الأجهزة والتراخيص والاشتراكات من مكان واحد", 13f, Color.GRAY, false).apply {
            gravity = Gravity.END; setPadding(0, dp(5), 0, dp(16))
        })

        fun section(title: String, description: String, actionLabel: String, click: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(Color.WHITE, 18)
                setPadding(dp(16), dp(15), dp(16), dp(15))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
            }
            card.addView(label(title, 18f, ink, true).apply { gravity = Gravity.END })
            card.addView(label(description, 12f, Color.GRAY, false).apply {
                gravity = Gravity.END; setPadding(0, dp(5), 0, dp(10))
            })
            val button = TextView(this).apply {
                text = actionLabel; gravity = Gravity.CENTER; textSize = 14f
                setTextColor(Color.WHITE); background = rounded(purple, 12)
                setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { click() }
            }
            card.addView(button)
            page.addView(card)
        }

        val output = TextView(this).apply {
            text = "اختر عملية لعرض نتيجتها هنا."; textSize = 12f; setTextColor(ink)
            background = rounded(Color.WHITE, 14); setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        section("الأجهزة المسجلة", "عرض معرّفات الأجهزة وحالاتها وآخر اتصال.", "تحديث قائمة الأجهزة") {
            adminRequest(token, JSONObject().put("action", "admin_devices"), true, output)
        }
        section("أكواد التفعيل", "إنشاء كود جديد أو تعطيل كود موجود.", "إنشاء كود تفعيل") { codeDialog(token) }
        section("تعطيل كود", "إيقاف كود تفعيل لم يعد مطلوبًا.", "تعطيل كود") {
            simpleAdminDialog(token, "تعطيل كود", "code", "admin_disable_code", output)
        }
        section("إدارة حالة جهاز", "تغيير حالة الجهاز إلى trial أو active أو blocked أو expired.", "تغيير الحالة") {
            statusDialog(token, output)
        }
        section("تجديد الاشتراكات", "إضافة مدة اشتراك لجهاز مسجل.", "تجديد اشتراك") { renewDialog(token, output) }
        section("الرسائل", "إرسال رسالة لكل الأجهزة أو لجهاز محدد.", "إنشاء رسالة") { messageDialog(token, output) }
        section("التحديثات", "تحديد أحدث إصدار والحد الأدنى وتفعيل التحديث الإجباري.", "إعداد التحديث") { updateDialog(token, output) }
        page.addView(label("نتائج العمليات", 16f, ink, true).apply {
            gravity = Gravity.END; setPadding(0, dp(6), 0, dp(8))
        })
        page.addView(output, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        val back = TextView(this).apply {
            text = "العودة للرئيسية"; gravity = Gravity.CENTER; textSize = 15f
            setTextColor(Color.WHITE); background = rounded(Color.rgb(65, 70, 85), 14)
            setPadding(dp(12), dp(14), dp(12), dp(14)); setOnClickListener { buildHome(getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light") }
        }
        page.addView(back)
        setContentView(scroll)
    }

    private fun simpleAdminDialog(token: String, title: String, field: String, action: String, output: TextView? = null) {
        val input = EditText(this).apply { hint = field }
        AlertDialog.Builder(this).setTitle(title).setView(input).setNegativeButton("إلغاء", null).setPositiveButton("تنفيذ") { _, _ -> adminRequest(token, JSONObject().put("action", action).put(field, input.text.toString().trim()), false, output) }.show()
    }
    private fun codeDialog(token: String) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val code = EditText(this).apply { hint = "الكود (مثال: ESHRA-2027)" }
        val days = EditText(this).apply { hint = "المدة بالأيام"; inputType = 2 }
        layout.addView(code); layout.addView(days)
        AlertDialog.Builder(this).setTitle("إنشاء كود تفعيل").setView(layout).setNegativeButton("إلغاء", null).setPositiveButton("إنشاء") { _, _ -> adminRequest(token, JSONObject().put("action", "admin_create_code").put("code", code.text.toString().trim()).put("duration_days", days.text.toString().toIntOrNull() ?: 30), false) }.show()
    }
    private fun statusDialog(token: String, output: TextView? = null) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val id = EditText(this).apply { hint = "معرّف الجهاز" }
        val status = EditText(this).apply { hint = "trial أو active أو blocked أو expired" }
        layout.addView(id); layout.addView(status)
        AlertDialog.Builder(this).setTitle("تغيير حالة جهاز").setView(layout).setNegativeButton("إلغاء", null).setPositiveButton("حفظ") { _, _ -> adminRequest(token, JSONObject().put("action", "admin_device_status").put("device_id", id.text.toString().trim()).put("status", status.text.toString().trim()), false, output) }.show()
    }
    private fun renewDialog(token: String, output: TextView? = null) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val id = EditText(this).apply { hint = "معرّف الجهاز" }; val days = EditText(this).apply { hint = "عدد الأيام"; inputType = 2 }
        layout.addView(id); layout.addView(days)
        AlertDialog.Builder(this).setTitle("تجديد اشتراك").setView(layout).setNegativeButton("إلغاء", null).setPositiveButton("تجديد") { _, _ -> adminRequest(token, JSONObject().put("action", "admin_renew").put("device_id", id.text.toString().trim()).put("duration_days", days.text.toString().toIntOrNull() ?: 30), false, output) }.show()
    }
    private fun messageDialog(token: String, output: TextView? = null) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val title = EditText(this).apply { hint = "عنوان الرسالة" }; val body = EditText(this).apply { hint = "نص الرسالة" }; val target = EditText(this).apply { hint = "معرّف جهاز محدد أو اتركه فارغًا للكل" }
        layout.addView(title); layout.addView(body); layout.addView(target)
        AlertDialog.Builder(this).setTitle("إرسال رسالة").setView(layout).setNegativeButton("إلغاء", null).setPositiveButton("إرسال") { _, _ ->
            val payload = JSONObject().put("action", "admin_message").put("title", title.text.toString()).put("message", body.text.toString())
            if (target.text.toString().trim().isNotBlank()) payload.put("target_device", target.text.toString().trim())
            adminRequest(token, payload, false, output)
        }.show()
    }
    private fun updateDialog(token: String, output: TextView? = null) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val latest = EditText(this).apply { hint = "أحدث إصدار"; setText("5.9.5") }; val minimum = EditText(this).apply { hint = "أقل إصدار مسموح"; setText("5.9.5") }; val url = EditText(this).apply { hint = "رابط تحميل التحديث (اختياري)" }; val msg = EditText(this).apply { hint = "رسالة التحديث" }
        layout.addView(latest); layout.addView(minimum); layout.addView(url); layout.addView(msg)
        AlertDialog.Builder(this).setTitle("إعدادات التحديث").setView(layout).setNegativeButton("إلغاء", null).setPositiveButton("حفظ") { _, _ -> adminRequest(token, JSONObject().put("action", "admin_update_settings").put("latest_version", latest.text.toString()).put("minimum_version", minimum.text.toString()).put("force_update", true).put("download_url", url.text.toString()).put("update_message", msg.text.toString()), false, output) }.show()
    }
    private fun adminRequest(token: String, payload: JSONObject, showBody: Boolean, output: TextView? = null) {
        io.execute {
            try { val result = EshraApi.call(payload, token); runOnUiThread {
                val text = if (showBody) result.toString(2) else if (result.has("error")) EshraApi.error(result) else "تم تنفيذ العملية بنجاح\n${result}"
                if (output != null) output.text = text
                else Toast.makeText(this, text, Toast.LENGTH_LONG).show()
            } } catch (e: Exception) { runOnUiThread {
                val text = e.message ?: "فشل الاتصال"
                if (output != null) output.text = text else Toast.makeText(this, text, Toast.LENGTH_LONG).show()
            } }
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val x = a.split(".").map { it.toIntOrNull() ?: 0 }; val y = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) { val d = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d }
        return 0
    }
    private fun showRequiredUpdate(message: String, url: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(24), dp(24), dp(24), dp(24)) }
        box.addView(label("يلزم تحديث ESHRA SAT", 22f, ink, true).apply { gravity = Gravity.CENTER })
        box.addView(label(message, 14f, Color.GRAY, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(18)) })
        val open = Button(this).apply { text = "فتح رابط التحديث"; isEnabled = url.startsWith("https://"); setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (_: Exception) {} } }
        box.addView(open); setContentView(box)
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
