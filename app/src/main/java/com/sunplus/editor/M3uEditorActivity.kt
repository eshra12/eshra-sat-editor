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
    private lateinit var list: LinearLayout
    private lateinit var count: TextView
    private lateinit var search: EditText
    private var playlistHeader = "#EXTM3U"
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { readPlaylist(it) } }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/x-mpegURL")) { uri -> uri?.let { writePlaylist(it) } }
    private val blue = Color.rgb(0, 126, 207)
    private var dark = false
    private var ink = Color.rgb(38, 35, 55)
    private var pageColor = Color.rgb(235, 246, 252)
    private var cardColor = Color.WHITE
    private var muted = Color.GRAY
    private var softBlue = Color.rgb(230, 242, 250)

    private fun applyColors(isDark: Boolean) {
        dark = isDark
        ink = if (dark) Color.rgb(235, 239, 247) else Color.rgb(38, 35, 55)
        pageColor = if (dark) Color.rgb(18, 22, 30) else Color.rgb(235, 246, 252)
        cardColor = if (dark) Color.rgb(35, 42, 54) else Color.WHITE
        muted = if (dark) Color.rgb(169, 180, 195) else Color.GRAY
        softBlue = if (dark) Color.rgb(47, 62, 82) else Color.rgb(230, 242, 250)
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
            val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(12)); setBackgroundColor(pageColor) }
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
            search = EditText(this).apply { hint="ابحث عن قناة..."; setSingleLine(true); textSize=14f; setPadding(dp(12),dp(8),dp(12),dp(8)); background=rounded(cardColor,14); setTextColor(ink); setHintTextColor(muted); addTextChangedListener(SimpleWatcher { render() }) }
            root.addView(search, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10); bottomMargin=dp(8) })
            count = text("القنوات: 0", 14f, blue, true).apply { gravity=Gravity.END; setPadding(0,0,0,dp(8)) }; root.addView(count)
            val scroll = ScrollView(this).apply { isFillViewport=false }
            list = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
            root.addView(text("تعديل الاسم والحذف والترتيب، مع الحفاظ على روابط البث.",12f,Color.GRAY,false).apply { gravity=Gravity.CENTER; setPadding(0,dp(8),0,0) })
            setContentView(root); render()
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
            val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("تعذر قراءة الملف")
            val lines = content.removePrefix("\uFEFF").lines()
            playlistHeader = lines.firstOrNull { it.trim().startsWith("#EXTM3U") } ?: "#EXTM3U"
            channels.clear(); var ext = "#EXTINF:-1"
            lines.forEach { raw -> val line=raw.trim(); when {
                line.startsWith("#EXTINF", true) -> ext=line
                line.isNotEmpty() && !line.startsWith("#") -> { val name=ext.substringAfterLast(',', "قناة").trim().ifBlank { "قناة" }; channels.add(Channel(ext,name,line)); ext="#EXTINF:-1" }
            } }
            render(); toast("تم فتح ${channels.size} قناة")
        } catch (e: Exception) { toast("تعذر فتح القائمة: ${e.message ?: "ملف غير صالح"}") }
    }
    private fun writePlaylist(uri: Uri) {
        try { contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { out -> out.write(playlistHeader); out.newLine(); channels.forEach { c -> out.write(c.extinf.substringBeforeLast(',', c.extinf) + "," + c.name); out.newLine(); out.write(c.url); out.newLine() } }; toast("تم حفظ القائمة") }
        catch(e:Exception){ toast("فشل الحفظ: ${e.message}") }
    }
    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews(); val q=if(::search.isInitialized) search.text.toString().trim() else ""
        val filtered=channels.withIndex().filter { it.value.name.contains(q,true) || it.value.url.contains(q,true) }
        if(::count.isInitialized) count.text="القنوات: ${channels.size}  •  المعروض: ${filtered.size}"
        filtered.forEach { (index,c) ->
            val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; background=rounded(cardColor,16); setPadding(dp(12),dp(10),dp(12),dp(10)) }
            card.addView(text("${index+1}. ${c.name}",16f,ink,true))
            card.addView(text(c.url,11f,muted,false).apply { maxLines=2; setPadding(0,dp(4),0,dp(8)) })
            val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
            row.addView(button("تعديل الاسم",blue,Color.WHITE).apply { setOnClickListener { editName(index) } },LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(4) })
            row.addView(button("↑",softBlue,blue).apply { setOnClickListener { if(index>0){ val item=channels.removeAt(index); channels.add(index-1,item); render() } } },LinearLayout.LayoutParams(0,-2,0.45f).apply { marginEnd=dp(4) })
            row.addView(button("↓",softBlue,blue).apply { setOnClickListener { if(index<channels.lastIndex){ val item=channels.removeAt(index); channels.add(index+1,item); render() } } },LinearLayout.LayoutParams(0,-2,0.45f).apply { marginEnd=dp(4) })
            row.addView(button("حذف",Color.rgb(255,235,235),Color.RED).apply { setOnClickListener { channels.removeAt(index); render() } },LinearLayout.LayoutParams(0,-2,0.7f))
            card.addView(row); list.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
        }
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
        if (channels.isEmpty()) { toast("افتح قائمة أولًا"); return }
        val labels = channels.mapIndexed { i, c -> "${i + 1}. ${c.name}" }.toTypedArray()
        val checked = BooleanArray(channels.size)
        AlertDialog.Builder(this).setTitle("حدد القنوات المراد نقلها")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("التالي") { _, _ ->
                val selected = channels.indices.filter { checked[it] }
                if (selected.isEmpty()) { toast("لم تحدد قنوات"); return@setPositiveButton }
                val input = EditText(this).apply { hint = "رقم المكان الجديد (1-${channels.size})"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; setTextColor(ink) }
                AlertDialog.Builder(this).setTitle("نقل ${selected.size} قناة").setView(input)
                    .setPositiveButton("نقل") { _, _ ->
                        val target = input.text.toString().toIntOrNull()?.coerceIn(1, channels.size)?.minus(1)
                        if (target == null) { toast("اكتب رقم مكان صحيح"); return@setPositiveButton }
                        val moving = selected.map { channels[it] }
                        selected.sortedDescending().forEach { channels.removeAt(it) }
                        val insertion = target.coerceAtMost(channels.size)
                        channels.addAll(insertion, moving); render(); toast("تم نقل القنوات المحددة")
                    }.setNegativeButton("إلغاء", null).show()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun editName(index:Int) { val input=EditText(this).apply { setText(channels[index].name); selectAll() }; AlertDialog.Builder(this).setTitle("تعديل اسم القناة").setView(input).setPositiveButton("حفظ"){_,_-> val n=input.text.toString().trim(); if(n.isNotEmpty()){channels[index].name=n; render()} }.setNegativeButton("إلغاء",null).show() }
    private fun text(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{ text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD }
    private fun button(s:String,bg:Int,fg:Int)=TextView(this).apply{ text=s;textSize=14f;gravity=Gravity.CENTER;setTextColor(fg);typeface=Typeface.DEFAULT_BOLD;background=rounded(bg,13);setPadding(dp(10),dp(12),dp(10),dp(12)) }
    private fun rounded(color:Int,r:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private class SimpleWatcher(val changed:()->Unit):android.text.TextWatcher { override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed()};override fun afterTextChanged(s:android.text.Editable?){} }
}
