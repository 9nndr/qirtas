package com.anir.qirtas.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Small persistent store for the app settings, the language choice and the recent-file list.
 */
object Prefs {
    private const val FILE = "qirtas_prefs"
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    var theme: String
        get() = sp.getString("theme", "dark") ?: "dark"
        set(value) = sp.edit().putString("theme", value).apply()

    var language: String
        get() = sp.getString("lang", "") ?: ""
        set(value) = sp.edit().putString("lang", value).apply()

    var invertPaper: Boolean
        get() = sp.getBoolean("invert", false)
        set(value) = sp.edit().putBoolean("invert", value).apply()

    var recent: List<String>
        get() = sp.getString("recent", "")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
        set(value) = sp.edit().putString("recent", value.take(12).joinToString("\n")).apply()

    /** Reading layout: true = pages stacked and scrolled, false = one page at a time. */
    var scrollMode: Boolean
        get() = sp.getBoolean("scroll_mode", true)
        set(value) = sp.edit().putBoolean("scroll_mode", value).apply()

    var updateCheckEnabled: Boolean
        get() = sp.getBoolean("updates", true)
        set(value) = sp.edit().putBoolean("updates", value).apply()

    fun addRecent(path: String) {
        val list = recent.toMutableList()
        list.remove(path)
        list.add(0, path)
        recent = list
    }
}
