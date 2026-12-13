package com.musemulti.app

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class QuotaInfo(
    var freeUsedPct: Int = 0,
    var freeResetText: String = "Belum dicek",
    var extraUsedPct: Int = 0,
    var extraRemainText: String = "-",
    var updatedAt: String = "Belum dicek"
)

class MainActivity : AppCompatActivity() {

    private lateinit var accountManager: AccountManager
    private var accounts = mutableListOf<MuseAccount>()
    private var activeAccount: MuseAccount? = null
    private var selectedFilter = "semua"

    private lateinit var homeView: ScrollView
    private lateinit var monitorView: ScrollView
    private lateinit var webContainer: LinearLayout
    private lateinit var webView: WebView
    private lateinit var webTitleText: TextView
    private lateinit var vpnStatusText: TextView
    private lateinit var accountCountSubtitle: TextView
    private lateinit var filterBar: LinearLayout
    private lateinit var carouselContainer: LinearLayout
    private lateinit var gridTitleText: TextView
    private lateinit var accountGrid: GridLayout
    private lateinit var monitorSummaryText: TextView
    private lateinit var monitorListContainer: LinearLayout

    private val museUrl = "https://muse.ai/"
    private val cardGradients = listOf(
        intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#4F46E5")),
        intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#06B6D4")),
        intArrayOf(Color.parseColor("#DB2777"), Color.parseColor("#9333EA")),
        intArrayOf(Color.parseColor("#059669"), Color.parseColor("#0D9488")),
        intArrayOf(Color.parseColor("#EA580C"), Color.parseColor("#E11D48"))
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        accountManager = AccountManager(this)
        accounts = accountManager.loadAccounts()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F7FB"))
        }

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        homeView = buildHomeView()
        monitorView = buildMonitorView()
        webContainer = buildWebContainer()

        contentFrame.addView(homeView)
        contentFrame.addView(monitorView)
        contentFrame.addView(webContainer)

        root.addView(contentFrame)
        root.addView(buildBottomNav())

