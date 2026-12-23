package com.anir.qirtas.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.anir.qirtas.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update check against this app's own repository. Nothing else is ever contacted: the request is
 * a plain GET to the public releases API, it carries no device identifier, and it only runs when
 * the user asks for it.
 */
object Updater {

    private const val API = "https://api.github.com/repos/9nndr/qirtas/releases/latest"

    data class Release(val version: String, val apkUrl: String?, val notes: String)

    fun latest(): Release? {
        val connection = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Qirtas")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v")
            val notes = json.optString("body", "")
            var apk: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", true)) {
                        apk = asset.optString("browser_download_url")
                        break
                    }
                }
            }
            if (tag.isBlank()) null else Release(tag, apk, notes)
        } catch (e: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    fun isNewer(remote: String, current: String): Boolean {
        val a = remote.split(".").mapNotNull { it.toIntOrNull() }
        val b = current.split(".").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    fun openDownload(context: Context, url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
