package com.sunplus.editor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts

/** Standalone editor for M3U/M3U8 playlists; it does not touch Sunplus binary files. */
class M3uEditorActivity : AppCompatActivity() {
    data class Channel(var extinf: String, var name: String, var url: String)
    private val channels = mutableListOf<Channel>()
    private val selectedChannels = linkedSetOf<Channel>()
    private lateinit var list: LinearLayout
    private lateinit var groupMoveBar: LinearLayout
    private lateinit var count: TextView
    private lateinit var search: EditText
    private var playlistHeader = "#EXTM3U"
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { selected ->
            val displayName = queryDisplayName(selected).orEmpty()
            val extension = displayName.substringAfterLast('.', "").lowercase()
            if (extension !in setOf("m3u", "m3u8")) {
                AlertDialog.Builder(this)
                    .setTitle("نوع الملف غير مدعوم")
                    .setMessage("محرك M3U يقبل ملفات قوائم التشغيل بصيغة .m3u أو .m3u8 فقط.\n\nالملف المحدد: ${displayName.ifBlank { "ملف بدون امتداد معروف" }}")
                    .setPositiveButton("حسنًا", null).show()
            } else readPlaylist(selected)
        }
    }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/x-mpegURL")) { uri -> uri?.let { writePlaylist(it) } }
    private val blue get() = if (dark) Color.rgb(74, 216, 232) else Color.rgb(8, 126, 155)
    private val accentGold = Color.rgb(214, 164, 58)
    // Render large playlists in small batches to keep the UI responsive.
    private var displayedLimit = 100
    private val renderBatchSize = 100
    private var dark = false
    private var ink = Color.rgb(38, 35, 55)
    private var pageColor = Color.rgb(235, 246, 252)
    private var cardColor = Color.WHITE
    private var muted = Color.GRAY
    private var softBlue = Color.rgb(230, 242, 250)

    private fun applyColors(isDark: Boolean) {
        dark = isDark
        ink = if (dark) Color.rgb(240, 246, 252) else Color.rgb(23, 43, 67)
        pageColor = if (dark) Color.rgb(10, 17, 27) else Color.rgb(238, 243, 248)
        cardColor = if (dark) Color.rgb(21, 34, 51) else Color.rgb(249, 252, 255)
        muted = if (dark) Color.rgb(167, 184, 202) else Color.rgb(96, 117, 139)
        softBlue = if (dark) Color.rgb(28, 44, 64) else Color.rgb(226, 237, 246)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        setTheme(if (theme == "dark") R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        applyColors(theme == "dark")
        super.onCreate(savedInstanceState)
        try {
            window.statusBarColor = pageColor
            window.navigationBarColor = pageColor
            window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(12))
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    if (dark) intArrayOf(Color.rgb(7,13,23), Color.rgb(18,31,48), Color.rgb(8,18,29))
                    else intArrayOf(Color.rgb(242,248,253), Color.rgb(225,238,249), Color.rgb(246,250,255))).apply { cornerRadius = dp(24).toFloat() }
            }
            val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val back = button("‹  رجوع", Color.WHITE, ink).apply { setOnClickListener { finish() } }
            top.addView(back)
            top.addView(text("محرر M3U / M3U8", 21f, ink, true), LinearLayout.LayoutParams(0,-2,1f).apply { gravity = Gravity.END })
            root.addView(top)
            root.addView(text("تحرير قوائم القنوات", 13f, muted, false).apply { gravity = Gravity.END; setPadding(0,dp(6),0,dp(12)) })
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(button("فتح ملف", blue, Color.WHITE).apply { setOnClickListener { openFile.launch(arrayOf("*/*")) } }, LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(6) })
            actions.addView(button("حفظ / تصدير", Color.WHITE, ink).apply { setOnClickListener { if(channels.isEmpty()) toast("افتح قائمة أولًا") else saveFile.launch("ESHRA_SAT_playlist.m3u8") } }, LinearLayout.LayoutParams(0,-2,1f))
            root.addView(actions)
            val editActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            editActions.addView(button("＋ إضافة قناة", blue, Color.WHITE).apply { setOnClickListener { addChannel() } }, LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(6); topMargin=dp(8) })
            editActions.addView(button("نقل جماعي", softBlue, if (dark) ink else blue).apply { setOnClickListener { bulkMove() } }, LinearLayout.LayoutParams(0,-2,1f).apply { topMargin=dp(8) })
            root.addView(editActions)
            search = EditText(this).apply { hint="ابحث عن قناة..."; setSingleLine(true); textSize=14f; setPadding(dp(12),dp(8),dp(12),dp(8)); background=rounded(cardColor,14); setTextColor(ink); setHintTextColor(muted); addTextChangedListener(SimpleWatcher {
                displayedLimit = renderBatchSize
                render()
            }) }
            root.addView(search, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10); bottomMargin=dp(8) })
            count = text("القنوات: 0", 14f, blue, true).apply { gravity=Gravity.END; setPadding(0,0,0,dp(8)) }; root.addView(count)
            val scroll = ScrollView(this).apply { isFillViewport=false }
            list = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
            groupMoveBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(dp(8), dp(6), dp(8), dp(6)); visibility = View.GONE
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    if (dark) intArrayOf(Color.rgb(31,47,66), Color.rgb(15,27,42)) else intArrayOf(Color.WHITE, Color.rgb(228,241,251))).apply {
                    cornerRadius = dp(22).toFloat(); setStroke(dp(1), if (dark) Color.rgb(75,111,143) else Color.rgb(177,211,234))
                }
            }
            groupMoveBar.addView(button("↑ خطوة", softBlue, ink).apply { setOnClickListener { shiftSelected(-1) } }, LinearLayout.LayoutParams(0,dp(44),0.8f).apply { marginEnd=dp(5) })
            groupMoveBar.addView(button("تحريك المجموعة", blue, Color.WHITE).apply { setOnClickListener { moveSelectedToNumber() } }, LinearLayout.LayoutParams(0,dp(44),1.5f).apply { marginEnd=dp(5) })
            groupMoveBar.addView(button("↓ خطوة", softBlue, ink).apply { setOnClickListener { shiftSelected(1) } }, LinearLayout.LayoutParams(0,dp(44),0.8f))
            root.addView(groupMoveBar, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(6); bottomMargin=dp(4) })
            root.addView(text("تعديل الاسم والحذف والترتيب، مع الحفاظ على روابط البث.",12f,muted,false).apply { gravity=Gravity.CENTER; setPadding(0,dp(6),0,0) })
            setContentView(root); render()
            if (savedInstanceState == null) {
                val incoming = intent.data ?: (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                if (incoming != null && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND)) {
                    root.post { readPlaylist(incoming) }
                } else if (intent.getBooleanExtra("pick_file_on_start", false)) {
                    root.post { openFile.launch(arrayOf("*/*")) }
                }
            }
        } catch (e: Throwable) {
            val report = android.util.Log.getStackTraceString(e)
            android.widget.TextView(this).apply {
                text = "حدث خطأ أثناء فتح محرر M3U\n\n${e.javaClass.name}: ${e.message}\n\n$report"
                textSize = 14f
                setTextColor(android.graphics.Color.RED)
                setPadding(24, 24, 24, 24)
            }.also { setContentView(it) }
        }
    }

    private fun readPlaylist(uri: Uri) {
        try {
            val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذر قراءة الملف")
            val content = when {
                raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte() -> String(raw, 2, raw.size - 2, Charsets.UTF_16LE)
                raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte() -> String(raw, 2, raw.size - 2, Charsets.UTF_16BE)
                else -> raw.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            }
            val lines = content.replace("\u0000", "").replace("\r\n", "\n").replace('\r', '\n').lines()
            playlistHeader = lines.firstOrNull { it.trim().startsWith("#EXTM3U") } ?: "#EXTM3U"
            channels.clear(); selectedChannels.clear(); var ext = "#EXTINF:-1"
            lines.forEach { raw -> val line=raw.trim(); when {
                line.startsWith("#EXTINF", true) -> ext=line
                line.isNotEmpty() && !line.startsWith("#") -> { val name=ext.substringAfterLast(',', "قناة").trim().ifBlank { "قناة" }; channels.add(Channel(ext,name,line)); ext="#EXTINF:-1" }
            } }
            render()
            if (channels.isEmpty()) toast("الملف اتفتح لكن مفيهوش روابط قنوات قابلة للتحرير")
            else toast("تم فتح ${channels.size} قناة")
        } catch (e: Exception) { toast("تعذر فتح القائمة: ${e.message ?: "ملف غير صالح"}") }
    }
    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) { null }
    }

    private fun writePlaylist(uri: Uri) {
        try { contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { out -> out.write(playlistHeader); out.newLine(); channels.forEach { c -> out.write(c.extinf.substringBeforeLast(',', c.extinf) + "," + c.name); out.newLine(); out.write(c.url); out.newLine() } }; toast("تم حفظ القائمة") }
        catch(e:Exception){ toast("فشل الحفظ: ${e.message}") }
    }
    private fun render() {
        if (!::list.isInitialized) return

        list.removeAllViews()

        val q = if (::search.isInitialized) search.text.toString().trim() else ""
        val filtered = channels.withIndex().filter {
            it.value.name.contains(q, true) ||
                it.value.url.contains(q, true) ||
                it.value.extinf.contains(q, true)
        }

        val visible = filtered.take(displayedLimit)

        if (::count.isInitialized) {
            count.text = "القنوات: ${channels.size}  •  نتائج البحث: ${filtered.size}  •  المعروض: ${visible.size}"
        }

        visible.forEach { (index, c) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(cardColor, 18)
                elevation = dp(3).toFloat()
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }

            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val check = CheckBox(this).apply {
                buttonTintList = android.content.res.ColorStateList.valueOf(
                    if (dark) accentGold else blue
                )
                isChecked = selectedChannels.contains(c)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedChannels.add(c)
                    else selectedChannels.remove(c)
                    updateGroupMoveBar()
                }
            }

            titleRow.addView(check, LinearLayout.LayoutParams(dp(42), -2))
            titleRow.addView(
                text("${index + 1}. ${c.name}", 16f, ink, true),
                LinearLayout.LayoutParams(0, -2, 1f)
            )
            card.addView(titleRow)

            card.addView(
                text(c.url, 11f, muted, false).apply {
                    maxLines = 2
                    setPadding(0, dp(4), 0, dp(8))
                }
            )

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            row.addView(
                button("تعديل الاسم", blue, Color.WHITE).apply {
                    setOnClickListener { editName(index) }
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = dp(4)
                }
            )

            row.addView(
                button("↑", softBlue, blue).apply {
                    setOnClickListener {
                        if (index > 0) {
                            val item = channels.removeAt(index)
                            channels.add(index - 1, item)
                            render()
                        }
                    }
                },
                LinearLayout.LayoutParams(0, -2, 0.45f).apply {
                    marginEnd = dp(4)
                }
            )

            row.addView(
                button("↓", softBlue, blue).apply {
                    setOnClickListener {
                        if (index < channels.lastIndex) {
                            val item = channels.removeAt(index)
                            channels.add(index + 1, item)
                            render()
                        }
                    }
                },
                LinearLayout.LayoutParams(0, -2, 0.45f).apply {
                    marginEnd = dp(4)
                }
            )

            row.addView(
                button("حذف", Color.rgb(255, 235, 235), Color.RED).apply {
                    setOnClickListener {
                        selectedChannels.remove(channels[index])
                        channels.removeAt(index)
                        render()
                        updateGroupMoveBar()
                    }
                },
                LinearLayout.LayoutParams(0, -2, 0.7f)
            )

            card.addView(row)
            list.addView(
                card,
                LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(8)
                }
            )
        }

        if (visible.size < filtered.size) {
            val remaining = filtered.size - visible.size
            val loadMore = button(
                "عرض 100 قناة إضافية  •  متبقي $remaining",
                blue,
                Color.WHITE
            ).apply {
                setOnClickListener {
                    displayedLimit += renderBatchSize
                    render()
                }
            }

            list.addView(
                loadMore,
                LinearLayout.LayoutParams(-1, -2).apply {
                    topMargin = dp(8)
                    bottomMargin = dp(16)
                }
            )
        }

        updateGroupMoveBar()
    }

    private fun updateGroupMoveBar() { if(::groupMoveBar.isInitialized) groupMoveBar.visibility=if(selectedChannels.isEmpty()) View.GONE else View.VISIBLE }
    private fun moveSelectedToNumber() {
        val chosen=channels.filter { selectedChannels.contains(it) }
        if(chosen.isEmpty()) { toast("حدد قنوات أولاً"); return }
        val input=EditText(this).apply { hint="رقم بداية المجموعة (1-${channels.size})"; inputType=android.text.InputType.TYPE_CLASS_NUMBER; setTextColor(ink); setHintTextColor(muted); setText((channels.indexOf(chosen.first())+1).toString()); selectAll() }
        AlertDialog.Builder(this).setTitle("تحريك ${chosen.size} قناة معاً").setView(input)
            .setPositiveButton("تحريك") { _,_ ->
                val target=input.text.toString().toIntOrNull()
                if(target==null || target !in 1..channels.size) { toast("اكتب رقم صحيح من 1 إلى ${channels.size}"); return@setPositiveButton }
                val ordered=channels.filter { selectedChannels.contains(it) }
                channels.removeAll { selectedChannels.contains(it) }
                channels.addAll((target-1).coerceIn(0,channels.size),ordered)
                selectedChannels.clear(); render(); toast("تم تحريك المجموعة")
            }.setNegativeButton("إلغاء",null).show()
    }
    private fun shiftSelected(direction:Int) {
        if(selectedChannels.isEmpty()) { toast("حدد قنوات أولاً"); return }
        if(direction<0) { for(i in 1 until channels.size) if(selectedChannels.contains(channels[i]) && !selectedChannels.contains(channels[i-1])) java.util.Collections.swap(channels,i,i-1) }
        else { for(i in channels.lastIndex-1 downTo 0) if(selectedChannels.contains(channels[i]) && !selectedChannels.contains(channels[i+1])) java.util.Collections.swap(channels,i,i+1) }
        render(); toast(if(direction<0) "تم تحريك المجموعة خطوة لأعلى" else "تم تحريك المجموعة خطوة لأسفل")
    }
    private fun addChannel() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
        val name = EditText(this).apply { hint = "اسم القناة"; setTextColor(ink); setHintTextColor(muted) }
        val url = EditText(this).apply { hint = "رابط البث (http/https/rtsp)"; setTextColor(ink); setHintTextColor(muted) }
        box.addView(name); box.addView(url)
        AlertDialog.Builder(this).setTitle("إضافة قناة جديدة").setView(box)
            .setPositiveButton("إضافة") { _, _ ->
                val n = name.text.toString().trim(); val u = url.text.toString().trim()
                if (n.isBlank() || u.isBlank()) toast("اكتب اسم القناة ورابطها")
                else { channels.add(Channel("#EXTINF:-1", n, u)); render(); toast("تمت إضافة القناة") }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun bulkMove() {
        if (selectedChannels.isEmpty()) { toast("حدد القنوات من مربعات الاختيار أولاً"); return }
        moveSelectedToNumber()
    }

    private fun editName(index:Int) { val input=EditText(this).apply { setText(channels[index].name); selectAll() }; AlertDialog.Builder(this).setTitle("تعديل اسم القناة").setView(input).setPositiveButton("حفظ"){_,_-> val n=input.text.toString().trim(); if(n.isNotEmpty()){channels[index].name=n; render()} }.setNegativeButton("إلغاء",null).show() }
    private fun text(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{ text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD }
    private fun button(s:String,bg:Int,fg:Int)=TextView(this).apply{ text=s;textSize=14f;gravity=Gravity.CENTER;setTextColor(fg);typeface=Typeface.DEFAULT_BOLD;background=rounded(bg,13);setPadding(dp(10),dp(12),dp(10),dp(12)) }
    private fun rounded(color:Int,r:Int)=GradientDrawable().apply{
        cornerRadius=dp(r).toFloat()
        val shade = if (dark) Color.rgb(25, 43, 62) else Color.rgb(235, 244, 250)
        colors = intArrayOf(color, blend(color, shade))
        orientation = GradientDrawable.Orientation.TL_BR
        setStroke(dp(1), if(dark) Color.rgb(73,105,132) else Color.rgb(181,207,229))
    }
    private fun blend(a:Int,b:Int):Int { val ratio=0.20f; return Color.rgb((Color.red(a)*(1-ratio)+Color.red(b)*ratio).toInt(),(Color.green(a)*(1-ratio)+Color.green(b)*ratio).toInt(),(Color.blue(a)*(1-ratio)+Color.blue(b)*ratio).toInt()) }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private class SimpleWatcher(val changed:()->Unit):android.text.TextWatcher { override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed()};override fun afterTextChanged(s:android.text.Editable?){} }

    override fun onResume() {
        super.onResume()
        GlobalAppLock.attach(this)
    }
}
