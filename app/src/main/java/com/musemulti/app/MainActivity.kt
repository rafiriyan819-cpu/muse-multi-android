package com.musemulti.app

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var accountManager: AccountManager
    private var accounts = mutableListOf<MuseAccount>()
    private var activeAccount: MuseAccount? = null

    private lateinit var homeView: ScrollView
    private lateinit var monitorView: ScrollView
    private lateinit var webContainer: LinearLayout
    private lateinit var webView: WebView
    private lateinit var webTitleText: TextView
    private lateinit var vpnStatusText: TextView
    private lateinit var homeListContainer: LinearLayout
    private lateinit var monitorListContainer: LinearLayout

    private val museUrl = "https://muse.ai/"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        accountManager = AccountManager(this)
        accounts = accountManager.loadAccounts()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F7FB"))
        }

        // Content Frame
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

    private fun roundedBg(colorHex: String, radiusDp: Int = 16): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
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
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Muse Multi"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val addBtn = Button(this).apply {
            text = "+ Akun"
            setTextColor(Color.WHITE)
            background = roundedBg("#4F46E5", 12)
            setOnClickListener { promptAddAccount() }
        }
        header.addView(title)
        header.addView(addBtn)
        container.addView(header)

        // VPN Card
        val vpnCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#FFFFFF", 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        vpnStatusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#374151"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val vpnBtn = Button(this).apply {
            text = "Pengaturan VPN"
            setTextColor(Color.WHITE)
            background = roundedBg("#2563EB", 12)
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

        val sectionLabel = TextView(this).apply {
            text = "DAFTAR AKUN"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(dp(4), dp(18), 0, dp(8))
        }
        container.addView(sectionLabel)

        homeListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(homeListContainer)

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
            text = "Monitor Akun"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        }
        val subtitle = TextView(this).apply {
            text = "Ketuk Cek untuk membuka akun dan melihat sisa tokennya."
            textSize = 13f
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
            text = "← Beranda"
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
                try {
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(mimetype)
                        addRequestHeader("User-Agent", userAgent)
                        val cookies = CookieManager.getInstance().getCookie(url)
                        if (!cookies.isNullOrEmpty()) addRequestHeader("Cookie", cookies)
                        setTitle(fileName)
                        setDescription("Menyimpan ke Galeri / Unduhan...")
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    dm.enqueue(request)
                    Toast.makeText(this@MainActivity, "Mengunduh $fileName...", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Gagal mengunduh file", Toast.LENGTH_SHORT).show()
                }
            }
        }
        wrap.addView(webView)
        return wrap
    }

    private fun buildBottomNav(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = 8f
        }

        fun navBtn(label: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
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
        vpnStatusText.text = if (isVpnActive()) "● VPN: Terhubung" else "○ VPN: Terputus"
        vpnStatusText.setTextColor(
            Color.parseColor(if (isVpnActive()) "#16A34A" else "#DC2626")
        )

        homeListContainer.removeAllViews()
        accounts.forEach { acc ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg("#FFFFFF", 16)
                setPadding(dp(16), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setOnClickListener { openAccount(acc) }
            }

            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val nameTv = TextView(this).apply {
                text = acc.name
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
            }
            val subTv = TextView(this).apply {
                text = "Ketuk untuk buka Muse AI"
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
            }
            info.addView(nameTv)
            info.addView(subTv)

            val editBtn = Button(this).apply {
                text = "✎"
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { promptRenameAccount(acc) }
            }
            val delBtn = Button(this).apply {
                text = "×"
                setTextColor(Color.parseColor("#DC2626"))
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { confirmDeleteAccount(acc) }
            }

            card.addView(info)
            card.addView(editBtn)
            card.addView(delBtn)
            homeListContainer.addView(card)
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
            val nameTv = TextView(this).apply {
                text = acc.name
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
            }
            val statusTv = TextView(this).apply {
                text = acc.statusText
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
            }
            info.addView(nameTv)
            info.addView(statusTv)

            val checkBtn = Button(this).apply {
                text = "Cek"
                setTextColor(Color.WHITE)
                background = roundedBg("#4F46E5", 10)
                setOnClickListener {
                    acc.statusText = "Terakhir dibuka baru saja"
                    accountManager.saveAccounts(accounts)
                    openAccount(acc)
                }
            }

            card.addView(info)
            card.addView(checkBtn)
            monitorListContainer.addView(card)
        }
    }

    private fun openAccount(acc: MuseAccount) {
        activeAccount?.let { accountManager.saveCookiesForAccount(it.id) }
        activeAccount = acc
        webTitleText.text = acc.name
        showTab("web")
        accountManager.restoreCookiesForAccount(acc.id, museUrl) {
            runOnUiThread {
                webView.loadUrl(museUrl)
            }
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
