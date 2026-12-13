package com.musemulti.app

import android.content.Context
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject

data class MuseAccount(
    val id: String,
    var name: String,
    var statusText: String = "Belum dicek"
)

class AccountManager(context: Context) {
    private val prefs = context.getSharedPreferences("muse_multi_prefs", Context.MODE_PRIVATE)
    private val cookiePrefs = context.getSharedPreferences("muse_multi_cookies", Context.MODE_PRIVATE)

    fun loadAccounts(): MutableList<MuseAccount> {
        val raw = prefs.getString("accounts_json", null)
        val list = mutableListOf<MuseAccount>()
        if (raw != null) {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    MuseAccount(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        statusText = obj.optString("statusText", "Belum dicek")
                    )
                )
            }
        }
        if (list.isEmpty()) {
            list.add(MuseAccount("acc_1", "Akun 1"))
            list.add(MuseAccount("acc_2", "Akun 2"))
            saveAccounts(list)
        }
        return list
    }

    fun saveAccounts(accounts: List<MuseAccount>) {
        val arr = JSONArray()
        for (acc in accounts) {
            val obj = JSONObject()
            obj.put("id", acc.id)
            obj.put("name", acc.name)
            obj.put("statusText", acc.statusText)
            arr.put(obj)
        }
        prefs.edit().putString("accounts_json", arr.toString()).apply()
    }

    fun saveCookiesForAccount(accountId: String, url: String = "https://muse.ai") {
        val cm = CookieManager.getInstance()
        val cookies = cm.getCookie(url) ?: ""
        cookiePrefs.edit().putString("cookie_$accountId", cookies).apply()
        cm.flush()
    }

    fun restoreCookiesForAccount(accountId: String, url: String = "https://muse.ai", onDone: () -> Unit) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            val saved = cookiePrefs.getString("cookie_$accountId", "") ?: ""
            if (saved.isNotEmpty()) {
                saved.split(";").forEach { part ->
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        cm.setCookie(url, trimmed)
                    }
                }
            }
            cm.flush()
            onDone()
        }
    }

    fun clearCookiesForAccount(accountId: String) {
        cookiePrefs.edit().remove("cookie_$accountId").apply()
    }
}
