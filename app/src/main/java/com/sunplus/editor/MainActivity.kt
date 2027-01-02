package com.sunplus.editor

import android.app.AlertDialog
import android.net.Uri
import android.content.Context
import android.content.Intent
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.AdapterView
import android.widget.FrameLayout
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Collections
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvStats: TextView
    private lateinit var tvFileSizeBadge: TextView
    private lateinit var tvChannelCountBadge: TextView
    private lateinit var tvSatCountBadge: TextView
    private lateinit var recyclerChannels: RecyclerView
    private var addingChannelRows = false
    private var pageAppendPosted = false
    private var suppressSatelliteCallback = false
    private lateinit var etSearch: EditText
    private lateinit var btnFilterClean: Button
    private lateinit var spinnerSatellites: Spinner
    private lateinit var btnTheme: Button
    private val worker = Executors.newSingleThreadExecutor()
    // Single serial worker. Keep submitted requests queued: silently discarding the
    // newest request can leave the UI permanently showing “updating list”.
    private val filterWorker = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        LinkedBlockingQueue<Runnable>(),
        ThreadPoolExecutor.AbortPolicy()
    )
    // Coalesce rapid search/filter changes before taking the channel snapshot.
    private val filterHandler = Handler(Looper.getMainLooper())
    private var pendingFilterRunnable: Runnable? = null
    private val filterGeneration = AtomicInteger(0)
    private val translationCache by lazy { getSharedPreferences("translation_cache", Context.MODE_PRIVATE) }

    private var rawFileBytes: ByteArray? = null
    private var pendingExportBytes: ByteArray? = null
    private val allChannels = mutableListOf<ChannelItem>()
    private val visibleChannels = mutableListOf<ChannelItem>()
    private val satelliteOptions = mutableListOf(SunplusCodec.ALL_SATELLITES)
    private val selectedChannelIds = linkedSetOf<Int>()
    private val globalOrder = HashMap<Int, Int>()
    private val satelliteOrder = HashMap<Int, Int>()
    private lateinit var tvSelectionStatus: TextView
    private var selectionMoveBar: View? = null
    private lateinit var satAdapter: ArrayAdapter<String>
    private lateinit var adapter: ChannelAdapter

    private var arabicOnlyMode = false
    private var channelKindFilter = "ALL"
    private data class EditSnapshot(val names: Map<Int, String>, val satellites: Map<Int, String>)
    private val undoStack = ArrayDeque<EditSnapshot>()
    private var selectedSatellite = SunplusCodec.ALL_SATELLITES

    private val openFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) loadFile(uri)
    }

    private val saveFileLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) saveFile(uri)
    }
    private val compareFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) compareWithFile(uri)
    }
    private val satelliteDonorLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) chooseSatellitesFromDonor(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val passedTheme = intent.getStringExtra("appearance_theme")
        if (passedTheme != null) {
            getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("theme", passedTheme).apply()
            intent.removeExtra("appearance_theme") // Prevent recreate() from restoring the old home-screen choice.
        }
        val savedTheme = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", "light") ?: "light"
        val nightMode = if (savedTheme == "dark") AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        // Select the concrete resource theme before Activity creation, then synchronize
        // AppCompat's night configuration so values-night resources are actually applied.
        setTheme(if (savedTheme == "dark") R.style.Theme_SunplusEditor_Dark else R.style.Theme_SunplusEditor_Light)
        AppCompatDelegate.setDefaultNightMode(nightMode)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBars(savedTheme)


        tvStatus = findViewById(R.id.tvStatus)
        tvStats = findViewById(R.id.tvStats)
        tvFileSizeBadge = findViewById(R.id.tvFileSizeBadge)
        tvChannelCountBadge = findViewById(R.id.tvChannelCountBadge)
        tvSatCountBadge = findViewById(R.id.tvSatCountBadge)
        recyclerChannels = findViewById(R.id.recyclerChannels)
        etSearch = findViewById(R.id.etSearch)
        btnFilterClean = findViewById(R.id.btnFilterClean)
        spinnerSatellites = findViewById(R.id.spinnerSatellites)
        btnTheme = findViewById(R.id.btnTheme)

        // Keep all editor controls visible on phones too; compact channel-row sizing is applied in ChannelAdapter.

        val btnOpen: Button = findViewById(R.id.btnOpen)
        val btnAutoArabize: Button = findViewById(R.id.btnAutoArabize)
        val btnSave: Button = findViewById(R.id.btnSave)
        val btnAutoSort: Button = findViewById(R.id.btnAutoSort)
        val btnToolsHub: Button = findViewById(R.id.btnToolsHub)

        satAdapter = ArrayAdapter(this, R.layout.spinner_item_dark, satelliteOptions).apply {
            setDropDownViewResource(R.layout.spinner_dropdown_dark)
        }
        spinnerSatellites.adapter = satAdapter
        spinnerSatellites.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedSatellite = satelliteOptions.getOrElse(position) { SunplusCodec.ALL_SATELLITES }
                // Spinner may dispatch its first selection immediately when its adapter
                // is attached, before ChannelAdapter and RecyclerView are initialized.
                // Guard this callback to prevent a launch-time crash/black screen.
                if (::adapter.isInitialized && !suppressSatelliteCallback) {
                    // Avoid layout animations on every TV/Radio/satellite switch.
                    // They repeatedly animate dozens of rows and cause visible stalls.
                    adapter.resetAnimations()
                    applyFilters()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        adapter = ChannelAdapter(
            items = visibleChannels,
            globalOrder = globalOrder,
            satelliteOrder = satelliteOrder,
            onEditClick = { item, pos -> showEditDialog(item, pos) },
            onMoveUp = { pos -> moveChannel(pos, pos - 1) },
            onMoveDown = { pos -> moveChannel(pos, pos + 1) },
            onMoveToNumber = { item -> showMoveToNumberDialog(item) },
            selectedIds = selectedChannelIds,
            onSelectionChanged = { updateSelectionStatus() }
        )

        tvSelectionStatus = TextView(this).apply {
            text = "التحديد: 0"
            setTextColor(getColor(R.color.text_primary))
            textSize = 12f
            setPadding(18, 8, 18, 8)
            setOnClickListener { showGroupActions() }
        }
        (recyclerChannels.parent as? android.view.ViewGroup)?.let { parent ->
            val wrapper = parent as? FrameLayout
            wrapper?.addView(tvSelectionStatus, FrameLayout.LayoutParams(-1, dpUi(38), android.view.Gravity.TOP))
            recyclerChannels.setPadding(recyclerChannels.paddingLeft, dpUi(38), dpUi(36), dpUi(8))
            val moveBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
                setPadding(dpUi(8), dpUi(6), dpUi(8), dpUi(6))
                background = android.graphics.drawable.GradientDrawable().apply {
                    colors = if (savedTheme == "dark") intArrayOf(0xF2223042.toInt(), 0xF0142233.toInt()) else intArrayOf(0xF5FFFFFF.toInt(), 0xF0EAF5FC.toInt())
                    orientation = android.graphics.drawable.GradientDrawable.Orientation.TL_BR
                    cornerRadius = dpUi(22).toFloat()
                    setStroke(dpUi(1), if (savedTheme == "dark") 0xFF587B98.toInt() else 0xFFB6D7EA.toInt())
                }
                visibility = View.GONE
            }
            val moveGroup = Button(this).apply {
                text = "تحريك المجموعة"
                isAllCaps = false; textSize = 13f; setTextColor(if (savedTheme == "dark") 0xFFF0FAFF.toInt() else 0xFF17445E.toInt())
                background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, if (savedTheme == "dark") intArrayOf(0xFF1B7897.toInt(), 0xFF245B83.toInt()) else intArrayOf(0xFFBFEAFF.toInt(), 0xFFDAF3FF.toInt())).apply { cornerRadius = dpUi(15).toFloat(); setStroke(dpUi(1), if (savedTheme == "dark") 0xFF55C7E6.toInt() else 0xFF8CCCE8.toInt()) }
                setOnClickListener {
                    val selected = allChannels.filter { selectedChannelIds.contains(it.id) && it.editable }
                    if (selected.isNotEmpty()) showMoveGroupToNumberDialog(selected)
                }
            }
            val moveUpGroup = Button(this).apply { text = "↑ خطوة"; isAllCaps = false; textSize = 12f; setTextColor(if (savedTheme == "dark") 0xFFEAF5FF.toInt() else 0xFF31516D.toInt()); background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, if (savedTheme == "dark") intArrayOf(0xFF293B50.toInt(), 0xFF1B2B3D.toInt()) else intArrayOf(0xFFFFFFFF.toInt(), 0xFFE7F2FA.toInt())).apply { cornerRadius = dpUi(14).toFloat(); setStroke(dpUi(1), if (savedTheme == "dark") 0xFF526D86.toInt() else 0xFFB8D1E4.toInt()) }; setOnClickListener { shiftSelectedGroup(-1) } }
            val moveDownGroup = Button(this).apply { text = "↓ خطوة"; isAllCaps = false; textSize = 12f; setTextColor(if (savedTheme == "dark") 0xFFEAF5FF.toInt() else 0xFF31516D.toInt()); background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, if (savedTheme == "dark") intArrayOf(0xFF293B50.toInt(), 0xFF1B2B3D.toInt()) else intArrayOf(0xFFFFFFFF.toInt(), 0xFFE7F2FA.toInt())).apply { cornerRadius = dpUi(14).toFloat(); setStroke(dpUi(1), if (savedTheme == "dark") 0xFF526D86.toInt() else 0xFFB8D1E4.toInt()) }; setOnClickListener { shiftSelectedGroup(1) } }
            moveBar.addView(moveUpGroup, LinearLayout.LayoutParams(0, dpUi(44), 0.8f).apply { marginEnd = dpUi(5) })
            moveBar.addView(moveGroup, LinearLayout.LayoutParams(0, dpUi(44), 1.5f).apply { marginEnd = dpUi(5) })
            moveBar.addView(moveDownGroup, LinearLayout.LayoutParams(0, dpUi(44), 0.8f))
            wrapper?.addView(moveBar, FrameLayout.LayoutParams(-1, dpUi(56), android.view.Gravity.BOTTOM).apply {
                leftMargin = dpUi(8); rightMargin = dpUi(8); bottomMargin = dpUi(6)
            })
            selectionMoveBar = moveBar
            recyclerChannels.setPadding(recyclerChannels.paddingLeft, dpUi(38), dpUi(36), dpUi(8))
        }

        recyclerChannels.layoutManager = LinearLayoutManager(this).apply {
            // Prefetch more rows so fast flings have ready-to-bind channel cards.
            initialPrefetchItemCount = 24
        }
        recyclerChannels.setHasFixedSize(false)
        recyclerChannels.setItemViewCacheSize(48)
        recyclerChannels.recycledViewPool.setMaxRecycledViews(0, 64)
        recyclerChannels.itemAnimator = null
        recyclerChannels.isNestedScrollingEnabled = false
        recyclerChannels.layoutAnimation = null
        recyclerChannels.adapter = adapter

        // The channel list owns the remaining screen height and scrolls independently.
        recyclerChannels.isNestedScrollingEnabled = true
        findViewById<FastScrollerView>(R.id.fastScroller).visibility = View.GONE

        // Keep startup rendering static and lightweight on low-memory devices.

        btnOpen.setOnClickListener { openFileLauncher.launch(arrayOf("*/*")) }
        findViewById<View>(R.id.btnOpenIcon).setOnClickListener { openFileLauncher.launch(arrayOf("*/*")) }
        findViewById<View>(R.id.btnSaveIcon).setOnClickListener { showPreSaveDialog() }
                findViewById<View>(R.id.btnSettingsIcon).setOnClickListener { toggleToolsPanel() }
        findViewById<View>(R.id.btnUndoIcon).setOnClickListener { undoLastEdit() }
        if (savedInstanceState == null && intent.getBooleanExtra("pick_file_on_start", false)) {
            btnOpen.post { openFileLauncher.launch(arrayOf("*/*")) }
        }
        btnTheme.visibility = View.GONE
        val undoButton = com.google.android.material.button.MaterialButton(this).apply {
            text = "↶ تراجع خطوة"; textSize = 12f; isAllCaps = false
            setOnClickListener { undoLastEdit() }
        }
        (btnTheme.parent as? LinearLayout)?.addView(undoButton, LinearLayout.LayoutParams(-1, dpUi(38)).apply { topMargin = dpUi(6) })

        tvSatCountBadge.setOnClickListener { showSatelliteManager() }

        btnAutoArabize.visibility = View.GONE
        findViewById<View>(R.id.btnAutoSort).visibility = View.GONE

        btnAutoArabize.setOnClickListener {
            pushUndoSnapshot()
            if (allChannels.isEmpty()) {
                Toast.makeText(this, "افتح ملف قنوات الأول", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            var changed = 0
            val targets = if (selectedSatellite == SunplusCodec.ALL_SATELLITES) allChannels
            else allChannels.filter { it.satellite == selectedSatellite }
            targets.forEach {
                val ar = SunplusCodec.autoArabize(it.name)
                if (ar != it.name) {
                    it.name = ar
                    changed++
                }
            }
            adapter.notifyDataSetChanged()
            Toast.makeText(this, "تم تعريب $changed قناة", Toast.LENGTH_SHORT).show()
        }

        btnSave.setOnClickListener { showPreSaveDialog() }
        btnAutoSort.setOnClickListener { showAutoSortDialog() }
        btnToolsHub.setOnClickListener { toggleToolsPanel() }
        buildToolsGrid()

        val kindButtons = listOf(
            findViewById<com.google.android.material.button.MaterialButton>(R.id.btnAllChannels),
            findViewById<com.google.android.material.button.MaterialButton>(R.id.btnTvChannels),
            findViewById<com.google.android.material.button.MaterialButton>(R.id.btnRadioChannels)
        )
        fun updateKindButtons() {
            val values = listOf("ALL", "TV", "RADIO")
            kindButtons.forEachIndexed { i, button ->
                val active = channelKindFilter == values[i]
                button.setBackgroundColor(if (active) android.graphics.Color.rgb(124, 76, 218) else getColor(R.color.surface_card_alt))
                button.setTextColor(if (active) android.graphics.Color.WHITE else getColor(R.color.text_primary))
            }
        }
        kindButtons.forEachIndexed { i, button -> button.setOnClickListener {
            channelKindFilter = listOf("ALL", "TV", "RADIO")[i]
            updateKindButtons(); applyFilters()
        } }
        updateKindButtons()

        btnFilterClean.setOnClickListener {
            arabicOnlyMode = !arabicOnlyMode
            btnFilterClean.text = if (arabicOnlyMode) "الكل" else "العربي فقط"
            applyFilters()
        }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { applyFilters() }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Files selected from an Android file manager arrive through the router.
        if (savedInstanceState == null && intent.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> window.decorView.post { loadFile(uri) } }
        }
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        setIntent(newIntent)
        if (newIntent.action == Intent.ACTION_VIEW) {
            newIntent.data?.let { uri -> window.decorView.post { loadFile(uri) } }
        }
    }

    private fun updateThemeButton(theme: String) {
        btnTheme.text = if (theme == "dark") "☀ الوضع الفاتح" else "☾ الوضع الداكن"
    }

    private fun toggleTheme() {
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val current = prefs.getString("theme", "light") ?: "light"
        val next = if (current == "dark") "light" else "dark"
        prefs.edit().putString("theme", next).apply()
        val mode = if (next == "dark") AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        // setDefaultNightMode already recreates AppCompat activities when the mode changes.
        // Avoid a second manual recreate, which can race the first recreation and leave
        // the old palette on screen on some Android builds.
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun applySystemBars(theme: String) {
        val dark = false
        val barColor = getColor(R.color.bg_light)
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (dark) 0 else
                (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        }
    }

    private fun showRenameSatelliteDialog() {
        if (allChannels.isEmpty() || selectedSatellite == SunplusCodec.ALL_SATELLITES) {
            Toast.makeText(this, "اختار القمر من القائمة ثم اضغط إدارة الأقمار", Toast.LENGTH_SHORT).show(); return
        }
        val input = EditText(this).apply { setText(selectedSatellite); textDirection = View.TEXT_DIRECTION_RTL; hint = "اسم القمر الجديد" }
        AlertDialog.Builder(this).setTitle("إعادة تسمية القمر").setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val newName = SunplusCodec.cleanDisplayName(input.text.toString())
                if (newName.isNotBlank() && newName != selectedSatellite) {
                    pushUndoSnapshot()
                    allChannels.filter { it.satellite == selectedSatellite }.forEach { it.satellite = newName }
                    rebuildChannelPositions()
                    val old = selectedSatellite
                    val index = satelliteOptions.indexOf(old)
                    if (index >= 0) satelliteOptions[index] = newName
                    satAdapter.notifyDataSetChanged(); selectedSatellite = newName
                    spinnerSatellites.setSelection(satelliteOptions.indexOf(newName).coerceAtLeast(0))
                    applyFilters(); Toast.makeText(this, "تم تعديل اسم القمر وسيُحفظ داخل الملف", Toast.LENGTH_SHORT).show()
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun translateOnline() {
        if (allChannels.isEmpty()) { Toast.makeText(this, "افتح ملف قنوات أولاً", Toast.LENGTH_SHORT).show(); return }
        val targets = (if (selectedSatellite == SunplusCodec.ALL_SATELLITES) allChannels else allChannels.filter { it.satellite == selectedSatellite })
            .filter { it.name.any { c -> c in 'A'..'Z' || c in 'a'..'z' } && !SunplusCodec.hasArabicLetters(it.name) }
        if (targets.isEmpty()) { Toast.makeText(this, "لا توجد أسماء أجنبية تحتاج ترجمة", Toast.LENGTH_SHORT).show(); return }
        tvStatus.text = "جاري التعريب عبر الإنترنت…"
        worker.execute {
            var changed = 0
            for (channel in targets) {
                val key = channel.name.trim().uppercase()
                val cached = translationCache.getString(key, null)
                val translated = cached ?: runCatching {
                    val q = URLEncoder.encode(channel.name, "UTF-8")
                    val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=en|ar")
                    val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 9000; readTimeout = 9000; requestMethod = "GET" }
                    try {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        JSONObject(body).getJSONObject("responseData").getString("translatedText")
                    } finally { conn.disconnect() }
                }.getOrNull()
                if (!translated.isNullOrBlank() && translated != channel.name && translated.length < 38) {
                    channel.name = SunplusCodec.cleanDisplayName(translated)
                    translationCache.edit().putString(key, channel.name).apply()
                    changed++
                }
            }
            runOnUiThread {
                adapter.notifyDataSetChanged(); tvStatus.text = "اكتمل التعريب عبر الإنترنت"
                Toast.makeText(this, "تمت ترجمة $changed من ${targets.size} اسم. راجع الأسماء قبل الحفظ", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showFileTypeChooser() {
        val families = arrayOf("Sunplus / صن بلص", "أنواع أجهزة أخرى — قريباً")
        AlertDialog.Builder(this)
            .setTitle("اختر نوع جهاز الرسيفر")
            .setSingleChoiceItems(families, 0) { dialog, which ->
                dialog.dismiss()
                if (which != 0) {
                    Toast.makeText(this, "دعم الأنواع الأخرى سيضاف لاحقاً. المتاح حالياً Sunplus DB15.", Toast.LENGTH_LONG).show()
                } else showSunplusFormatChooser()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showSunplusFormatChooser() {
        val formats = arrayOf("DB15 — ملفات BIN / ABS (قراءة وتعديل)", "DB15S — دعم التحرير غير متاح لهذا التخطيط حالياً")
        AlertDialog.Builder(this)
            .setTitle("اختر صيغة ملف Sunplus")
            .setSingleChoiceItems(formats, 0) { dialog, which ->
                dialog.dismiss()
                if (which == 0) openFileLauncher.launch(arrayOf("*/*"))
                else Toast.makeText(this, "لم نفعّل DB15S حتى لا نخاطر بتلف ملف القنوات. اختر DB15 المدعوم.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("رجوع") { _, _ -> showFileTypeChooser() }
            .show()
    }

    private fun loadFile(uri: Uri) {
        // File I/O and binary parsing can take several seconds on large receiver dumps.
        // Keep both operations off the UI thread so the app remains responsive.
        tvStatus.text = "جارٍ قراءة ملف القنوات…"
        findViewById<View>(R.id.btnOpen)?.isEnabled = false
        findViewById<View>(R.id.btnSave)?.isEnabled = false
        worker.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
                require(bytes != null && bytes.isNotEmpty()) { "الملف فارغ أو تعذرت قراءته" }
                val parsed = SunplusCodec.scanChannels(bytes)
                require(parsed.isNotEmpty()) { "لم يتم العثور على قنوات مدعومة في الملف" }
                val sats = parsed.asSequence().map { it.satellite }.distinct().sorted().toList()
                // Prepare metadata while parsing is still on the worker thread.
                parsed.forEach { it.originalSatellite = it.satellite }
                val report = SunplusCodec.lastScanReport

                runOnUiThread {
                    try {
                        rawFileBytes = bytes
                        allChannels.clear()
                        allChannels.addAll(parsed)
                        rebuildChannelPositions()
                        selectedChannelIds.clear()
                        
                        satelliteOptions.clear()
                        satelliteOptions.add(SunplusCodec.ALL_SATELLITES)
                        satelliteOptions.addAll(sats)
                        satAdapter.notifyDataSetChanged()
                        selectedSatellite = SunplusCodec.ALL_SATELLITES
                        // Suppress the spinner callback during file initialization.
                        // Run exactly one filter pass after all file metadata is ready.
                        suppressSatelliteCallback = true
                        spinnerSatellites.setSelection(0)
                        suppressSatelliteCallback = false

                        val sizeMb = bytes.size / (1024f * 1024f)
                        tvFileSizeBadge.text = if (sizeMb >= 0.5f) String.format(Locale.ROOT, "%.2f MB", sizeMb) else "${bytes.size / 1024} KB"
                        tvChannelCountBadge.text = "${allChannels.size} قناة"
                        tvSatCountBadge.text = "${sats.size} قمر  ⚙"
                        tvStatus.text = if (report != null) {
                            "تمت قراءة ${report.total} سجل • تلفزيون ${report.tv} • راديو ${report.radio}" +
                                if (report.unknown > 0) " • غير معروف ${report.unknown} (للقراءة فقط)" else " • جميع السجلات معروفة"
                        } else "تم تحميل الملف بنجاح • جاهز للتعديل"
                        adapter.resetAnimations()
                        applyFilters()
                        recyclerChannels.scrollTo(0, 0)
                    } finally {
                        findViewById<View>(R.id.btnOpen)?.isEnabled = true
                        findViewById<View>(R.id.btnSave)?.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                val reason = e.message ?: e.javaClass.simpleName
                runOnUiThread {
                    findViewById<View>(R.id.btnOpen)?.isEnabled = true
                    findViewById<View>(R.id.btnSave)?.isEnabled = true
                    tvStatus.text = "تعذر فتح الملف"
                    AlertDialog.Builder(this)
                        .setTitle("تعذر قراءة ملف القنوات")
                        .setMessage("لم يتم تحميل الملف.\n\nالسبب: $reason\n\nتأكد أن الملف من نوع Sunplus المدعوم بصيغة BIN أو ABS.")
                        .setPositiveButton("اختيار ملف آخر") { _, _ -> openFileLauncher.launch(arrayOf("*/*")) }
                        .setNegativeButton("رجوع", null)
                        .show()
                }
            }
        }
    }

    /** Prepare and validate the export before Android's Save As picker is opened. */
    private fun showPreSaveDialog() {
        val base = rawFileBytes
        if (base == null || allChannels.isEmpty()) {
            Toast.makeText(this, "افتح ملف قنوات الأول", Toast.LENGTH_SHORT).show()
            return
        }

        val updated = try {
            SunplusCodec.applyChangesToBytes(base, allChannels)
        } catch (e: Exception) {
            AlertDialog.Builder(this)
                .setTitle("تعذر تجهيز الملف")
                .setMessage("لم يتم الحفظ لحماية ملفك الأصلي.\n\nالسبب: ${e.message}")
                .setPositiveButton("حسنًا", null).show()
            return
        }

        val validation = runCatching {
            require(updated.size == base.size) { "حجم الملف تغير بصورة غير متوقعة" }
            require(updated.size >= 4 && String(updated, 0, 4, Charsets.US_ASCII) == "db15") { "ترويسة DB15 غير سليمة" }
            val reparsed = SunplusCodec.scanChannels(updated)
            require(reparsed.size == allChannels.size) { "عدد القنوات بعد إعادة الفحص لا يطابق العدد قبل الحفظ" }
            val report = SunplusCodec.lastScanReport ?: error("لم يتم إنشاء تقرير الفحص")
            require(report.total == allChannels.size) { "عدد السجلات في الترويسة غير مطابق" }
            report
        }

        if (validation.isFailure) {
            AlertDialog.Builder(this).setTitle("الملف غير آمن للحفظ")
                .setMessage("أوقفت الحفظ لأن الملف لم يجتز فحص ما بعد التعديل.\n\n${validation.exceptionOrNull()?.message}\n\nملفك الأصلي لم يتغير.")
                .setPositiveButton("حسنًا", null).show()
            return
        }

        val report = validation.getOrThrow()
        val unknownNote = if (report.unknown > 0) "\n⚠ سجلات غير معروفة: ${report.unknown} — تم الاحتفاظ بها، لكنها تحتاج اختبارًا على موديل الرسيفر." else "\n✓ كل سجلات القنوات معروفة للمحلل."
        val statusText = "✓ صيغة DB15 سليمة\n✓ الحجم الأصلي محفوظ\n✓ إعادة فتح الملف برمجيًا نجحت\n✓ عدد السجلات مطابق: ${report.total}\n✓ تلفزيون: ${report.tv} | راديو: ${report.radio}$unknownNote\n\nالحالة: اجتاز فحوص السلامة البنيوية. لا يمكن ضمان التوافق النهائي مع كل موديلات Sunplus إلا بتجربته على الرسيفر نفسه."

        val nameInput = EditText(this).apply {
            setText("Sunplus_edited_" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date()) + ".bin")
            hint = "اسم الملف"
            setSingleLine(true)
            selectAll()
        }
        val details = TextView(this).apply {
            text = statusText
            textSize = 14f
            setPadding(0, 0, 0, 18)
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
            addView(details)
            addView(TextView(this@MainActivity).apply { text = "اسم الملف قبل الحفظ:"; textSize = 14f })
            addView(nameInput)
        }

        AlertDialog.Builder(this)
            .setTitle("مراجعة الملف قبل الحفظ")
            .setView(layout)
            .setPositiveButton("حفظ الملف") { _, _ ->
                var fileName = nameInput.text.toString().trim()
                    .replace(Regex("[\\/:*?\"<>|]"), "_")
                if (fileName.isBlank()) fileName = "Sunplus_edited_" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date()) + ".bin"
                if (!fileName.contains('.')) fileName += ".bin"
                pendingExportBytes = updated
                saveFileLauncher.launch(fileName)
            }
            .setNegativeButton("مراجعة لاحقًا", null)
            .show()
    }

    private fun saveFile(uri: Uri) {
        val updated = pendingExportBytes ?: return
        try {
            val output = contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("تعذر فتح مكان الحفظ")
            output.use { it.write(updated); it.flush() }
            pendingExportBytes = null
            tvStatus.text = "تم الحفظ — اجتاز الملف فحوص السلامة البنيوية"
            Toast.makeText(this, "تم حفظ ملف القنوات بنجاح", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "فشل الحفظ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showAutoSortDialog() {
        if (allChannels.isEmpty()) {
            Toast.makeText(this, "افتح ملف قنوات أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        val options = arrayOf(
            "أبجدي حسب اسم القناة",
            "حسب القمر ثم اسم القناة",
            "التلفزيون أولاً ثم الراديو",
            "حسب القمر ثم النوع ثم الاسم"
        )
        AlertDialog.Builder(this)
            .setTitle("الترتيب التلقائي")
            .setMessage(if (selectedChannelIds.isEmpty()) "سيتم ترتيب كل القنوات في الملف." else "سيتم ترتيب ${selectedChannelIds.size} قناة محددة فقط، مع إبقاء بقية القنوات في أماكنها.")
            .setItems(options) { _, which ->
                val collator = Collator.getInstance(Locale("ar")).apply {
                    strength = Collator.PRIMARY
                }
                val nameComparator = Comparator<ChannelItem> { a, b ->
                    collator.compare(SunplusCodec.cleanDisplayName(a.name), SunplusCodec.cleanDisplayName(b.name))
                }
                val comparator = when (which) {
                    0 -> nameComparator
                    1 -> compareBy<ChannelItem>({ it.satellite.lowercase(Locale.ROOT) }).thenComparator { a, b -> nameComparator.compare(a, b) }
                    2 -> compareBy<ChannelItem>({ if (it.channelType.equals("TV", true)) 0 else 1 }).thenComparator { a, b -> nameComparator.compare(a, b) }
                    else -> compareBy<ChannelItem>({ it.satellite.lowercase(Locale.ROOT) }, { if (it.channelType.equals("TV", true)) 0 else 1 })
                        .thenComparator { a, b -> nameComparator.compare(a, b) }
                }
                val targets = operationTargets()
                sortOnlyTargets(targets, comparator)
                tvStatus.text = "تم تطبيق الترتيب التلقائي — ${targets.size} قناة"
                Toast.makeText(this, "تم ترتيب ${targets.size} قناة. احفظ الملف لتثبيت الترتيب.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun buildToolsGrid() {
        val grid = findViewById<android.widget.GridLayout>(R.id.toolsGrid)
        // Compact three-column glass tool palette: all editing actions stay visible
        // while using substantially less vertical space than the former tall hub.
        grid.removeAllViews()
        val phoneCompact = resources.configuration.screenWidthDp <= 420
        grid.columnCount = 3
        val tools = listOf(
            Triple("تنظيف الأسماء", "✦", 0),
            Triple("إزالة التطويل", "×", 1),
            Triple("تطويل عربي", "ـ", 2),
            Triple("المكرر", "▦", 3),
            Triple("مطابقة ملفين", "⇄", 4),
            Triple("معاينة الرسيفر", "▣", 5),
            Triple("TV / Radio", "☷", 6),
            Triple("ترتيب الأقمار", "↕", 7),
            Triple("تعريب تلقائي", "ع", 8),
            Triple("ترتيب الاسم", "A↕", 9),
            Triple("إلغاء التحديد", "☆", 10),
            Triple("إدارة الأقمار", "🛰", 11),
            Triple("أداة HD", "HD", 12),
            Triple("نقل أقمار من ملف", "⇢", 13),
            Triple("الترتيب التلقائي", "↻", 14)
        )
        tools.forEach { (title, symbol, action) ->
            val chip = TextView(this).apply {
                text = "$symbol  $title"
                textSize = if (phoneCompact) 10.5f else 12f
                maxLines = 1
                gravity = android.view.Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
                setPadding(dpUi(if (phoneCompact) 3 else 5), 0, dpUi(if (phoneCompact) 3 else 5), 0)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(getColor(R.color.surface_card_alt))
                    cornerRadius = dpUi(9).toFloat()
                    setStroke(dpUi(1), getColor(R.color.stroke_subtle))
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (allChannels.isEmpty()) {
                        Toast.makeText(this@MainActivity, "افتح ملف قنوات أولاً", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    when (action) {
                        0 -> cleanAllNames()
                        1 -> removeAllTatweel()
                        2 -> bulkTatweel()
                        3 -> showDuplicateReport()
                        4 -> compareFileLauncher.launch(arrayOf("*/*"))
                        5 -> showReceiverPreview()
                        6 -> sortByCategory()
                        7 -> sortBySatelliteList()
                        8 -> bulkArabize()
                        9 -> { val targets = operationTargets(); sortOnlyTargets(targets, compareBy { it.name.lowercase(Locale.ROOT) }) }
                        10 -> { selectedChannelIds.clear(); adapter.notifyDataSetChanged(); updateSelectionStatus() }
                        11 -> showSatelliteManager()
                        12 -> showHdTool()
                        13 -> satelliteDonorLauncher.launch(arrayOf("*/*"))
                        14 -> showAutoSortDialog()
                    }
                }
            }
            grid.addView(chip, android.widget.GridLayout.LayoutParams().apply {
                width = 0
                height = dpUi(if (phoneCompact) 30 else 34)
                columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                setMargins(dpUi(1), dpUi(1), dpUi(1), dpUi(1))
            })
        }
    }

    private fun showToolsHub() {
        if (allChannels.isEmpty()) {
            Toast.makeText(this, "افتح ملف قنوات أولاً", Toast.LENGTH_SHORT).show(); return
        }
        // Full toolset restored; kept in a compact scrollable glass-style hub
        // so the channel list keeps the maximum available vertical space.
        val tools = listOf(
            "تنظيف الأسماء والتنسيق" to "✓",
            "إزالة التطويل من الأسماء" to "×",
            "تطويل أسماء القنوات" to "↔",
            "كشف القنوات المكررة" to "▦",
            "مطابقة ملفين" to "⇄",
            "معاينة شاشة الرسيفر" to "▣",
            "ترتيب تلفزيون / راديو" to "☷",
            "ترتيب حسب الأقمار" to "↕",
            "التعريب التلقائي" to "ع",
            "ترتيب حسب اسم القناة" to "A↕",
            "إلغاء كل المحددات" to "☆",
            "إدارة الأقمار وترتيبها" to "🛰",
            "إضافة / إزالة HD" to "HD",
            "نقل أقمار من ملف آخر" to "⇢",
            "الترتيب التلقائي للقنوات" to "↻"
        )
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18, 12, 18, 8) }
        val heading = TextView(this).apply {
            text = "إدارة وتحرير القنوات"; textSize = 19f; setTextColor(0xFF24243A.toInt())
            gravity = android.view.Gravity.RIGHT or android.view.Gravity.CENTER_VERTICAL
            setPadding(8, 12, 8, 16); typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        root.addView(heading)
        val scroll = android.widget.ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tools.forEachIndexed { index, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dpUi(9), dpUi(7), dpUi(9), dpUi(7))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (index % 2 == 0) 0xEAF4FAFF.toInt() else 0xDFFFFFFF.toInt())
                    cornerRadius = dpUi(14).toFloat()
                    setStroke(dpUi(1), 0x5584BFD8.toInt())
                }
                val icon = TextView(this@MainActivity).apply {
                    text = item.second; textSize = 16f; gravity = android.view.Gravity.CENTER
                    setTextColor(0xFF1687A8.toInt())
                    background = android.graphics.drawable.GradientDrawable().apply { setColor(0x3327B9D6.toInt()); cornerRadius = dpUi(11).toFloat() }
                    setPadding(dpUi(6), dpUi(5), dpUi(6), dpUi(5))
                }
                addView(icon, LinearLayout.LayoutParams(42, 42))
                val label = TextView(this@MainActivity).apply {
                    text = item.first; textSize = 14.5f; setTypeface(typeface, android.graphics.Typeface.BOLD); setTextColor(0xFF202B3B.toInt())
                    gravity = android.view.Gravity.RIGHT or android.view.Gravity.CENTER_VERTICAL
                    setPadding(12, 0, 4, 0)
                }
                addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            row.setOnClickListener {
                toolsDialog.dismiss()
                when (index) {
                    0 -> cleanAllNames(); 1 -> removeAllTatweel(); 2 -> bulkTatweel(); 3 -> showDuplicateReport()
                    4 -> compareFileLauncher.launch(arrayOf("*/*")); 5 -> showReceiverPreview()
                    6 -> sortByCategory(); 7 -> sortBySatelliteList(); 8 -> bulkArabize()
                    9 -> { val targets = operationTargets(); sortOnlyTargets(targets, compareBy { it.name.lowercase(Locale.ROOT) }) }
                    10 -> { selectedChannelIds.clear(); adapter.notifyDataSetChanged(); updateSelectionStatus() }
                    11 -> showSatelliteManager(); 12 -> showHdTool(); 13 -> satelliteDonorLauncher.launch(arrayOf("*/*")); 14 -> showAutoSortDialog()
                }
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dpUi(4)
            list.addView(row, lp)
        }
        scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        toolsDialog = AlertDialog.Builder(this).setView(root).setNegativeButton("إغلاق", null).create()
        toolsDialog.show()
    }

    private lateinit var toolsDialog: AlertDialog


    private fun chooseSatellitesFromDonor(uri: Uri) {
        val destination = rawFileBytes
        if (destination == null) { Toast.makeText(this, "افتح ملف القنوات الأساسي أولاً", Toast.LENGTH_LONG).show(); return }
        tvStatus.text = "جارٍ تحليل ملف الأقمار الإضافي…"
        worker.execute {
            try {
                val donor = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذرت قراءة الملف")
                val donorChannels = SunplusCodec.scanChannels(donor)
                val satelliteNames = donorChannels.map { it.satellite }.distinct().filter { it != "قمر غير معروف" }.sorted()
                require(satelliteNames.isNotEmpty()) { "لم يتم العثور على أقمار معروفة" }
                val channelCounts = satelliteNames.associateWith { sat -> donorChannels.count { it.satellite == sat } }
                runOnUiThread {
                    tvStatus.text = "تم تحليل ملف المصدر • ${satelliteNames.size} قمر"
                    val checked = BooleanArray(satelliteNames.size)
                    val preview = TextView(this).apply {
                        text = "حدد الأقمار المطلوب نقلها؛ ستظهر هنا معاينة القنوات وعددها."
                        textSize = 13f; setPadding(dpUi(12),dpUi(10),dpUi(12),dpUi(10)); gravity = android.view.Gravity.RIGHT
                    }
                    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpUi(10),dpUi(6),dpUi(10),dpUi(6)) }
                    val scroll = android.widget.ScrollView(this)
                    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    satelliteNames.forEachIndexed { index, sat ->
                        val cb = android.widget.CheckBox(this).apply {
                            text = "$sat   •   ${channelCounts[sat] ?: 0} قناة"; textSize = 13f;
                            setTextColor(getColor(R.color.text_primary)); isChecked = false
                            setOnCheckedChangeListener { _, value ->
                                checked[index] = value
                                val chosen = satelliteNames.indices.filter { checked[it] }.map { satelliteNames[it] }
                                preview.text = if (chosen.isEmpty()) "لم يتم اختيار أقمار بعد." else
                                    "المحدد: ${chosen.size} قمر • ${chosen.sumOf { channelCounts[it] ?: 0 }} قناة\n\n" +
                                    chosen.joinToString("\n") { "• $it — ${channelCounts[it] ?: 0} قناة" }
                            }
                        }
                        rows.addView(cb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    }
                    scroll.addView(rows); root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpUi(300)))
                    root.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    val dialog = AlertDialog.Builder(this)
                        .setTitle("نقل أقمار من ملف آخر")
                        .setView(root)
                        .setPositiveButton("إضافة إلى الملف المفتوح", null)
                        .setNegativeButton("إلغاء", null).create()
                    dialog.setOnShowListener {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                            val selected = satelliteNames.indices.filter { checked[it] }.map { satelliteNames[it] }.toSet()
                            if (selected.isEmpty()) { Toast.makeText(this, "حدد قمرًا واحدًا على الأقل", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                            dialog.dismiss()
                            tvStatus.text = "جارٍ دمج الأقمار والترددات والقنوات…"
                            worker.execute {
                                try {
                                    val merged = SunplusCodec.mergeSatellites(destination, donor, selected)
                                    val parsed = SunplusCodec.scanChannels(merged)
                                    runOnUiThread {
                                        rawFileBytes = merged
                                        allChannels.clear(); allChannels.addAll(parsed)
                                        parsed.forEach { it.originalSatellite = it.satellite }
                                        rebuildChannelPositions(); selectedChannelIds.clear()
                                        satelliteOptions.clear(); satelliteOptions.add(SunplusCodec.ALL_SATELLITES)
                                        satelliteOptions.addAll(parsed.map { it.satellite }.distinct().sorted())
                                        selectedSatellite = SunplusCodec.ALL_SATELLITES
                                        suppressSatelliteCallback = true; spinnerSatellites.setSelection(0); suppressSatelliteCallback = false
                                        satAdapter.notifyDataSetChanged(); applyFilters()
                                        tvChannelCountBadge.text = "${allChannels.size} قناة"
                                        tvSatCountBadge.text = "${satelliteOptions.size-1} قمر  ⚙"
                                        tvFileSizeBadge.text = "${merged.size/1024} KB"
                                        tvStatus.text = "تم الدمج داخل الملف المفتوح • أضيف ${parsed.size - destination.let { SunplusCodec.scanChannels(it).size } } قناة من ${selected.size} قمر. احفظ الملف لتصدير التغييرات."
                                        AlertDialog.Builder(this).setTitle("اكتمل دمج الأقمار")
                                            .setMessage("تمت إضافة الأقمار والترددات والقنوات إلى الملف المفتوح في الذاكرة.\n\nاحفظ الملف الآن لتثبيت التغييرات في نسخة BIN.")
                                            .setPositiveButton("حفظ الملف") { _, _ -> showPreSaveDialog() }
                                            .setNegativeButton("متابعة التحرير", null).show()
                                    }
                                } catch (e: Exception) {
                                    runOnUiThread { tvStatus.text = "فشل الدمج"; AlertDialog.Builder(this).setTitle("تعذر دمج الأقمار").setMessage(e.message ?: "خطأ غير معروف").setPositiveButton("حسنًا",null).show() }
                                }
                            }
                        }
                    }
                    dialog.show()
                }
            } catch (e: Exception) { runOnUiThread { tvStatus.text = "تعذر تحليل ملف المصدر"; Toast.makeText(this, e.message ?: "فشل قراءة المصدر", Toast.LENGTH_LONG).show() } }
        }
    }

    /** Bulk tools operate on checked channels; with no checked rows they operate on all editable channels. */
    private fun operationTargets(): List<ChannelItem> = allChannels.filter {
        it.editable && (selectedChannelIds.isEmpty() || selectedChannelIds.contains(it.id))
    }

    private fun sortOnlyTargets(targets: List<ChannelItem>, comparator: Comparator<ChannelItem>) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toSet()
        val sorted = targets.sortedWith(comparator)
        var cursor = 0
        for (index in allChannels.indices) {
            if (ids.contains(allChannels[index].id)) allChannels[index] = sorted[cursor++]
        }
        rebuildChannelPositions(); applyFilters(); recyclerChannels.scrollToPosition(0)
    }

    private fun showHdTool() {
        val targets = operationTargets()
        if (targets.isEmpty()) {
            Toast.makeText(this, "لا توجد قنوات قابلة للتعديل", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("أداة HD • ${targets.size} قناة")
            .setItems(arrayOf("إضافة HD إلى أسماء القنوات", "إزالة HD من أسماء القنوات")) { dialog, choice ->
                var changed = 0
                targets.forEach { channel ->
                    val old = channel.name
                    val updated = if (choice == 0) {
                        if (Regex("(?i)(^|\\s)HD($|\\s)").containsMatchIn(old)) old else "$old HD"
                    } else {
                        old.replace(Regex("(?i)\\s*HD\\s*"), " ").trim().replace(Regex("\\s{2,}"), " ")
                    }
                    if (updated != old) { channel.name = updated; changed++ }
                }
                rebuildChannelPositions()
                applyFilters()
                Toast.makeText(this, if (choice == 0) "تمت إضافة HD إلى $changed قناة" else "تمت إزالة HD من $changed قناة", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }


    private fun cleanAllNames() {
        var changed = 0
        operationTargets().forEach { ch ->
            val clean = SunplusCodec.cleanDisplayName(ch.name)
                .replace(Regex("\\s+"), " ")
                .replace(Regex("[|]+"), " ")
                .trim()
            if (clean != ch.name) { ch.name = clean; changed++ }
        }
        applyFilters()
        Toast.makeText(this, "تم تنسيق $changed اسم. راجع ثم احفظ.", Toast.LENGTH_LONG).show()
    }

    private fun removeAllTatweel() {
        var changed = 0
        operationTargets().forEach { ch ->
            val clean = ch.name.replace("ـ", "")
            if (clean != ch.name) { ch.name = clean; changed++ }
        }
        applyFilters()
        Toast.makeText(this, "تمت إزالة التطويل من $changed اسم", Toast.LENGTH_LONG).show()
    }

    private fun bulkTatweel(targetsInput: List<ChannelItem>? = null, onApplied: (() -> Unit)? = null) {
        val purple = android.graphics.Color.rgb(124, 76, 218)
        val pale = android.graphics.Color.rgb(237, 229, 250)
        val ink = android.graphics.Color.rgb(74, 55, 105)
        val arabicChannels = (targetsInput ?: operationTargets()).filter { it.editable && SunplusCodec.hasArabicLetters(it.name) }
        val samples = arabicChannels.take(5)
        val avg = if (arabicChannels.isEmpty()) 0 else arabicChannels.map { it.name.length }.average().toInt()
        val maxLen = arabicChannels.maxOfOrNull { it.name.length } ?: 0
        var mode = 0 // 0 ratio, 1 fixed target length, 2 fixed width
        var amount = 260 // actual high-range insertion density

        fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
        fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        fun card(text: String): TextView = label(text, 13f, purple, true).apply {
            gravity = android.view.Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(pale); cornerRadius = dp(14).toFloat()
            }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(android.graphics.Color.WHITE)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        titleBox.addView(label("التطويل العربي وتوحيد أطوال الأسماء", 18f, ink, true))
        titleBox.addView(label("معاينة فورية قبل التطبيق", 11f, android.graphics.Color.GRAY))
        header.addView(titleBox)
        header.addView(card("✦").apply { textSize = 20f; layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)) })
        root.addView(header)

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(12)) }
        listOf("${arabicChannels.size}\nالقنوات العربية", "$avg\nالمتوسط", "$maxLen\nالحد الأقصى").forEach { value ->
            stats.addView(card(value).apply { textSize = 14f; layoutParams = LinearLayout.LayoutParams(0, dp(62), 1f).apply { marginEnd = dp(5) } })
        }
        root.addView(stats)
        root.addView(label("نمط التطويل", 13f, ink, true).apply { setPadding(0, dp(4), 0, dp(8)) })
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        // Assigned after the preview views are created; listeners call it later.
        var updatePreview: () -> Unit = {}
        val modeButtons = listOf("نسبي (×)", "طول ثابت", "عرض ثابت").map { card(it).apply { layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) } } }
        modeButtons.forEachIndexed { i, v -> modeRow.addView(v); v.setOnClickListener { mode = i; updatePreview() } }
        root.addView(modeRow)
        val removeButton = card("إزالة التطويل").apply { layoutParams = LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(8) } }
        root.addView(removeButton)
        val valueLabel = label("درجة التطويل لكل اسم: 3.8x", 14f, purple, true).apply { gravity = android.view.Gravity.END; setPadding(0, dp(8), 0, dp(4)) }
        root.addView(valueLabel)
        val seek = SeekBar(this).apply { max = 600; progress = amount; progressTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.rgb(18, 139, 126)); thumbTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.rgb(18, 139, 126)) }
        root.addView(seek)
        root.addView(label("الأسماء الأطول من الهدف لا تُقص، والتطويل لا يتجاوز سعة الاسم.", 11f, android.graphics.Color.GRAY).apply { setPadding(0, 0, 0, dp(8)) })
        val previewTitle = label("معاينة مباشرة (عينة)", 14f, ink, true)
        root.addView(previewTitle)
        val preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(5), 0, dp(8)) }
        root.addView(preview)
        val changeSample = card("تغيير العينة").apply { layoutParams = LinearLayout.LayoutParams(-2, dp(38)).apply { bottomMargin = dp(8) } }
        root.addView(changeSample)
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val close = Button(this).apply { text = "إغلاق"; layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f) }
        val apply = Button(this).apply { text = "تطبيق"; layoutParams = LinearLayout.LayoutParams(0, dp(48), 1.5f).apply { marginStart = dp(8) }; backgroundTintList = android.content.res.ColorStateList.valueOf(purple); setTextColor(android.graphics.Color.WHITE) }
        footer.addView(close); footer.addView(apply); root.addView(footer)

        var sampleOffset = 0
        fun transformed(name: String, channel: ChannelItem): String {
            val plain = name.replace("ـ", "")
            val limit = (channel.slotSize - 1).coerceAtLeast(8)
            return when (mode) {
                0 -> SunplusCodec.applyTatweel(plain, 1 + (amount / 5), limit)
                1 -> {
                    val target = 5 + amount
                    var result = plain
                    var n = 1
                    while (result.length < target && n <= 120) {
                        val candidate = SunplusCodec.applyTatweel(plain, n, limit)
                        if (candidate.length <= result.length) break
                        result = candidate; n++
                    }
                    result
                }
                else -> SunplusCodec.applyTatweel(plain, 1 + (amount / 5), limit)
            }
        }
        updatePreview = {
            modeButtons.forEachIndexed { i, v ->
                v.setBackgroundColor(if (i == mode) purple else pale)
                v.setTextColor(if (i == mode) android.graphics.Color.WHITE else purple)
            }
            val ratio = 1.0 + amount / 5.0
            valueLabel.text = when (mode) {
                0 -> "درجة التطويل لكل اسم: ${"%.1f".format(Locale.US, ratio)}x"
                1 -> "الطول المستهدف: ${5 + amount} حرفاً"
                else -> "عرض ثابت: مستوى ${1 + amount / 10}"
            }
            preview.removeAllViews()
            val rows = if (samples.isEmpty()) emptyList() else samples.drop(sampleOffset % samples.size) + samples.take(sampleOffset % samples.size)
            rows.take(5).forEach { ch ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(5), 0, dp(5)) }
                row.addView(label(ch.name, 13f, android.graphics.Color.GRAY).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); gravity = android.view.Gravity.END })
                row.addView(label("  ←  ", 12f, purple, true))
                row.addView(label(transformed(ch.name, ch), 13f, purple, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); gravity = android.view.Gravity.END })
                preview.addView(row)
            }
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) { amount = progress; updatePreview() }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        changeSample.setOnClickListener { sampleOffset++; updatePreview() }
        removeButton.setOnClickListener {
            pushUndoSnapshot()
            var changed = 0
            arabicChannels.forEach { ch -> val v = ch.name.replace("ـ", ""); if (v != ch.name) { ch.name = v; changed++ } }
            applyFilters(); Toast.makeText(this, "تمت إزالة التطويل من $changed اسم", Toast.LENGTH_LONG).show()
        }
        val dialog = AlertDialog.Builder(this).setView(root).create()
        close.setOnClickListener { dialog.dismiss() }
        apply.setOnClickListener {
            var changed = 0
            pushUndoSnapshot()
            arabicChannels.forEach { ch ->
                val result = transformed(ch.name, ch)
                if (result != ch.name) { ch.name = result; changed++ }
            }
            applyFilters(); onApplied?.invoke(); Toast.makeText(this, "تم تطبيق التطويل على $changed اسم. راجع الأسماء قبل الحفظ.", Toast.LENGTH_LONG).show(); dialog.dismiss()
        }
        updatePreview()
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.94).toInt(), (resources.displayMetrics.heightPixels * 0.88).toInt())
    }

    private fun showDuplicateReport() {
        val groups = operationTargets()
            .groupBy { it.name.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim() }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
        val report = if (groups.isEmpty()) "لم يتم العثور على أسماء مكررة." else groups.entries.take(80).joinToString("\n") { (name, items) ->
            "$name  •  ${items.size} مرات  •  أرقام: ${items.joinToString { it.id.toString() }}"
        }
        AlertDialog.Builder(this).setTitle("كشف القنوات المكررة (${groups.size} مجموعة)")
            .setMessage(report + "\n\nالكشف فقط؛ الحذف غير مفعّل لأن حذف السجلات يتطلب إعادة بناء جداول DB15 وفهارسها.")
            .setPositiveButton("حسنًا", null).show()
    }

    private fun showReceiverPreview() {
        val navy = 0xFF10265D.toInt()
        val blue = 0xFF21438F.toInt()
        val selectedColor = 0xFFFFD84D.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(navy)
            setPadding(dpUi(8), dpUi(8), dpUi(8), dpUi(8))
        }
        val header = TextView(this).apply {
            text = "قائمة القنوات"
            textSize = 22f; setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER; setPadding(12, dpUi(12), 12, dpUi(12))
            setBackgroundColor(blue); typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dpUi(58)))

        val satLabel = TextView(this).apply {
            text = "اختيار القمر"; textSize = 13f; setTextColor(0xFFE0E7FF.toInt())
            gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.RIGHT
            setPadding(dpUi(8), dpUi(6), dpUi(8), 0)
        }
        root.addView(satLabel)
        val previewSatOptions = satelliteOptions.toList()
        val satSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, R.layout.spinner_item_dark, previewSatOptions).also {
                it.setDropDownViewResource(R.layout.spinner_dropdown_dark)
            }
            setSelection(previewSatOptions.indexOf(selectedSatellite).coerceAtLeast(0))
        }
        root.addView(satSpinner, LinearLayout.LayoutParams(-1, dpUi(48)))

        val previewFrame = FrameLayout(this).apply { setBackgroundColor(navy) }
        val scroll = android.widget.ScrollView(this)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(rows)
        previewFrame.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        val watermark = TextView(this).apply {
            text = "محمد عشره"
            textSize = 27f
            setTextColor(0x35FFFFFF)
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD_ITALIC)
            gravity = android.view.Gravity.CENTER
            rotation = -18f
            isClickable = false
            isFocusable = false
        }
        previewFrame.addView(watermark, FrameLayout.LayoutParams(-1, -1))
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        var selectedPreviewId: Int? = null
        var previewChannels = emptyList<ChannelItem>()
        var previewShown = 0
        val previewRows = linkedMapOf<Int, View>()
        fun appendPreviewRows() {
            val end = minOf(previewChannels.size, previewShown + 120)
            for (index in previewShown until end) {
                val ch = previewChannels[index]
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(dpUi(12), dpUi(4), dpUi(12), dpUi(4))
                    setBackgroundColor(if (ch.id == selectedPreviewId) selectedColor else if (index % 2 == 0) 0xFF19366F.toInt() else navy)
                    isClickable = true
                    isFocusable = true
                }
                val num = TextView(this).apply {
                    text = String.format(Locale.ROOT, "%04d", index + 1); textSize = 17f
                    setTextColor(if (ch.id == selectedPreviewId) 0xFF17213B.toInt() else 0xFFFFFFFF.toInt())
                    gravity = android.view.Gravity.CENTER
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                row.addView(num, LinearLayout.LayoutParams(dpUi(58), dpUi(42)))
                val icon = TextView(this).apply {
                    text = if (ch.channelType == "RADIO") "♫" else "▣"; textSize = 16f
                    setTextColor(if (ch.id == selectedPreviewId) 0xFF17213B.toInt() else 0xFFFFFFFF.toInt())
                    gravity = android.view.Gravity.CENTER
                }
                row.addView(icon, LinearLayout.LayoutParams(dpUi(36), dpUi(42)))
                val name = TextView(this).apply {
                    text = ch.name; textSize = 18f
                    setTextColor(if (ch.id == selectedPreviewId) 0xFF17213B.toInt() else 0xFFFFFFFF.toInt())
                    gravity = android.view.Gravity.RIGHT or android.view.Gravity.CENTER_VERTICAL
                    textDirection = View.TEXT_DIRECTION_RTL; maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                row.addView(name, LinearLayout.LayoutParams(0, dpUi(42), 1f))
                previewRows[ch.id] = row
                row.setOnClickListener {
                    val old = selectedPreviewId
                    selectedPreviewId = ch.id
                    old?.let { id -> previewRows[id]?.let { oldRow ->
                        val oldIndex = previewChannels.indexOfFirst { it.id == id }
                        oldRow.setBackgroundColor(if (oldIndex % 2 == 0) 0xFF19366F.toInt() else navy)
                        (oldRow as? LinearLayout)?.let { line ->
                            for (i in 0 until line.childCount) (line.getChildAt(i) as? TextView)?.setTextColor(0xFFFFFFFF.toInt())
                        }
                    } }
                    row.setBackgroundColor(selectedColor)
                    for (i in 0 until row.childCount) (row.getChildAt(i) as? TextView)?.setTextColor(0xFF17213B.toInt())
                }
                rows.addView(row, LinearLayout.LayoutParams(-1, dpUi(52)))
            }
            previewShown = end
        }
        fun renderPreview(satellite: String) {
            previewChannels = if (satellite == SunplusCodec.ALL_SATELLITES) allChannels
                else allChannels.filter { it.satellite == satellite }
            selectedPreviewId = previewChannels.firstOrNull()?.id
            previewShown = 0
            previewRows.clear()
            rows.removeAllViews()
            appendPreviewRows()
            scroll.scrollTo(0, 0)
        }
        scroll.setOnScrollChangeListener { v: View, _, y, _, _ ->
            if (previewShown < previewChannels.size && y + v.height >= rows.height - dpUi(260)) appendPreviewRows()
        }
        satSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                renderPreview(previewSatOptions.getOrElse(position) { SunplusCodec.ALL_SATELLITES })
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        renderPreview(satSpinner.selectedItem?.toString() ?: SunplusCodec.ALL_SATELLITES)

        val footer = TextView(this).apply {
            text = "اضغط على أي قناة لتحديدها باللون الأصفر — العلامة المائية للمعاينة فقط"
            textSize = 12f; setTextColor(0xFFFFFFFF.toInt()); gravity = android.view.Gravity.CENTER
            setPadding(8, dpUi(9), 8, dpUi(9)); setBackgroundColor(blue)
        }
        root.addView(footer, LinearLayout.LayoutParams(-1, dpUi(44)))
        val dialog = AlertDialog.Builder(this).setView(root).setPositiveButton("إغلاق", null).create()
        dialog.setOnShowListener {
            val width = (resources.displayMetrics.widthPixels * 0.96f).toInt()
            val height = (resources.displayMetrics.heightPixels * 0.90f).toInt()
            dialog.window?.setLayout(width, height)
        }
        dialog.show()
    }

    private fun sortByCategory() {
        val targets = operationTargets()
        sortOnlyTargets(targets, compareBy<ChannelItem>({ when (it.channelType) { "TV" -> 0; "RADIO" -> 1; else -> 2 } }, { it.name.lowercase(Locale.ROOT) }))
        tvStatus.text = "تم الترتيب حسب التصنيف — ${targets.size} قناة"
    }

    private fun sortBySatelliteList() {
        val targets = operationTargets()
        val order = satelliteOptions.drop(1).withIndex().associate { it.value to it.index }
        sortOnlyTargets(targets, compareBy<ChannelItem>({ order[it.satellite] ?: Int.MAX_VALUE }, { it.name.lowercase(Locale.ROOT) }))
        tvStatus.text = "تم الترتيب حسب قائمة الأقمار — ${targets.size} قناة"
    }

    private fun bulkArabize() {
        var changed = 0
        operationTargets().forEach { ch ->
            val value = SunplusCodec.autoArabize(ch.name)
            if (value != ch.name) { ch.name = value; changed++ }
        }
        applyFilters()
        Toast.makeText(this, "تم تعريب $changed اسم من القاموس المحلي", Toast.LENGTH_LONG).show()
    }

    private fun compareWithFile(uri: Uri) {
        worker.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذر قراءة الملف")
                val other = SunplusCodec.scanChannels(bytes)
                val keys = other.map { normalizeCompareName(it.name) }.filter { it.isNotBlank() }.toSet()
                val currentKeys = allChannels.map { normalizeCompareName(it.name) }.filter { it.isNotBlank() }.toSet()
                val common = currentKeys.intersect(keys).size
                val onlyCurrent = currentKeys - keys
                val onlyOther = keys - currentKeys
                val report = "ملفك الحالي: ${allChannels.size} قناة\nالملف المقارن: ${other.size} قناة\nأسماء متطابقة: $common\nموجودة في الحالي فقط: ${onlyCurrent.size}\nموجودة في الملف الآخر فقط: ${onlyOther.size}\n\nأمثلة من الملف الآخر فقط:\n${onlyOther.take(35).joinToString("\n")}"
                runOnUiThread { AlertDialog.Builder(this).setTitle("نتيجة مطابقة الملفين").setMessage(report).setPositiveButton("حسنًا", null).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذرت المقارنة: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun normalizeCompareName(value: String) = value.lowercase(Locale.ROOT)
        .replace("ـ", "").replace(Regex("[^\\p{L}\\p{N}]"), "").trim()


    private fun dpUi(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun updateSelectionStatus() {
        if (!::tvSelectionStatus.isInitialized) return
        tvSelectionStatus.text = "☑ ${selectedChannelIds.size} قناة محددة   •   اضغط لإجراءات المجموعة"
        val hasSelection = selectedChannelIds.isNotEmpty()
        selectionMoveBar?.visibility = if (hasSelection) View.VISIBLE else View.GONE
        // Reserve bottom space for group controls only while they are actually shown.
        if (::recyclerChannels.isInitialized) {
            recyclerChannels.setPadding(recyclerChannels.paddingLeft, dpUi(38), dpUi(36), dpUi(if (hasSelection) 62 else 8))
        }
    }

    private fun selectAllVisible() {
        val visibleEditable = visibleChannels.filter { it.editable }
        if (visibleEditable.all { selectedChannelIds.contains(it.id) }) visibleEditable.forEach { selectedChannelIds.remove(it.id) }
        else visibleEditable.forEach { selectedChannelIds.add(it.id) }
        adapter.notifyDataSetChanged(); updateSelectionStatus()
    }

    private fun showGroupActions() {
        val selected = allChannels.filter { selectedChannelIds.contains(it.id) && it.editable }
        if (selected.isEmpty()) { Toast.makeText(this, "حدد القنوات أولاً", Toast.LENGTH_SHORT).show(); return }
        val actions = arrayOf("نقل المجموعة إلى رقم محدد", "تنظيف الأسماء", "إزالة التطويل", "تطويل المجموعة", "التعريب التلقائي", "إلغاء التحديد")
        AlertDialog.Builder(this).setTitle("إجراءات ${selected.size} قناة محددة")
            .setItems(actions) { dialog, which ->
                when (which) {
                    0 -> { dialog.dismiss(); showMoveGroupToNumberDialog(selected); return@setItems }
                    1 -> selected.forEach { it.name = SunplusCodec.cleanDisplayName(it.name) }
                    2 -> selected.forEach { it.name = it.name.replace("ـ", "") }
                    3 -> { dialog.dismiss(); bulkTatweel(selected); return@setItems }
                    4 -> selected.forEach { it.name = SunplusCodec.autoArabize(it.name) }
                    5 -> selectedChannelIds.clear()
                }
                adapter.notifyDataSetChanged(); updateSelectionStatus(); applyFilters()
                Toast.makeText(this, "تم تنفيذ الإجراء على المجموعة المحددة", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun showSatelliteManager() {
        if (satelliteOptions.size <= 1) { Toast.makeText(this, "افتح ملف قنوات أولاً", Toast.LENGTH_SHORT).show(); return }
        val names = satelliteOptions.drop(1).toMutableList()
        val purple = 0xFF7048C8.toInt()
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpUi(12), dpUi(8), dpUi(12), dpUi(8)) }
        val hint = TextView(this).apply { text = "كل الأقمار • اختر القمر أو غيّر ترتيبه من الأسهم"; textSize = 12f; setPadding(0, 0, 0, dpUi(8)) }
        panel.addView(hint)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = android.widget.ScrollView(this).apply { addView(list) }
        panel.addView(scroll, LinearLayout.LayoutParams(-1, dpUi(420)))
        fun render() {
            list.removeAllViews()
            names.forEachIndexed { index, name ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(dpUi(8), dpUi(6), dpUi(8), dpUi(6))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(if (name == selectedSatellite) 0xFFEDE5FA.toInt() else android.graphics.Color.WHITE)
                        cornerRadius = dpUi(12).toFloat(); setStroke(dpUi(1), 0xFFE6E1EF.toInt())
                    }
                }
                val info = TextView(this).apply {
                    text = "$name\n${allChannels.count { it.satellite == name }} قناة"
                    textSize = 13f; setTextColor(0xFF29243A.toInt()); gravity = android.view.Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, dpUi(52), 1f)
                    setOnClickListener { selectedSatellite = name; spinnerSatellites.setSelection(satelliteOptions.indexOf(name).coerceAtLeast(0)); applyFilters(); render() }
                }
                fun small(text: String, action: () -> Unit) = Button(this).apply {
                    this.text = text; textSize = 11f; isAllCaps = false
                    layoutParams = LinearLayout.LayoutParams(dpUi(42), dpUi(42)).apply { marginStart = dpUi(3) }
                    setOnClickListener { action() }
                }
                row.addView(info)
                row.addView(small("↑") { if (index > 0) { Collections.swap(names, index, index - 1); render() } })
                row.addView(small("↓") { if (index < names.lastIndex) { Collections.swap(names, index, index + 1); render() } })
                row.addView(small("✎") {
                    val input = EditText(this@MainActivity).apply { setText(name); textDirection = View.TEXT_DIRECTION_RTL; selectAll() }
                    AlertDialog.Builder(this@MainActivity).setTitle("تعديل اسم القمر").setView(input)
                        .setPositiveButton("حفظ") { _, _ ->
                            val value = SunplusCodec.cleanDisplayName(input.text.toString())
                            if (value.isNotBlank() && value != name) {
                                pushUndoSnapshot()
                                allChannels.filter { it.satellite == name }.forEach { it.satellite = value }
                                names[index] = value
                                if (selectedSatellite == name) selectedSatellite = value
                                render()
                            }
                        }.setNegativeButton("إلغاء", null).show()
                })
                list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpUi(6) })
            }
        }
        render()
        AlertDialog.Builder(this).setTitle("إدارة الأقمار").setView(panel)
            .setPositiveButton("حفظ الترتيب") { _, _ ->
                satelliteOptions.clear(); satelliteOptions.add(SunplusCodec.ALL_SATELLITES); satelliteOptions.addAll(names)
                satAdapter.notifyDataSetChanged()
                val selectedIndex = satelliteOptions.indexOf(selectedSatellite).coerceAtLeast(0)
                spinnerSatellites.setSelection(selectedIndex)
                applyFilters(); Toast.makeText(this, "تم حفظ ترتيب الأقمار", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun pushUndoSnapshot() {
        if (allChannels.isEmpty()) return
        undoStack.addLast(EditSnapshot(allChannels.associate { it.id to it.name }, allChannels.associate { it.id to it.satellite }))
        while (undoStack.size > 30) undoStack.removeFirst()
    }

    private fun undoLastEdit() {
        val snapshot = undoStack.removeLastOrNull()
        if (snapshot == null) { Toast.makeText(this, "مفيش تعديل سابق للتراجع", Toast.LENGTH_SHORT).show(); return }
        allChannels.forEach { ch ->
            snapshot.names[ch.id]?.let { ch.name = it }
            snapshot.satellites[ch.id]?.let { ch.satellite = it }
        }
        applyFilters()
        Toast.makeText(this, "تم التراجع خطوة واحدة", Toast.LENGTH_SHORT).show()
    }

    // RecyclerView virtualizes rows inside its own independent viewport.

    private fun toggleToolsPanel() {
        val panel = findViewById<View>(R.id.toolsPanel)
        val button = findViewById<View>(R.id.btnToolsHub)
        val opening = panel.visibility != View.VISIBLE
        if (opening) {
            panel.visibility = View.VISIBLE
            panel.alpha = 0f
            panel.translationY = -dpUi(8).toFloat()
            panel.animate().alpha(1f).translationY(0f).setDuration(180).start()
        } else {
            panel.animate().alpha(0f).translationY(-dpUi(8).toFloat()).setDuration(140)
                .withEndAction { panel.visibility = View.GONE; panel.alpha = 1f; panel.translationY = 0f }.start()
        }
        if (button is TextView) button.text = if (opening) "✕ إغلاق الأدوات" else "☰ أدوات التحرير"
    }

    private fun rebuildChannelPositions() {
        globalOrder.clear()
        satelliteOrder.clear()
        val perSatellite = HashMap<String, Int>()
        allChannels.forEachIndexed { index, channel ->
            globalOrder[channel.id] = index + 1
            val next = (perSatellite[channel.satellite] ?: 0) + 1
            perSatellite[channel.satellite] = next
            satelliteOrder[channel.id] = next
        }
    }

    private fun applyFilters() {
        // Filter the full channel dataset off the UI thread. Filtering
        // is done off the UI thread so TV/Radio and satellite changes stay snappy.
        // Snapshot inputs on the UI thread; discard obsolete filter requests.
        val generation = filterGeneration.incrementAndGet()
        val source = allChannels.toList()
        val query = etSearch.text?.toString().orEmpty().trim()
        val satellite = selectedSatellite
        val kind = channelKindFilter
        val arabicOnly = arabicOnlyMode

        filterWorker.execute {
            try {
                val result = ArrayList<ChannelItem>(source.size)
                for ((index, channel) in source.withIndex()) {
                    if ((index and 63) == 0 && generation != filterGeneration.get()) return@execute
                    if (satellite != SunplusCodec.ALL_SATELLITES && channel.satellite != satellite) continue
                    if (kind != "ALL" && channel.channelType != kind) continue
                    if (arabicOnly && !SunplusCodec.hasArabicLetters(channel.name)) continue
                    if (query.isNotEmpty() &&
                        !channel.name.contains(query, ignoreCase = true) &&
                        !channel.satellite.contains(query, ignoreCase = true)) continue
                    result.add(channel)
                }
                runOnUiThread {
                    if (generation != filterGeneration.get() || isFinishing || isDestroyed) return@runOnUiThread
                    visibleChannels.clear()
                    visibleChannels.addAll(result)
                    tvStats.text = "المعروض: ${visibleChannels.size} / الإجمالي: ${allChannels.size}"
                    adapter.resetDisplayedWindow()
                    recyclerChannels.scrollToPosition(0)
                    findViewById<FastScrollerView>(R.id.fastScroller).refresh()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (generation != filterGeneration.get() || isFinishing || isDestroyed) return@runOnUiThread
                    tvStats.text = "تعذر تحديث القائمة: ${error.message ?: error.javaClass.simpleName}"
                    android.util.Log.e("ESHRA_SAT", "applyFilters failed", error)
                }
            }
        }
    }

    private fun moveChannel(from: Int, to: Int) {
        if (from < 0 || to < 0 || from >= visibleChannels.size || to >= visibleChannels.size) return
        val itemFrom = visibleChannels[from]
        val itemTo = visibleChannels[to]
        val idxFrom = allChannels.indexOf(itemFrom)
        val idxTo = allChannels.indexOf(itemTo)
        if (idxFrom != -1 && idxTo != -1) Collections.swap(allChannels, idxFrom, idxTo)
        rebuildChannelPositions()
        Collections.swap(visibleChannels, from, to)
        adapter.notifyItemMoved(from, to)
        adapter.notifyItemChanged(from)
        adapter.notifyItemChanged(to)
    }

    private fun showTatweelDialog(input: EditText, item: ChannelItem) {
        val levels = arrayOf("خفيف جداً", "خفيف", "متوسط", "قوي", "قوي جداً")
        val repeats = intArrayOf(1, 2, 3, 4, 5)
        AlertDialog.Builder(this)
            .setTitle("استوديو تطويل الخط")
            .setItems(levels) { _, which ->
                val maxBytes = if (item.encodingType == "UTF-16") item.slotSize else maxOf(item.slotSize * 2, 48)
                val result = SunplusCodec.applyTatweel(input.text.toString(), repeats[which], maxBytes)
                input.setText(result)
                input.setSelection(input.text.length)
                Toast.makeText(this, "تم تطبيق مستوى ${which + 1} مع مراعاة مساحة الاسم", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("إزالة التطويل") { _, _ ->
                val plain = input.text.toString().replace("ـ", "")
                input.setText(plain)
            }
            .setNegativeButton("إلغاء", null).show()
    }

    private fun shiftSelectedGroup(direction: Int) {
        val selectedIds = selectedChannelIds.filter { id -> allChannels.any { it.id == id && it.editable } }.toSet()
        if (selectedIds.isEmpty()) { Toast.makeText(this, "حدد مجموعة قنوات أولاً", Toast.LENGTH_SHORT).show(); return }
        if (direction != -1 && direction != 1) return
        pushUndoSnapshot()
        if (direction < 0) {
            for (i in 1 until allChannels.size) {
                if (selectedIds.contains(allChannels[i].id) && !selectedIds.contains(allChannels[i - 1].id)) Collections.swap(allChannels, i, i - 1)
            }
        } else {
            for (i in allChannels.lastIndex - 1 downTo 0) {
                if (selectedIds.contains(allChannels[i].id) && !selectedIds.contains(allChannels[i + 1].id)) Collections.swap(allChannels, i, i + 1)
            }
        }
        rebuildChannelPositions()
        applyFilters()
        Toast.makeText(this, if (direction < 0) "تم تحريك المجموعة خطوة لأعلى" else "تم تحريك المجموعة خطوة لأسفل", Toast.LENGTH_SHORT).show()
    }

    private fun showMoveGroupToNumberDialog(selected: List<ChannelItem>) {
        val chosen = selected.filter { it.editable }.distinctBy { it.id }
        if (chosen.isEmpty()) return
        val currentFirst = allChannels.indexOf(chosen.minByOrNull { allChannels.indexOf(it) })
        val field = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "موضع بداية المجموعة (1-${allChannels.size})"
            setText((currentFirst + 1).coerceAtLeast(1).toString())
            selectAll()
        }
        AlertDialog.Builder(this).setTitle("نقل ${chosen.size} قناة معاً")
            .setMessage("سيتم الحفاظ على ترتيب القنوات المحددة ونقلها كمجموعة إلى الموضع الذي تختاره.")
            .setView(field)
            .setPositiveButton("نقل المجموعة") { _, _ ->
                val target = field.text.toString().toIntOrNull()
                if (target == null || target !in 1..allChannels.size) {
                    Toast.makeText(this, "اكتب رقماً من 1 إلى ${allChannels.size}", Toast.LENGTH_SHORT).show()
                } else {
                    pushUndoSnapshot()
                    val selectedIds = chosen.map { it.id }.toSet()
                    val orderedGroup = allChannels.filter { selectedIds.contains(it.id) }
                    val targetIndex = (target - 1).coerceIn(0, allChannels.size)
                    allChannels.removeAll { selectedIds.contains(it.id) }
                    val insertAt = targetIndex.coerceIn(0, allChannels.size)
                    allChannels.addAll(insertAt, orderedGroup)
                    selectedChannelIds.clear()
                    rebuildChannelPositions()
                    applyFilters()
                    Toast.makeText(this, "تم نقل ${orderedGroup.size} قناة كمجموعة", Toast.LENGTH_LONG).show()
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun showMoveToNumberDialog(item: ChannelItem) {
        if (allChannels.isEmpty()) return
        val current = allChannels.indexOf(item)
        val field = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "رقم القناة من 1 إلى ${allChannels.size}"
            setText((current + 1).coerceAtLeast(1).toString())
            selectAll()
        }
        AlertDialog.Builder(this).setTitle("نقل القناة إلى رقم")
            .setMessage("سيتم ترتيب القنوات داخل القائمة الكاملة، وليس داخل نتائج البحث فقط.")
            .setView(field)
            .setPositiveButton("نقل") { _, _ ->
                val target = field.text.toString().toIntOrNull()
                if (target == null || target !in 1..allChannels.size) {
                    Toast.makeText(this, "اكتب رقماً من 1 إلى ${allChannels.size}", Toast.LENGTH_SHORT).show()
                } else {
                    val from = allChannels.indexOf(item)
                    if (from >= 0) {
                        val moved = allChannels.removeAt(from)
                        allChannels.add((target - 1).coerceIn(0, allChannels.size), moved)
                        applyFilters()
                        Toast.makeText(this, "تم نقل القناة إلى رقم $target", Toast.LENGTH_SHORT).show()
                    }
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun showEditDialog(item: ChannelItem, position: Int) {
        val dark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val bg = if (dark) android.graphics.Color.rgb(20, 31, 45) else android.graphics.Color.rgb(244, 249, 253)
        val card = if (dark) android.graphics.Color.rgb(32, 48, 65) else android.graphics.Color.WHITE
        val accent = if (dark) android.graphics.Color.rgb(76, 190, 220) else android.graphics.Color.rgb(30, 145, 190)
        val primary = if (dark) android.graphics.Color.WHITE else android.graphics.Color.rgb(28, 49, 67)
        val secondary = if (dark) android.graphics.Color.rgb(180, 201, 218) else android.graphics.Color.rgb(90, 113, 132)
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun glass(color: Int, radius: Int = 18) = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(color, if (dark) android.graphics.Color.rgb(26, 42, 58) else android.graphics.Color.rgb(235, 245, 251))
        ).apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), if (dark) android.graphics.Color.rgb(62, 91, 115) else android.graphics.Color.rgb(205, 225, 238)) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(bg)
        }
        val subtitle = TextView(this).apply {
            text = "${item.satellite}  •  ${item.slotSize}B  •  ${ArabicShaper.toHexPreview(item.originalBytes)}"
            textSize = 12f; setTextColor(secondary); gravity = android.view.Gravity.CENTER
            setPadding(0, dp(2), 0, dp(12))
        }
        val input = EditText(this).apply {
            setText(ArabicShaper.normalizeAndFixOrder(item.name)); hint = "اكتب اسم القناة"
            textDirection = View.TEXT_DIRECTION_RTL; gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.END
            textSize = 18f; setTextColor(primary); setHintTextColor(secondary)
            setPadding(dp(14), dp(13), dp(14), dp(13)); background = glass(card, 14)
        }
        root.addView(subtitle)
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        val section = TextView(this).apply {
            text = "أدوات القناة"; textSize = 14f; setTextColor(accent)
            setPadding(dp(4), dp(3), dp(4), dp(9))
        }
        root.addView(section)
        fun actionCard(title: String, description: String, icon: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12)); background = glass(card, 16)
                isClickable = true; isFocusable = true; setOnClickListener { onClick() }
            }
            val iconBox = TextView(this).apply {
                text = icon; textSize = 20f; gravity = android.view.Gravity.CENTER
                setTextColor(accent); background = glass(if (dark) android.graphics.Color.rgb(39, 66, 87) else android.graphics.Color.rgb(225, 242, 250), 12)
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
            }
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            labels.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(primary) })
            labels.addView(TextView(this).apply { text = description; textSize = 11f; setTextColor(secondary); setPadding(0, dp(3), 0, 0) })
            row.addView(iconBox); row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            root.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
        actionCard("تعريب الاسم", "تحويل اسم القناة إلى صيغة عربية", "ع") {
            input.setText(SunplusCodec.autoArabize(input.text.toString())); input.setSelection(input.text.length)
        }
        actionCard("استوديو تطويل الاسم", "ضبط طول الاسم بما يناسب مساحة القناة", "ـ") {
            showTatweelDialog(input, item)
        }
        actionCard("نقل القناة إلى رقم محدد", "تغيير مكان القناة في ترتيب القائمة", "↕") {
            showMoveToNumberDialog(item)
        }

        val dialog = AlertDialog.Builder(this).setTitle("تعديل القناة").setView(root)
            .setPositiveButton("حفظ", null).setNegativeButton("إلغاء", null).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(glass(bg, 24))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
                setTextColor(accent)
                setOnClickListener {
                    val newName = SunplusCodec.cleanDisplayName(input.text.toString())
                    if (newName.isNotEmpty()) {
                        pushUndoSnapshot(); item.name = newName; adapter.notifyItemChanged(position)
                        dialog.dismiss()
                    } else input.error = "اسم القناة لا يمكن أن يكون فارغاً"
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(secondary)
        }
        dialog.show()
    }


    override fun onResume() {
        super.onResume()
        GlobalAppLock.attach(this)
    }
}
