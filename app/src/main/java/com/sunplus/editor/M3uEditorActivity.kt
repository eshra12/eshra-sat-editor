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
    private val ink = Color.rgb(38, 35, 55)

    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        setTheme(if (theme == "dark") R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(235, 246, 252)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(12)); setBackgroundColor(Color.rgb(235,246,252)) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val back = button("‹  رجوع", Color.WHITE, ink).apply { setOnClickListener { finish() } }
        top.addView(back)
        top.addView(text("محرر M3U / M3U8", 21f, ink, true), LinearLayout.LayoutParams(0,-2,1f).apply { gravity = Gravity.END })
        root.addView(top)
        root.addView(text("محرك مستقل لتحرير قوائم IPTV", 13f, Color.GRAY, false).apply { gravity = Gravity.END; setPadding(0,dp(6),0,dp(12)) })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("فتح ملف", blue, Color.WHITE).apply { setOnClickListener { openFile.launch(arrayOf("*/*")) } }, LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(6) })
        actions.addView(button("حفظ / تصدير", Color.WHITE, ink).apply { setOnClickListener { if(channels.isEmpty()) toast("افتح قائمة أولًا") else saveFile.launch("ESHRA_SAT_playlist.m3u8") } }, LinearLayout.LayoutParams(0,-2,1f))
        root.addView(actions)
        search = EditText(this).apply { hint="ابحث عن قناة..."; setSingleLine(true); textSize=14f; setPadding(dp(12),dp(8),dp(12),dp(8)); background=rounded(Color.WHITE,14); addTextChangedListener(SimpleWatcher { render() }) }
        root.addView(search, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10); bottomMargin=dp(8) })
        count = text("القنوات: 0", 14f, blue, true).apply { gravity=Gravity.END; setPadding(0,0,0,dp(8)) }; root.addView(count)
        val scroll = ScrollView(this).apply { isFillViewport=false }
        list = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        root.addView(text("تعديل الاسم والحذف والترتيب، مع الحفاظ على روابط البث.",12f,Color.GRAY,false).apply { gravity=Gravity.CENTER; setPadding(0,dp(8),0,0) })
        setContentView(root); render()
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
            val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; background=rounded(Color.WHITE,16); setPadding(dp(12),dp(10),dp(12),dp(10)) }
            card.addView(text("${index+1}. ${c.name}",16f,ink,true))
            card.addView(text(c.url,11f,Color.GRAY,false).apply { maxLines=2; setPadding(0,dp(4),0,dp(8)) })
            val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
            row.addView(button("تعديل الاسم",blue,Color.WHITE).apply { setOnClickListener { editName(index) } },LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(4) })
            row.addView(button("↑",Color.rgb(230,242,250),blue).apply { setOnClickListener { if(index>0){ val item=channels.removeAt(index); channels.add(index-1,item); render() } } },LinearLayout.LayoutParams(0,-2,0.45f).apply { marginEnd=dp(4) })
            row.addView(button("↓",Color.rgb(230,242,250),blue).apply { setOnClickListener { if(index<channels.lastIndex){ val item=channels.removeAt(index); channels.add(index+1,item); render() } } },LinearLayout.LayoutParams(0,-2,0.45f).apply { marginEnd=dp(4) })
            row.addView(button("حذف",Color.rgb(255,235,235),Color.RED).apply { setOnClickListener { channels.removeAt(index); render() } },LinearLayout.LayoutParams(0,-2,0.7f))
            card.addView(row); list.addView(card,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
        }
    }
    private fun editName(index:Int) { val input=EditText(this).apply { setText(channels[index].name); selectAll() }; AlertDialog.Builder(this).setTitle("تعديل اسم القناة").setView(input).setPositiveButton("حفظ"){_,_-> val n=input.text.toString().trim(); if(n.isNotEmpty()){channels[index].name=n; render()} }.setNegativeButton("إلغاء",null).show() }
    private fun text(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{ text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD }
    private fun button(s:String,bg:Int,fg:Int)=TextView(this).apply{ text=s;textSize=14f;gravity=Gravity.CENTER;setTextColor(fg);typeface=Typeface.DEFAULT_BOLD;background=rounded(bg,13);setPadding(dp(10),dp(12),dp(10),dp(12)) }
    private fun rounded(color:Int,r:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private class SimpleWatcher(val changed:()->Unit):android.text.TextWatcher { override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed()};override fun afterTextChanged(s:android.text.Editable?){} }
}
