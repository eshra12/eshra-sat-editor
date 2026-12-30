package com.sunplus.editor

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

/** Account creation/login/reset screen backed by Supabase Auth. */
class AccountActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bg = Color.rgb(10, 17, 27); val cyan = Color.rgb(74, 216, 232)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(28, 28, 28, 28); setBackgroundColor(bg) }
        val title = TextView(this).apply { text = "ESHRA SAT\nحساب المستخدم"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) }
        root.addView(title)
        val email = EditText(this).apply { hint = "البريد الإلكتروني"; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); inputType = 33; textDirection = View.TEXT_DIRECTION_LTR }
        val password = EditText(this).apply { hint = "كلمة المرور (6 أحرف على الأقل)"; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); inputType = 129; textDirection = View.TEXT_DIRECTION_LTR }
        root.addView(email); root.addView(password)
        val status = TextView(this).apply { setTextColor(cyan); gravity = Gravity.CENTER; setPadding(0, 14, 0, 14) }; root.addView(status)
        fun button(label: String, action: () -> Unit) = Button(this).apply { text = label; setOnClickListener { action() }; root.addView(this) }
        fun runAuth(kind: String) {
            val e = email.text.toString().trim(); val p = password.text.toString()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) { status.text = "اكتب بريدًا إلكترونيًا صحيحًا"; return }
            if (kind != "reset" && p.length < 6) { status.text = "كلمة المرور لازم تكون 6 أحرف على الأقل"; return }
            status.text = "جاري الاتصال..."
            Thread {
                try {
                    val result = when (kind) {
                        "signup" -> EshraAccountAuth.signUp(this, e, p)
                        "login" -> EshraAccountAuth.signIn(this, e, p)
                        else -> EshraAccountAuth.resetPassword(e)
                    }
                    runOnUiThread { status.text = when(kind) { "signup" -> if (result.has("access_token")) "تم إنشاء الحساب وتسجيل الدخول" else "تم إنشاء الحساب. راجع بريدك لتأكيده ثم سجّل الدخول"; "login" -> "تم تسجيل الدخول بنجاح"; else -> "تم إرسال رابط استعادة كلمة المرور إذا كان البريد مسجلًا" } }
                } catch (ex: Exception) { runOnUiThread { status.text = ex.message ?: "تعذر إكمال الطلب" } }
            }.start()
        }
        button("إنشاء حساب جديد") { runAuth("signup") }
        button("تسجيل الدخول") { runAuth("login") }
        button("نسيت كلمة المرور؟ إرسال رابط الاستعادة") { runAuth("reset") }
        button("تسجيل الخروج من هذا الجهاز") { EshraAccountAuth.signOut(this); accountInfo.text = "غير مسجل الدخول"; status.text = "تم مسح جلسة الحساب من الجهاز" }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