        setContentView(root)
        showTab("home")
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(colorHex: String, radiusDp: Int = 16, strokeColorHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColorHex != null) {
                setStroke(dp(1), Color.parseColor(strokeColorHex))
            }
        }
    }

    private fun gradientBg(colors: IntArray, radiusDp: Int = 22): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun isVpnActive(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun getQuota(accountId: String): QuotaInfo {
        val prefs = getSharedPreferences("muse_multi_quota_v2", Context.MODE_PRIVATE)
        val raw = prefs.getString("q_$accountId", null) ?: return QuotaInfo()
        return try {
            val obj = JSONObject(raw)
            QuotaInfo(
                freeUsedPct = obj.optInt("freeUsedPct", 0).coerceIn(0, 100),
                freeResetText = obj.optString("freeResetText", "Belum dicek"),
                extraUsedPct = obj.optInt("extraUsedPct", 0).coerceIn(0, 100),
                extraRemainText = obj.optString("extraRemainText", "-"),
                updatedAt = obj.optString("updatedAt", "Belum dicek")
            )
        } catch (_: Exception) {
            QuotaInfo()
        }
    }

    private fun saveQuota(accountId: String, info: QuotaInfo) {
        val prefs = getSharedPreferences("muse_multi_quota_v2", Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("freeUsedPct", info.freeUsedPct.coerceIn(0, 100))
            put("freeResetText", info.freeResetText)
            put("extraUsedPct", info.extraUsedPct.coerceIn(0, 100))
            put("extraRemainText", info.extraRemainText)
            put("updatedAt", info.updatedAt)
        }
        prefs.edit().putString("q_$accountId", obj.toString()).apply()
    }

    private fun nowLabel(): String {
        return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date())
    }

    private fun buildProgressBar(pct: Int, fillHex: String = "#2563EB"): LinearLayout {
        val safePct = pct.coerceIn(0, 100).toFloat()
        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 100f
            background = roundedBg("#E5E7EB", 8)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8)
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(10)
            }
        }
        if (safePct > 0f) {
            val fill = View(this).apply {
                background = roundedBg(fillHex, 8)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, safePct)
            }
            track.addView(fill)
        }
        return track
    }

    private fun buildHomeView(): ScrollView {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(this).apply {
            text = "Muse Multi"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        }
        accountCountSubtitle = TextView(this).apply {
            text = "Online • ${accounts.size} akun"
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
        }
        titleCol.addView(title)
        titleCol.addView(accountCountSubtitle)

        val addBtn = TextView(this).apply {
            text = "+"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#111827"))
            background = roundedBg("#FFFFFF", 20, "#E5E7EB")
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { promptAddAccount() }
        }
        header.addView(titleCol)
        header.addView(addBtn)
        container.addView(header)

        val vpnCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(14), dp(4), dp(10))
        }
        vpnStatusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#374151"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val vpnBtn = Button(this).apply {
            text = "Sambungkan"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = roundedBg("#2563EB", 20)
            setPadding(dp(18), dp(6), dp(18), dp(6))
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Buka aplikasi VPN di HP kamu", Toast.LENGTH_SHORT).show()
                }
            }
        }
        vpnCard.addView(vpnStatusText)
        vpnCard.addView(vpnBtn)
        container.addView(vpnCard)

        filterBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(14))
        }
        container.addView(filterBar)

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        carouselContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
        }
        hScroll.addView(carouselContainer)
        container.addView(hScroll)

        gridTitleText = TextView(this).apply {
            text = "SEMUA KARTU (${accounts.size})"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(dp(4), dp(16), 0, dp(10))
        }
        container.addView(gridTitleText)

        accountGrid = GridLayout(this).apply {
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(accountGrid)

        scroll.addView(container)
        return scroll
    }

    private fun buildMonitorView(): ScrollView {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }

        container.addView(TextView(this).apply {
            text = "Monitor"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        })
        container.addView(TextView(this).apply {
            text = "PENGGUNAAN & KUOTA SEMUA AKUN"
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(0, dp(2), 0, 0)
        })

        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(intArrayOf(Color.parseColor("#1E1B4B"), Color.parseColor("#2563EB")), 18)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
                bottomMargin = dp(16)
            }
        }
        summaryCard.addView(TextView(this).apply {
            text = "SYNC OTOMATIS AKTIF"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BFDBFE"))
        })
        monitorSummaryText = TextView(this).apply {
            text = "Cukup buka akun lalu masuk ke menu Penggunaan — angka token langsung tersimpan otomatis."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, dp(4), 0, 0)
        }
        summaryCard.addView(monitorSummaryText)
        container.addView(summaryCard)

        monitorListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(monitorListContainer)

        scroll.addView(container)
        return scroll
    }

    inner class GalleryBridge {
        @JavascriptInterface
        fun saveBase64(dataUrl: String, fallbackMime: String) {
            runOnUiThread { saveDataUrlToGallery(dataUrl, fallbackMime) }
        }

        @JavascriptInterface
        fun onError(msg: String) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "Gagal mengambil file: $msg", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun saveQuotaFromWeb(
            freePct: Int,
            freeReset: String,
            extraPct: Int,
            extraRemain: String,
            found: Boolean,
            isAuto: Boolean
        ) {
            runOnUiThread {
                val acc = activeAccount ?: return@runOnUiThread
                if (!found) {
                    if (!isAuto) {
                        Toast.makeText(
                            this@MainActivity,
                            "Buka halaman 'Penggunaan' di Muse dulu, lalu coba lagi",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return@runOnUiThread
                }
                val prev = getQuota(acc.id)
                val updated = QuotaInfo(
                    freeUsedPct = freePct.coerceIn(0, 100),
                    freeResetText = freeReset.ifBlank { "Batas mingguan" },
                    extraUsedPct = extraPct.coerceIn(0, 100),
                    extraRemainText = extraRemain.ifBlank { "-" },
                    updatedAt = nowLabel()
                )
                val changed = prev.freeUsedPct != updated.freeUsedPct ||
                    prev.extraUsedPct != updated.extraUsedPct ||
                    prev.extraRemainText != updated.extraRemainText ||
                    prev.freeResetText != updated.freeResetText ||
                    prev.updatedAt == "Belum dicek"

                saveQuota(acc.id, updated)
                if (!isAuto || changed) {
                    Toast.makeText(
                        this@MainActivity,
                        "Token tersimpan! Gratis: ${updated.freeUsedPct}% | Tambahan: ${updated.extraUsedPct}%",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun readQuotaFromCurrentPage(isAuto: Boolean = false) {
        val autoFlag = if (isAuto) "true" else "false"
        val js = """
            (function() {
                var txt = (document.body && document.body.innerText) ? document.body.innerText : '';
                var freeMatch = txt.match(/(?:Paket gratis|Free plan)[\s\S]{0,160}?(\d{1,3})\s*%/i);
                var resetMatch = txt.match(/(Batas mingguan[^\n]+|Weekly limit[^\n]+)/i);
                var extraMatch = txt.match(/(?:Token tambahan|Extra tokens?)[\s\S]{0,160}?(\d{1,3})\s*%/i);
                var remainMatch = txt.match(/(?:Token tambahan|Extra tokens?)[\s\S]{0,200}?\(([^)]+)\)/i);
                var found = !!(freeMatch || extraMatch);
                var freePct = freeMatch ? parseInt(freeMatch[1], 10) : 0;
                var freeReset = resetMatch ? resetMatch[1].trim() : '';
                var extraPct = extraMatch ? parseInt(extraMatch[1], 10) : 0;
                var extraRemain = remainMatch ? remainMatch[1].trim() : '';
                AndroidGallery.saveQuotaFromWeb(freePct, freeReset, extraPct, extraRemain, found, $autoFlag);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectAutoQuotaWatcher() {
        val js = """
            (function() {
                if (window.__museAutoQuotaStarted) return;
                window.__museAutoQuotaStarted = true;
                var lastKey = '';
                function scanQuota() {
                    var txt = (document.body && document.body.innerText) ? document.body.innerText : '';
                    var freeMatch = txt.match(/(?:Paket gratis|Free plan)[\s\S]{0,160}?(\d{1,3})\s*%/i);
                    var resetMatch = txt.match(/(Batas mingguan[^\n]+|Weekly limit[^\n]+)/i);
                    var extraMatch = txt.match(/(?:Token tambahan|Extra tokens?)[\s\S]{0,160}?(\d{1,3})\s*%/i);
                    var remainMatch = txt.match(/(?:Token tambahan|Extra tokens?)[\s\S]{0,200}?\(([^)]+)\)/i);
                    if (freeMatch || extraMatch) {
                        var freePct = freeMatch ? parseInt(freeMatch[1], 10) : 0;
                        var freeReset = resetMatch ? resetMatch[1].trim() : '';
                        var extraPct = extraMatch ? parseInt(extraMatch[1], 10) : 0;
                        var extraRemain = remainMatch ? remainMatch[1].trim() : '';
                        var key = freePct + '|' + freeReset + '|' + extraPct + '|' + extraRemain;
                        if (key !== lastKey) {
                            lastKey = key;
                            AndroidGallery.saveQuotaFromWeb(freePct, freeReset, extraPct, extraRemain, true, true);
                        }
                    }
                }
                scanQuota();
                setInterval(scanQuota, 2500);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun saveBytesToGallery(bytes: ByteArray, rawMime: String?, suggestedName: String? = null) {
        try {
            val mime = when {
                !rawMime.isNullOrBlank() && rawMime != "application/octet-stream" -> rawMime
                suggestedName?.endsWith(".mp4", true) == true -> "video/mp4"
                suggestedName?.endsWith(".webm", true) == true -> "video/webm"
                suggestedName?.endsWith(".png", true) == true -> "image/png"
                suggestedName?.endsWith(".webp", true) == true -> "image/webp"
                else -> "image/jpeg"
            }
            val isVideo = mime.startsWith("video/")
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                mime.contains("mp4") -> "mp4"
                mime.contains("webm") -> "webm"
                isVideo -> "mp4"
                else -> "jpg"
            }
            val fileName = "Muse_${System.currentTimeMillis()}.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val relPath = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/MuseMulti"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/MuseMulti"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                }
                val uri = contentResolver.insert(collection, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    runOnUiThread {
                        Toast.makeText(this, "Tersimpan ke Galeri: $fileName", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, "Gagal membuat file di Galeri", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                val dirType = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                val dir = File(Environment.getExternalStoragePublicDirectory(dirType), "MuseMulti")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { it.write(bytes) }
                MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), arrayOf(mime), null)
                runOnUiThread {
                    Toast.makeText(this, "Tersimpan ke Galeri: $fileName", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            runOnUiThread {
                Toast.makeText(this, "Gagal menyimpan: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveDataUrlToGallery(dataUrl: String, fallbackMime: String) {
        try {
            val parts = dataUrl.split(",", limit = 2)
            if (parts.size < 2) return
            val header = parts[0]
            val mime = Regex("data:([^;]+);").find(header)?.groupValues?.get(1) ?: fallbackMime
            val bytes = Base64.decode(parts[1], Base64.DEFAULT)
            saveBytesToGallery(bytes, mime)
        } catch (_: Exception) {
            Toast.makeText(this, "Gagal membaca data gambar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun downloadUrlToGallery(url: String, userAgent: String, contentDisposition: String?, mimetype: String?) {
        Toast.makeText(this, "Mengunduh ke Galeri...", Toast.LENGTH_SHORT).show()
        val cookies = CookieManager.getInstance().getCookie(url)
        val guessedName = URLUtil.guessFileName(url, contentDisposition, mimetype)
        Thread {
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", userAgent)
                    if (!cookies.isNullOrEmpty()) setRequestProperty("Cookie", cookies)
                }
                conn.connect()
                val actualMime = conn.contentType ?: mimetype
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                saveBytesToGallery(bytes, actualMime, guessedName)
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Gagal mengunduh: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebContainer(): LinearLayout {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#1E1B4B"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        val backHomeBtn = Button(this).apply {
            text = "← Akun"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = roundedBg("#4338CA", 10)
            setOnClickListener {
                activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
                showTab("home")
            }
        }

        webTitleText = TextView(this).apply {
            text = "Muse AI"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(10), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val syncTokenBtn = Button(this).apply {
            text = "🔄 Baca Token"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = roundedBg("#059669", 10)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(6) }
            setOnClickListener { readQuotaFromCurrentPage(false) }
        }

        val reloadBtn = Button(this).apply {
            text = "↻"
            setTextColor(Color.WHITE)
            background = roundedBg("#4338CA", 10)
            setOnClickListener { webView.reload() }
        }

        topBar.addView(backHomeBtn)
        topBar.addView(webTitleText)
        topBar.addView(syncTokenBtn)
        topBar.addView(reloadBtn)
        wrap.addView(topBar)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = settings.userAgentString.replace("; wv", "")

            addJavascriptInterface(GalleryBridge(), "AndroidGallery")

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    return false
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
                    injectAutoQuotaWatcher()
                }
            }

            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                when {
                    url.startsWith("data:") -> {
                        saveDataUrlToGallery(url, mimetype ?: "image/png")
                    }
                    url.startsWith("blob:") -> {
                        val safeMime = mimetype ?: "image/png"
                        val js = """
                            (function() {
                                fetch('$url')
                                    .then(r => r.blob())
                                    .then(blob => {
                                        var reader = new FileReader();
                                        reader.onloadend = function() {
                                            AndroidGallery.saveBase64(reader.result, '$safeMime');
                                        };
                                        reader.readAsDataURL(blob);
                                    })
                                    .catch(err => AndroidGallery.onError(err.toString()));
                            })();
                        """.trimIndent()
                        evaluateJavascript(js, null)
                        Toast.makeText(this@MainActivity, "Menyimpan ke Galeri...", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        downloadUrlToGallery(url, userAgent, contentDisposition, mimetype)
                    }
                }
            }
        }
        wrap.addView(webView)
        return wrap
    }

    private fun buildBottomNav(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = 8f
        }

        fun navBtn(label: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                isAllCaps = false
                setTextColor(Color.parseColor("#374151"))
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onClick() }
            }
        }

        bar.addView(navBtn("🏠 Akun") {
            activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
            showTab("home")
        })
        bar.addView(TextView(this).apply {
            text = "+"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBg("#2563EB", 24)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener { promptAddAccount() }
        })
        bar.addView(navBtn("📊 Monitor") {
            activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
            showTab("monitor")
        })
        return bar
    }

    private fun showTab(tab: String) {
        homeView.visibility = if (tab == "home") View.VISIBLE else View.GONE
        monitorView.visibility = if (tab == "monitor") View.VISIBLE else View.GONE
        webContainer.visibility = if (tab == "web") View.VISIBLE else View.GONE

        if (tab == "home") refreshHomeList()
        if (tab == "monitor") refreshMonitorList()
    }

    private fun refreshHomeList() {
        accountCountSubtitle.text = "Online • ${accounts.size} akun"
        vpnStatusText.text = if (isVpnActive()) "● VPN: Terhubung" else "○ VPN: Terputus"
        vpnStatusText.setTextColor(
            Color.parseColor(if (isVpnActive()) "#16A34A" else "#6B7280")
        )

        filterBar.removeAllViews()
        val filters = listOf(
            "semua" to "Semua (${accounts.size})",
            "aktif" to "Aktif (${accounts.size})"
        )
        filters.forEach { (key, label) ->
            val selected = selectedFilter == key
            val pill = TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#374151"))
                background = roundedBg(if (selected) "#111827" else "#E5E7EB", 20)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8) }
                setOnClickListener {
                    selectedFilter = key
                    refreshHomeList()
                }
            }
            filterBar.addView(pill)
        }

        carouselContainer.removeAllViews()
        accounts.forEachIndexed { idx, acc ->
            val colors = cardGradients[idx % cardGradients.size]
            val q = getQuota(acc.id)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = gradientBg(colors, 22)
                setPadding(dp(18), dp(18), dp(18), dp(18))
                layoutParams = LinearLayout.LayoutParams(dp(290), dp(170)).apply {
                    rightMargin = dp(12)
                }
                setOnClickListener { openAccount(acc) }
                setOnLongClickListener {
                    showAccountOptions(acc)
                    true
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val avatar = TextView(this).apply {
                text = acc.name.take(1).uppercase()
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(colors[0])
                background = roundedBg("#FFFFFF", 22)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            }
            val nameCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameCol.addView(TextView(this).apply {
                text = acc.name
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            nameCol.addView(TextView(this).apply {
                text = "muse.ai"
                textSize = 12f
                setTextColor(Color.parseColor("#E0E7FF"))
            })
            topRow.addView(avatar)
            topRow.addView(nameCol)
            card.addView(topRow)

            card.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
            })

            val bottomRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
            }
            val statusTv = TextView(this).apply {
                text = if (q.updatedAt == "Belum dicek") {
                    "Belum dicek"
                } else {
                    "Gratis ${q.freeUsedPct}% • Tambahan ${q.extraUsedPct}%"
                }
                textSize = 13f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val openBadge = TextView(this).apply {
                text = "↗"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#111827"))
                background = roundedBg("#FFFFFF", 20)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            }
            bottomRow.addView(statusTv)
            bottomRow.addView(openBadge)
            card.addView(bottomRow)

            carouselContainer.addView(card)
        }

        gridTitleText.text = "SEMUA KARTU (${accounts.size})  •  Tekan lama untuk edit"
        accountGrid.removeAllViews()
        accounts.forEachIndexed { idx, acc ->
            val colors = cardGradients[idx % cardGradients.size]
            val q = getQuota(acc.id)
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedBg("#FFFFFF", 16, "#E5E7EB")
                setPadding(dp(10), dp(14), dp(10), dp(14))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                setOnClickListener { openAccount(acc) }
                setOnLongClickListener {
                    showAccountOptions(acc)
                    true
                }
            }
            val badge = TextView(this).apply {
                text = acc.name.take(1).uppercase()
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = gradientBg(colors, 20)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            }
            val nameTv = TextView(this).apply {
                text = acc.name
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, dp(8), 0, dp(2))
            }
            val subTv = TextView(this).apply {
                text = if (q.updatedAt == "Belum dicek") "Buka" else "${q.freeUsedPct}% dipakai"
                textSize = 11f
                setTextColor(Color.parseColor("#6B7280"))
                gravity = Gravity.CENTER
            }
            item.addView(badge)
            item.addView(nameTv)
            item.addView(subTv)
            accountGrid.addView(item)
        }
    }

    private fun refreshMonitorList() {
        monitorListContainer.removeAllViews()

        accounts.forEach { acc ->
            val q = getQuota(acc.id)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg("#FFFFFF", 16, "#E5E7EB")
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(this).apply {
                text = acc.name
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
            })
            info.addView(TextView(this).apply {
                text = "Update: ${q.updatedAt}"
                textSize = 11f
                setTextColor(Color.parseColor("#6B7280"))
            })

            val editBtn = Button(this).apply {
                text = "Edit"
                isAllCaps = false
                textSize = 12f
                setTextColor(Color.parseColor("#374151"))
                background = roundedBg("#F3F4F6", 10)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)
                ).apply { rightMargin = dp(6) }
                setOnClickListener { promptEditQuota(acc) }
            }

            val checkBtn = Button(this).apply {
                text = "Cek"
                isAllCaps = false
                textSize = 12f
                setTextColor(Color.WHITE)
                background = roundedBg("#2563EB", 10)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)
                )
                setOnClickListener { openAccount(acc) }
            }

            topRow.addView(info)
            topRow.addView(editBtn)
            topRow.addView(checkBtn)
            card.addView(topRow)

            val freeRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(14), 0, 0)
            }
            freeRow.addView(TextView(this).apply {
                text = "Paket gratis"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            freeRow.addView(TextView(this).apply {
                text = "${q.freeUsedPct}% digunakan"
                textSize = 13f
                setTextColor(Color.parseColor("#6B7280"))
            })
            card.addView(freeRow)
            card.addView(TextView(this).apply {
                text = q.freeResetText
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
            })
            card.addView(buildProgressBar(q.freeUsedPct, "#2563EB"))

            val extraRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(4), 0, 0)
            }
            extraRow.addView(TextView(this).apply {
                text = "Token tambahan"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val extraRight = if (q.extraRemainText != "-" && q.extraRemainText.isNotBlank()) {
                "${q.extraUsedPct}% digunakan (${q.extraRemainText})"
            } else {
                "${q.extraUsedPct}% digunakan"
            }
            extraRow.addView(TextView(this).apply {
                text = extraRight
                textSize = 13f
                setTextColor(Color.parseColor("#6B7280"))
            })
            card.addView(extraRow)
            card.addView(TextView(this).apply {
                text = "Tidak pernah kedaluwarsa"
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
            })
            card.addView(buildProgressBar(q.extraUsedPct, "#2563EB"))

            monitorListContainer.addView(card)
        }
    }

    private fun promptEditQuota(acc: MuseAccount) {
        val q = getQuota(acc.id)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }

        fun makeInput(label: String, initial: String, isNumber: Boolean): EditText {
            layout.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(Color.parseColor("#4B5563"))
                setPadding(0, dp(6), 0, dp(2))
            })
            return EditText(this).apply {
                if (isNumber) inputType = InputType.TYPE_CLASS_NUMBER
                setText(initial)
                layout.addView(this)
            }
        }

        val inFreePct = makeInput("Paket gratis (% digunakan, 0-100)", q.freeUsedPct.toString(), true)
        val inFreeReset = makeInput("Info reset mingguan", q.freeResetText, false)
        val inExtraPct = makeInput("Token tambahan (% digunakan, 0-100)", q.extraUsedPct.toString(), true)
        val inExtraRemain = makeInput("Sisa token tambahan (misal: sisa 3,7 M token)", q.extraRemainText, false)

        AlertDialog.Builder(this)
            .setTitle("Edit Penggunaan • ${acc.name}")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val updated = QuotaInfo(
                    freeUsedPct = (inFreePct.text.toString().toIntOrNull() ?: q.freeUsedPct).coerceIn(0, 100),
                    freeResetText = inFreeReset.text.toString().trim().ifBlank { "Batas mingguan" },
                    extraUsedPct = (inExtraPct.text.toString().toIntOrNull() ?: q.extraUsedPct).coerceIn(0, 100),
                    extraRemainText = inExtraRemain.text.toString().trim().ifBlank { "-" },
                    updatedAt = nowLabel()
                )
                saveQuota(acc.id, updated)
                if (monitorView.visibility == View.VISIBLE) refreshMonitorList()
                if (homeView.visibility == View.VISIBLE) refreshHomeList()
                Toast.makeText(this, "Data ${acc.name} disimpan", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showAccountOptions(acc: MuseAccount) {
        val options = arrayOf("Edit Penggunaan", "Ganti Nama Akun", "Hapus Akun")
        AlertDialog.Builder(this)
            .setTitle(acc.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> promptEditQuota(acc)
                    1 -> promptRenameAccount(acc)
                    2 -> confirmDeleteAccount(acc)
                }
            }
            .show()
    }

    private fun openAccount(acc: MuseAccount) {
        activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
        activeAccount = acc
        webTitleText.text = acc.name
        showTab("web")
        accountManager.restoreCookiesForAccount(acc.id, museUrl) {
            runOnUiThread { webView.loadUrl(museUrl) }
        }
    }

    private fun promptAddAccount() {
        val input = EditText(this).apply { hint = "Nama akun baru" }
        AlertDialog.Builder(this)
            .setTitle("Tambah Akun")
            .setView(input)
            .setPositiveButton("Tambah") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "Akun ${accounts.size + 1}" }
                accounts.add(MuseAccount("acc_${System.currentTimeMillis()}", name))
                accountManager.saveAccounts(accounts)
                refreshHomeList()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun promptRenameAccount(acc: MuseAccount) {
        val input = EditText(this).apply { setText(acc.name) }
        AlertDialog.Builder(this)
            .setTitle("Ganti Nama Akun")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    acc.name = newName
                    accountManager.saveAccounts(accounts)
                    refreshHomeList()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteAccount(acc: MuseAccount) {
        if (accounts.size <= 1) {
            Toast.makeText(this, "Minimal harus ada 1 akun", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Hapus ${acc.name}?")
            .setMessage("Data login akun ini akan dihapus.")
            .setPositiveButton("Hapus") { _, _ ->
                accountManager.clearCookiesForAccount(acc.id)
                accounts.removeAll { it.id == acc.id }
                accountManager.saveAccounts(accounts)
                refreshHomeList()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (homeView.visibility == View.VISIBLE) refreshHomeList()
        if (monitorView.visibility == View.VISIBLE) refreshMonitorList()
    }

    override fun onBackPressed() {
        if (webContainer.visibility == View.VISIBLE) {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
                showTab("home")
            }
        } else {
            super.onBackPressed()
        }
    }
}
