package com.mangareader.app


import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONArray

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("manga", Context.MODE_PRIVATE)

    fun list(key: String): List<String> {
        val a = JSONArray(prefs.getString(key, "[]"))
        return List(a.length()) { a.getString(it) }
    }

    private fun save(key: String, items: List<String>) =
        prefs.edit().putString(key, JSONArray(items).toString()).apply()

    fun add(key: String, url: String) = save(key, (listOf(url) + list(key).filter { it != url }).take(100))
    fun remove(key: String, url: String) = save(key, list(key).filter { it != url })
    fun clear(key: String) = save(key, emptyList())

    var immersive: Boolean
        get() = prefs.getBoolean("immersive", true)
        set(v) = prefs.edit().putBoolean("immersive", v).apply()

    var adblock: Boolean
        get() = prefs.getBoolean("adblock", true)
        set(v) = prefs.edit().putBoolean("adblock", v).apply()

    var theme: Int
        get() = prefs.getInt("theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(v) = prefs.edit().putInt("theme", v).apply()

    fun applyTheme() = AppCompatDelegate.setDefaultNightMode(theme)
}
