package com.anir.qirtas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.anir.qirtas.engine.Engine
import java.io.File
import kotlin.random.Random

/**
 * What a tool's test checked and what it found. A pass names the evidence, never just that a
 * button responded.
 */
data class Outcome(val verdict: String, val what: String) {
    companion object {
        fun pass(what: String) = Outcome("PASS", what)
        fun fail(what: String) = Outcome("FAIL", what)
        fun skip(what: String) = Outcome("SKIP", what)
    }
}

/** A rendered page held as raw pixels, so a tool's mark can be measured instead of assumed. */
class Frame(val width: Int, val height: Int, private val px: IntArray) {

    /** Fraction of pixels in the normalized rectangle that the two frames disagree on. */
    fun changedInside(other: Frame, l: Float, t: Float, r: Float, b: Float): Float =
        fraction(other, l, t, r, b, inside = true)

    /** The same, for everything outside the rectangle: an edit has to stay where it was put. */
    fun changedOutside(other: Frame, l: Float, t: Float, r: Float, b: Float): Float =
        fraction(other, l, t, r, b, inside = false)

    fun changedOverall(other: Frame): Float = fraction(other, 0f, 0f, 1f, 1f, inside = true)

    private fun fraction(other: Frame, l: Float, t: Float, r: Float, b: Float, inside: Boolean): Float {
        if (other.width != width || other.height != height) return 1f
        val x0 = (l.coerceIn(0f, 1f) * width).toInt()
        val x1 = (r.coerceIn(0f, 1f) * width).toInt()
        val y0 = (t.coerceIn(0f, 1f) * height).toInt()
        val y1 = (b.coerceIn(0f, 1f) * height).toInt()
        var wanted = 0
        var changed = 0
        for (y in 0 until height) {
            val rowInside = y in y0 until y1
            for (x in 0 until width) {
                val inRect = rowInside && x in x0 until x1
                if (inRect != inside) continue
                wanted++
                val a = px[y * width + x]
                val c = other.px[y * width + x]
                val delta = kotlin.math.abs(Color.red(a) - Color.red(c)) +
                    kotlin.math.abs(Color.green(a) - Color.green(c)) +
                    kotlin.math.abs(Color.blue(a) - Color.blue(c))
                if (delta > 24) changed++
            }
        }
        return if (wanted == 0) 0f else changed.toFloat() / wanted
    }
}

/** The test documents the walk works on, and the measurements it takes from them. */
object Walk {

    private fun dir(context: Context, name: String): File =
        File(context.cacheDir, "walk/$name").apply { mkdirs() }

    /** A fresh copy of a document, so one tool's edits never reach the next tool. */
    fun copy(source: File, target: File): File {
        target.parentFile?.mkdirs()
        source.copyTo(target, overwrite = true)
        return target
    }

    fun sample(context: Context, pages: Int = 12): File {
        val file = File(dir(context, "fixtures"), "sample_$pages.pdf")
        if (!file.exists() || file.length() == 0L) Engine.sample(file, pages)
        return file
    }

    /** A document with one big noisy image on page 1, so compressing it has something to save. */
    fun heavy(context: Context): File {
        val file = File(dir(context, "fixtures"), "heavy.pdf")
        if (file.exists() && file.length() > 0L) return file
        val base = sample(context, 4)
        val noisy = noise(context, "noise_big.png", 1400, 1800)
        Engine.insertImage(base, 1, noisy, 0.05f, 0.05f, 0.9f, 0.6f, file)
        return file
    }

    fun image(context: Context, name: String = "walk_image.png"): File {
        val file = File(dir(context, "fixtures"), name)
        if (file.exists() && file.length() > 0L) return file
        val w = 600
        val h = 800
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rnd = Random(11)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val band = (y * 6 / h)
                bmp.setPixel(x, y, Color.rgb(40 + band * 30, 60 + (x * 120 / w), 90 + rnd.nextInt(60)))
            }
        }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** A PNG big enough that re-encoding it as JPEG saves a lot of bytes. */
    fun noise(context: Context, name: String, w: Int, h: Int): File {
        val file = File(dir(context, "fixtures"), name)
        if (file.exists() && file.length() > 0L) return file
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rnd = Random(7)
        val px = IntArray(w * h)
        for (i in px.indices) px[i] = Color.rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256))
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Renders a page and reads it back as pixels; null when the page cannot be drawn. */
    fun frame(context: Context, file: File, page: Int = 1, scale: Float = 1f): Frame? = runCatching {
        val out = File(dir(context, "render"), "p${page}_${System.currentTimeMillis()}.png")
        Engine.render(file, page, scale, out)
        val bmp = BitmapFactory.decodeFile(out.absolutePath) ?: return@runCatching null
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        out.delete()
        Frame(bmp.width, bmp.height, px)
    }.getOrNull()

    fun text(file: File, pages: String? = null): String = runCatching { Engine.text(file, pages) }.getOrDefault("")

    fun pageText(file: File, page: Int): String = text(file, "$page")

    fun pageCount(file: File): Int = runCatching { Engine.inspect(file).pageCount }.getOrDefault(-1)

    fun size(file: File): Long = file.length()

    fun newest(dir: File, ext: String): File? =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".$ext", ignoreCase = true) }
            ?.maxByOrNull { it.lastModified() }

    fun count(dir: File, ext: String): Int =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".$ext", ignoreCase = true) }?.size ?: 0

    fun decodes(file: File): Boolean {
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return false
        return bmp.width > 0 && bmp.height > 0
    }

    /** The first text block on a page, so a mark can be aimed at real content. */
    fun firstText(file: File, page: Int = 1): com.anir.qirtas.engine.TextBlock? =
        runCatching { Engine.pageElements(file, page).texts.firstOrNull { it.text.isNotBlank() } }.getOrNull()

    fun pct(value: Float): String = "${(value * 1000).toInt() / 10f}%"

    fun short(text: String, limit: Int = 90): String {
        val one = text.replace(Regex("\\s+"), " ").trim()
        return if (one.length <= limit) one else one.take(limit) + "…"
    }
}
