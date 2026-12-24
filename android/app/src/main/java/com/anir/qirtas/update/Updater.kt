package com.anir.qirtas.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.anir.qirtas.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update check against this app's own repository.
 *
 * The installed build carries the release number as its versionCode, and every release states the
 * versionCode it was built with, so the comparison is between two integers, never between strings.
 * If the release does not state one, or carries no APK, or the request fails, the answer is "could
 * not check" — never "an update exists".
 */
object Updater {

    private const val API = "https://api.github.com/repos/9nndr/qirtas/releases/latest"

    data class Release(
        val tag: String,
        val versionCode: Int?,
        val versionName: String?,
        val apkUrl: String?,
        val notes: String,
    )

    sealed class Check {
        data class UpToDate(val current: String) : Check()
        data class Available(val version: String, val url: String) : Check()
        data class Failed(val rateLimited: Boolean = false) : Check()
    }

    fun installedCode(): Int = BuildConfig.VERSION_CODE
    fun currentVersion(): String = BuildConfig.VERSION_NAME

    fun latest(): Release? {
        val connection = try {
            (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Paperbat")
            }
        } catch (e: Throwable) {
            return null
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name")
            val notes = json.optString("body", "")
            var apk: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", true)) {
                        apk = asset.optString("browser_download_url").ifBlank { null }
                        break
                    }
                }
            }
            Release(
                tag = tag,
                versionCode = versionCodeOf(notes, tag),
                versionName = versionNameOf(notes),
                apkUrl = apk,
                notes = notes,
            )
        } catch (e: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun versionCodeOf(notes: String, tag: String): Int? {
        Regex("versionCode\\s*[:=]\\s*(\\d+)").find(notes)?.let { match ->
            return match.groupValues[1].toIntOrNull()
        }
        Regex("^v?(\\d+)$").find(tag.trim())?.let { match ->
            return match.groupValues[1].toIntOrNull()
        }
        return null
    }

    private fun versionNameOf(notes: String): String? =
        Regex("versionName\\s*[:=]\\s*([^\\s]+)").find(notes)?.groupValues?.get(1)

    fun evaluate(installedCode: Int, currentName: String, release: Release?): Check {
        if (release == null) return Check.Failed()
        val remote = release.versionCode ?: return Check.Failed()
        val url = release.apkUrl ?: return Check.Failed()
        return if (remote > installedCode) {
            Check.Available(release.versionName ?: release.tag.removePrefix("v"), url)
        } else {
            Check.UpToDate(currentName)
        }
    }

    fun openDownload(context: Context, url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
