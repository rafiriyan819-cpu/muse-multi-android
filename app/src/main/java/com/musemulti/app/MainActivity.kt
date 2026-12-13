package com.musemulti.app

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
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
import java.io.File
import java.io.FileOutputStream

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

        val title = TextView(this).apply {
            text = "Monitor"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        }
        val subtitle = TextView(this).apply {
            text = "PERFORMA & KUOTA SEMUA AKUN"
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(0, dp(4), 0, dp(16))
        }
        container.addView(title)
        container.addView(subtitle)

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
                Toast.makeText(this@MainActivity, "Gagal menyimpan ke Galeri", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(this, "Tersimpan ke Galeri: $fileName", Toast.LENGTH_SHORT).show()
                }
            } else {
                val dirType = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                val dir = File(Environment.getExternalStoragePublicDirectory(dirType), "MuseMulti")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { it.write(bytes) }
                MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), arrayOf(mime), null)
                Toast.makeText(this, "Tersimpan ke Galeri: $fileName", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Gagal menyimpan file ke Galeri", Toast.LENGTH_SHORT).show()
        }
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
            setPadding(dp(12), dp(10), dp(12), dp(10))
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
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val reloadBtn = Button(this).apply {
            text = "↻"
            setTextColor(Color.WHITE)
            background = roundedBg("#4338CA", 10)
            setOnClickListener { webView.reload() }
        }

        topBar.addView(backHomeBtn)
        topBar.addView(webTitleText)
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
                        try {
                            val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                            val mime = mimetype ?: ""
                            val targetDir = when {
                                mime.startsWith("image/") -> Environment.DIRECTORY_PICTURES
                                mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
                                else -> Environment.DIRECTORY_DOWNLOADS
                            }
                            val request = DownloadManager.Request(Uri.parse(url)).apply {
                                setMimeType(mimetype)
                                addRequestHeader("User-Agent", userAgent)
                                val cookies = CookieManager.getInstance().getCookie(url)
                                if (!cookies.isNullOrEmpty()) addRequestHeader("Cookie", cookies)
                                setTitle(fileName)
                                setDescription("Menyimpan ke Galeri...")
                                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                setDestinationInExternalPublicDir(targetDir, "MuseMulti/$fileName")
                            }
                            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            dm.enqueue(request)
                            Toast.makeText(this@MainActivity, "Menyimpan $fileName ke Galeri...", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {
                            Toast.makeText(this@MainActivity, "Gagal mengunduh file", Toast.LENGTH_SHORT).show()
                        }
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
                text = acc.statusText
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
                text = "Buka"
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
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg("#FFFFFF", 16)
                setPadding(dp(16), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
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
                text = acc.statusText
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
            })

            val checkBtn = Button(this).apply {
                text = "Cek"
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = roundedBg("#4F46E5", 12)
                setOnClickListener {
                    acc.statusText = "Terakhir dicek baru saja"
                    accountManager.saveAccounts(accounts)
                    openAccount(acc)
                }
            }

            card.addView(info)
            card.addView(checkBtn)
            monitorListContainer.addView(card)
        }
    }

    private fun showAccountOptions(acc: MuseAccount) {
        val options = arrayOf("Ganti Nama Akun", "Hapus Akun")
        AlertDialog.Builder(this)
            .setTitle(acc.name)
            .setItems(options) { _, which ->
                if (which == 0) promptRenameAccount(acc) else confirmDeleteAccount(acc)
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
