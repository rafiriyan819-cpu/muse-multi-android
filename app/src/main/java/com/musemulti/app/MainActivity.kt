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
            layoutParams = LinearLayout.LayoutParams
