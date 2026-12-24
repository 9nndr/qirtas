package com.anir.qirtas.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * One remembered document: where it lives, where he stopped reading, and a thumbnail of that page.
 */
data class Recent(
    val path: String,
    val name: String,
    val page: Int = 1,
    val offset: Int = 0,
    val zoom: Float = 1f,
    val scroll: Boolean = true,
    val updatedAt: Long = 0L,
    val thumb: String? = null,
)

/**
 * Recent documents with their reading position, kept in local storage so the list and the exact
 * place survive the app being killed and started again.
 */
object Recents {
    private const val FILE = "qirtas_recents"
    private const val KEY = "items"
    private const val LIMIT = 24

    private var sp: SharedPreferences? = null

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    private fun prefs(context: Context): SharedPreferences =
        sp ?: context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).also { sp = it }

    fun load(context: Context): List<Recent> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.getJSONObject(index)
                val path = o.optString("path")
                if (path.isBlank()) null else Recent(
                    path = path,
                    name = o.optString("name").ifBlank { File(path).name },
                    page = o.optInt("page", 1).coerceAtLeast(1),
                    offset = o.optInt("offset", 0).coerceAtLeast(0),
                    zoom = o.optDouble("zoom", 1.0).toFloat().coerceIn(1f, 8f),
                    scroll = o.optBoolean("scroll", true),
                    updatedAt = o.optLong("updatedAt", 0L),
                    thumb = if (o.isNull("thumb")) null else o.optString("thumb").ifBlank { null },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, items: List<Recent>) {
        val array = JSONArray()
        items.take(LIMIT).forEach { item ->
            array.put(
                JSONObject().apply {
                    put("path", item.path)
                    put("name", item.name)
                    put("page", item.page)
                    put("offset", item.offset)
                    put("zoom", item.zoom.toDouble())
                    put("scroll", item.scroll)
                    put("updatedAt", item.updatedAt)
                    put("thumb", item.thumb ?: "")
                },
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    fun thumbFile(context: Context, path: String): File {
        val dir = File(context.filesDir, "recents").apply { mkdirs() }
        return File(dir, Integer.toHexString(path.hashCode()) + ".png")
    }

    /** Stores a small copy of the page he was reading, so the row shows where he stopped. */
    fun writeThumb(context: Context, path: String, bitmap: Bitmap): String? = runCatching {
        val out = thumbFile(context, path)
        val width = bitmap.width.coerceAtLeast(1)
        val small = if (width > 240) {
            val height = (bitmap.height * (240f / width)).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, 240, height, true)
        } else {
            bitmap
        }
        FileOutputStream(out).use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
        out.absolutePath
    }.getOrNull()

    fun dropThumb(context: Context, path: String) {
        runCatching { thumbFile(context, path).delete() }
    }
}
