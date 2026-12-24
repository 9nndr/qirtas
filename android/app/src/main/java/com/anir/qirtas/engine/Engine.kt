package com.anir.qirtas.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Raised when the native engine reports a failure for an operation. */
class EngineError(message: String) : Exception(message)

data class PageInfo(val number: Int, val widthPt: Float, val heightPt: Float, val rotation: Int)

data class PdfMeta(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val version: String,
    val pageCount: Int,
    val encrypted: Boolean,
    val title: String?,
    val author: String?,
    val subject: String?,
    val creator: String?,
    val pages: List<PageInfo>,
)

data class TextBlock(
    val opIndex: Int,
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontSize: Float,
    val fontName: String,
    val bold: Boolean,
    val italic: Boolean,
)

data class ImageBlock(
    val opIndex: Int,
    val name: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

data class PageElements(
    val page: Int,
    val widthPt: Float,
    val heightPt: Float,
    val texts: List<TextBlock>,
    val images: List<ImageBlock>,
)

data class FormField(val name: String, val type: String, val value: String, val readOnly: Boolean)

data class Bookmark(val title: String, val page: Int?, val depth: Int)

data class SearchHit(val page: Int, val snippet: String, val count: Int)

data class Preflight(
    val version: String,
    val pages: Int,
    val sizeBytes: Long,
    val encrypted: Boolean,
    val fonts: Int,
    val unembeddedFonts: List<String>,
    val images: Int,
    val lowResImages: List<String>,
    val hasMetadata: Boolean,
    val issues: List<String>,
    val score: Int,
)

data class Summary(val words: Int, val readMinutes: Int, val pages: Int, val points: List<String>)

data class CompareResult(
    val page: Int,
    val pagesA: Int,
    val pagesB: Int,
    val diffPercent: Float,
    val added: List<String>,
    val removed: List<String>,
    val diffFile: File,
)

data class CompressionResult(val original: Long, val compressed: Long, val saved: Long, val reduction: Float, val images: Int)

data class Rendered(val page: Int, val width: Int, val height: Int, val file: File)

data class SelfTest(val passed: Int, val total: Int, val steps: List<Triple<String, Boolean, String>>)

/**
 * Single entry point to the offline engine that ships inside the APK as a native library.
 * Every call is synchronous and does file-to-file work, so callers run it off the main thread.
 */
object Engine {

    init {
        System.loadLibrary("qirtas_core")
    }

    private external fun call(op: String, args: String): String

    private fun envelope(op: String, args: JSONObject): JSONObject {
        val response = call(op, args.toString())
        if (response.isEmpty()) throw EngineError("engine did not answer")
        val payload = JSONObject(response)
        if (!payload.optBoolean("ok")) {
            throw EngineError(payload.optString("error", "engine error"))
        }
        return payload
    }

    /** A missing metadata value is absent, not the four letters "null". */
    private fun metaString(data: JSONObject, key: String): String? =
        if (data.isNull(key)) null else data.optString(key).ifBlank { null }

    fun raw(op: String, args: JSONObject): JSONObject =
        envelope(op, args).optJSONObject("data") ?: JSONObject()

    fun rawArray(op: String, args: JSONObject): JSONArray =
        envelope(op, args).optJSONArray("data") ?: JSONArray()

    fun version(): String = raw("version", JSONObject()).optString("engine", "1.0.0")

    fun inspect(path: File): PdfMeta {
        val d = raw("inspect", JSONObject().put("path", path.absolutePath))
        val pages = mutableListOf<PageInfo>()
        val arr = d.optJSONArray("pages") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val p = arr.getJSONObject(i)
            pages.add(
                PageInfo(
                    p.optInt("page_number"),
                    p.optDouble("width_pt").toFloat(),
                    p.optDouble("height_pt").toFloat(),
                    p.optInt("rotation"),
                )
            )
        }
        return PdfMeta(
            fileName = d.optString("file_name"),
            filePath = d.optString("file_path"),
            sizeBytes = d.optLong("file_size_bytes"),
            version = d.optString("pdf_version"),
            pageCount = d.optInt("page_count"),
            encrypted = d.optBoolean("encrypted"),
            title = metaString(d, "title"),
            author = metaString(d, "author"),
            subject = metaString(d, "subject"),
            creator = metaString(d, "creator"),
            pages = pages,
        )
    }

    fun render(path: File, page: Int, scale: Float, out: File): Rendered {
        val d = raw(
            "render",
            JSONObject()
                .put("path", path.absolutePath)
                .put("page", page)
                .put("scale", scale.toDouble())
                .put("out", out.absolutePath)
        )
        return Rendered(d.optInt("page_number", page), d.optInt("width"), d.optInt("height"), out)
    }

    fun text(path: File, pages: String? = null): String {
        val args = JSONObject().put("path", path.absolutePath)
        if (!pages.isNullOrBlank()) args.put("pages", pages)
        return raw("text", args).optString("text")
    }

    fun search(path: File, query: String): List<SearchHit> {
        val out = mutableListOf<SearchHit>()
        val arr = rawArray("search", JSONObject().put("path", path.absolutePath).put("query", query))
        for (i in 0 until arr.length()) {
            val h = arr.getJSONObject(i)
            out.add(SearchHit(h.optInt("page_number"), h.optString("snippet"), h.optInt("match_count")))
        }
        return out
    }

    fun merge(inputs: List<File>, out: File): Int = raw(
        "merge",
        JSONObject()
            .put("inputs", JSONArray(inputs.map { it.absolutePath }))
            .put("output", out.absolutePath)
    ).optInt("pages")

    fun split(path: File, pages: String, out: File): Int =
        raw("split", JSONObject().put("path", path.absolutePath).put("pages", pages).put("output", out.absolutePath))
            .optInt("pages")

    fun organize(path: File, transforms: List<Pair<Int, Int>>, out: File): Int {
        val arr = JSONArray()
        transforms.forEach { (page, rotate) ->
            arr.put(JSONObject().put("source_page", page).put("rotate_delta", rotate))
        }
        return raw("organize", JSONObject().put("path", path.absolutePath).put("transforms", arr).put("output", out.absolutePath))
            .optInt("pages")
    }

    fun rotate(path: File, degrees: Int, pages: String?, out: File): Int {
        val args = JSONObject().put("path", path.absolutePath).put("degrees", degrees).put("output", out.absolutePath)
        if (!pages.isNullOrBlank()) args.put("pages", pages)
        return raw("rotate", args).optInt("pages")
    }

    fun burst(path: File, perChunk: Int, dir: File): List<File> {
        val d = raw("burst", JSONObject().put("path", path.absolutePath).put("pages_per_chunk", perChunk).put("output_dir", dir.absolutePath))
        return filesOf(d.optJSONArray("files"))
    }

    fun compress(path: File, preset: String, out: File): CompressionResult {
        val d = raw("compress", JSONObject().put("path", path.absolutePath).put("preset", preset).put("output", out.absolutePath))
        return CompressionResult(
            d.optLong("original_bytes"),
            d.optLong("compressed_bytes"),
            d.optLong("saved_bytes"),
            d.optDouble("reduction_percent").toFloat(),
            d.optInt("images_recompressed"),
        )
    }

    fun crop(path: File, top: Float, bottom: Float, left: Float, right: Float, pages: String?, out: File): Int {
        val args = JSONObject()
            .put("path", path.absolutePath)
            .put("margins", JSONObject().put("top", top.toDouble()).put("bottom", bottom.toDouble()).put("left", left.toDouble()).put("right", right.toDouble()))
            .put("output", out.absolutePath)
        if (!pages.isNullOrBlank()) args.put("pages", pages)
        return raw("crop", args).optInt("pages")
    }

    fun headerFooter(
        path: File,
        header: String?,
        footer: String?,
        pageNumbers: Boolean,
        batesPrefix: String?,
        batesStart: Int,
        fontSize: Float,
        out: File,
    ): Int {
        val cfg = JSONObject()
            .put("header_text", header ?: JSONObject.NULL)
            .put("footer_text", footer ?: JSONObject.NULL)
            .put("include_page_numbers", pageNumbers)
            .put("bates_prefix", batesPrefix ?: JSONObject.NULL)
            .put("bates_start", batesStart)
            .put("font_size", fontSize.toDouble())
        return raw("bates", JSONObject().put("path", path.absolutePath).put("config", cfg).put("output", out.absolutePath))
            .optInt("pages")
    }

    fun watermark(path: File, text: String, opacity: Float, fontSize: Float, out: File): Int =
        raw(
            "watermark",
            JSONObject().put("path", path.absolutePath).put("text", text)
                .put("opacity", opacity.toDouble()).put("font_size", fontSize.toDouble())
                .put("output", out.absolutePath)
        ).optInt("pages")

    fun sign(path: File, page: Int, signaturePng: File, x: Float, y: Float, w: Float, h: Float, out: File) {
        raw(
            "sign",
            JSONObject().put("path", path.absolutePath).put("page", page)
                .put("signature", signaturePng.absolutePath)
                .put("rect", rect(x, y, w, h)).put("output", out.absolutePath)
        )
    }

    fun insertBlank(path: File, afterPage: Int, out: File): Int =
        raw("insert_blank", JSONObject().put("path", path.absolutePath).put("after_page", afterPage).put("output", out.absolutePath))
            .optInt("pages")

    fun insertImage(path: File, page: Int, image: File, x: Float, y: Float, w: Float, h: Float, out: File) {
        raw(
            "insert_image",
            JSONObject().put("path", path.absolutePath).put("page", page).put("image", image.absolutePath)
                .put("rect", rect(x, y, w, h)).put("output", out.absolutePath)
        )
    }

    fun protect(path: File, password: String, out: File) {
        raw("protect", JSONObject().put("path", path.absolutePath).put("password", password).put("output", out.absolutePath))
    }

    fun unlock(path: File, password: String, out: File) {
        raw("unlock", JSONObject().put("path", path.absolutePath).put("password", password).put("output", out.absolutePath))
    }

    fun sanitize(path: File, out: File): Int =
        raw("sanitize", JSONObject().put("path", path.absolutePath).put("output", out.absolutePath)).optInt("removed")

    fun compare(pathA: File, pathB: File, page: Int, diffOut: File): CompareResult {
        val d = raw(
            "compare",
            JSONObject().put("path_a", pathA.absolutePath).put("path_b", pathB.absolutePath)
                .put("page", page).put("diff_out", diffOut.absolutePath)
        )
        return CompareResult(
            d.optInt("page_number", page),
            d.optInt("pages_a"),
            d.optInt("pages_b"),
            d.optDouble("diff_pixel_percent").toFloat(),
            strings(d.optJSONArray("added_lines")),
            strings(d.optJSONArray("removed_lines")),
            diffOut,
        )
    }

    fun summary(path: File, maxPoints: Int): Summary {
        val d = raw("summary", JSONObject().put("path", path.absolutePath).put("max_points", maxPoints))
        return Summary(d.optInt("word_count"), d.optInt("estimated_read_minutes"), d.optInt("page_count"), strings(d.optJSONArray("key_points")))
    }

    fun preflight(path: File): Preflight {
        val d = raw("preflight", JSONObject().put("path", path.absolutePath))
        return Preflight(
            d.optString("pdf_version"),
            d.optInt("page_count"),
            d.optLong("file_size_bytes"),
            d.optBoolean("encrypted"),
            d.optInt("font_count"),
            strings(d.optJSONArray("unembedded_fonts")),
            d.optInt("image_count"),
            strings(d.optJSONArray("low_res_images")),
            d.optBoolean("has_metadata"),
            strings(d.optJSONArray("issues")),
            d.optInt("score"),
        )
    }

    fun bookmarks(path: File): List<Bookmark> {
        val arr = rawArray("bookmarks", JSONObject().put("path", path.absolutePath))
        val out = mutableListOf<Bookmark>()
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            out.add(Bookmark(b.optString("title"), if (b.isNull("page_number")) null else b.optInt("page_number"), b.optInt("depth")))
        }
        return out
    }

    fun forms(path: File): List<FormField> {
        val arr = rawArray("forms", JSONObject().put("path", path.absolutePath))
        val out = mutableListOf<FormField>()
        for (i in 0 until arr.length()) {
            val f = arr.getJSONObject(i)
            out.add(FormField(f.optString("name"), f.optString("field_type"), f.optString("value"), f.optBoolean("read_only")))
        }
        return out
    }

    fun fillForms(path: File, values: Map<String, String>, out: File): Int {
        val obj = JSONObject()
        values.forEach { (k, v) -> obj.put(k, v) }
        return raw("fill_forms", JSONObject().put("path", path.absolutePath).put("values", obj).put("output", out.absolutePath))
            .optInt("filled")
    }

    fun exportDocx(path: File, out: File): Int =
        raw("export_docx", JSONObject().put("path", path.absolutePath).put("output", out.absolutePath)).optInt("pages")

    fun exportMarkdown(path: File, out: File): Int =
        raw("export_md", JSONObject().put("path", path.absolutePath).put("output", out.absolutePath)).optInt("pages")

    fun exportHtml(path: File, out: File): Int =
        raw("export_html", JSONObject().put("path", path.absolutePath).put("output", out.absolutePath)).optInt("pages")

    fun exportImages(path: File, dir: File, format: String, dpi: Float, pages: String?): List<File> {
        val args = JSONObject().put("path", path.absolutePath).put("output_dir", dir.absolutePath)
            .put("format", format).put("dpi", dpi.toDouble())
        if (!pages.isNullOrBlank()) args.put("pages", pages)
        return filesOf(raw("export_images", args).optJSONArray("files"))
    }

    fun imagesToPdf(inputs: List<File>, out: File): Int =
        raw("images_to_pdf", JSONObject().put("inputs", JSONArray(inputs.map { it.absolutePath })).put("output", out.absolutePath))
            .optInt("pages")

    fun template(kind: String, out: File) {
        raw("template", JSONObject().put("kind", kind).put("output", out.absolutePath))
    }

    fun sample(out: File, pages: Int) {
        raw("sample", JSONObject().put("output", out.absolutePath).put("pages", pages))
    }

    fun docxToPdf(path: File, out: File): Int =
        raw("docx_to_pdf", JSONObject().put("path", path.absolutePath).put("output", out.absolutePath)).optInt("pages")

    fun updateMetadata(path: File, title: String?, author: String?, subject: String?, keywords: String?, out: File) {
        raw(
            "update_metadata",
            JSONObject().put("path", path.absolutePath)
                .put("title", title ?: JSONObject.NULL)
                .put("author", author ?: JSONObject.NULL)
                .put("subject", subject ?: JSONObject.NULL)
                .put("keywords", keywords ?: JSONObject.NULL)
                .put("output", out.absolutePath)
        )
    }

    fun pageElements(path: File, page: Int): PageElements {
        val d = raw("page_elements", JSONObject().put("path", path.absolutePath).put("page", page))
        val texts = mutableListOf<TextBlock>()
        val textArr = d.optJSONArray("text_blocks") ?: JSONArray()
        for (i in 0 until textArr.length()) {
            val t = textArr.getJSONObject(i)
            texts.add(
                TextBlock(
                    t.optInt("op_index"),
                    t.optString("text"),
                    t.optDouble("x").toFloat(),
                    t.optDouble("y").toFloat(),
                    t.optDouble("width").toFloat(),
                    t.optDouble("height").toFloat(),
                    t.optDouble("font_size").toFloat(),
                    t.optString("font_name"),
                    t.optBoolean("is_bold"),
                    t.optBoolean("is_italic"),
                )
            )
        }
        val images = mutableListOf<ImageBlock>()
        val imageArr = d.optJSONArray("image_blocks") ?: JSONArray()
        for (i in 0 until imageArr.length()) {
            val im = imageArr.getJSONObject(i)
            images.add(
                ImageBlock(
                    im.optInt("op_index"),
                    im.optString("xobject_name"),
                    im.optDouble("x").toFloat(),
                    im.optDouble("y").toFloat(),
                    im.optDouble("width").toFloat(),
                    im.optDouble("height").toFloat(),
                )
            )
        }
        return PageElements(
            d.optInt("page_number", page),
            d.optDouble("page_width_pt").toFloat(),
            d.optDouble("page_height_pt").toFloat(),
            texts,
            images,
        )
    }

    fun editText(
        path: File,
        page: Int,
        opIndex: Int,
        newText: String,
        fontSize: Float?,
        x: Float?,
        y: Float?,
        color: Triple<Float, Float, Float>?,
        bold: Boolean,
        out: File,
    ) {
        val args = JSONObject().put("path", path.absolutePath).put("page", page)
            .put("op_index", opIndex).put("new_text", newText).put("bold", bold)
            .put("output", out.absolutePath)
        if (fontSize != null) args.put("font_size", fontSize.toDouble())
        if (x != null) args.put("x", x.toDouble())
        if (y != null) args.put("y", y.toDouble())
        if (color != null) args.put("color", rgb(color))
        raw("edit_text", args)
    }

    fun findReplace(path: File, find: String, replace: String, page: Int?, out: File): Int {
        val args = JSONObject().put("path", path.absolutePath).put("find", find).put("replace", replace).put("output", out.absolutePath)
        if (page != null) args.put("page", page)
        return raw("find_replace", args).optInt("replaced")
    }

    fun replaceImage(path: File, page: Int, xobject: String, image: File, out: File) {
        raw(
            "replace_image",
            JSONObject().put("path", path.absolutePath).put("page", page).put("xobject_name", xobject)
                .put("image", image.absolutePath).put("output", out.absolutePath)
        )
    }

    fun deleteImage(path: File, page: Int, opIndex: Int, out: File) {
        raw("delete_image", JSONObject().put("path", path.absolutePath).put("page", page).put("op_index", opIndex).put("output", out.absolutePath))
    }

    fun stickyNote(path: File, page: Int, author: String, comment: String, x: Float, y: Float, out: File) {
        raw(
            "sticky_note",
            JSONObject().put("path", path.absolutePath).put("page", page).put("author", author)
                .put("comment", comment).put("x", x.toDouble()).put("y", y.toDouble()).put("output", out.absolutePath)
        )
    }

    fun ink(path: File, page: Int, strokes: List<List<Pair<Float, Float>>>, width: Float, color: Triple<Float, Float, Float>, out: File) {
        val arr = JSONArray()
        strokes.forEach { stroke ->
            val s = JSONArray()
            stroke.forEach { (x, y) -> s.put(JSONObject().put("x", x.toDouble()).put("y", y.toDouble())) }
            arr.put(s)
        }
        raw(
            "ink",
            JSONObject().put("path", path.absolutePath).put("page", page).put("strokes", arr)
                .put("width", width.toDouble()).put("color", rgb(color)).put("output", out.absolutePath)
        )
    }

    fun highlight(path: File, page: Int, x: Float, y: Float, w: Float, h: Float, color: Triple<Float, Float, Float>, out: File) {
        raw(
            "highlight",
            JSONObject().put("path", path.absolutePath).put("page", page).put("rect", rect(x, y, w, h))
                .put("color", rgb(color)).put("output", out.absolutePath)
        )
    }

    fun redact(path: File, page: Int, x: Float, y: Float, w: Float, h: Float, out: File) {
        raw("redact", JSONObject().put("path", path.absolutePath).put("page", page).put("rect", rect(x, y, w, h)).put("output", out.absolutePath))
    }

    fun stamp(path: File, page: Int, label: String, x: Float, y: Float, w: Float, h: Float, color: Triple<Float, Float, Float>, out: File) {
        raw(
            "stamp",
            JSONObject().put("path", path.absolutePath).put("page", page).put("label", label)
                .put("rect", rect(x, y, w, h)).put("color", rgb(color)).put("output", out.absolutePath)
        )
    }

    fun addText(path: File, page: Int, text: String, x: Float, y: Float, fontSize: Float, color: Triple<Float, Float, Float>, out: File) {
        raw(
            "add_text",
            JSONObject().put("path", path.absolutePath).put("page", page).put("text", text)
                .put("x", x.toDouble()).put("y", y.toDouble()).put("font_size", fontSize.toDouble())
                .put("color", rgb(color)).put("output", out.absolutePath)
        )
    }

    fun selfTest(dir: File): SelfTest {
        val d = raw("selftest", JSONObject().put("dir", dir.absolutePath))
        val steps = mutableListOf<Triple<String, Boolean, String>>()
        val arr = d.optJSONArray("steps") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val detail = if (s.optBoolean("ok")) s.opt("detail")?.toString()?.take(160) ?: "" else s.optString("error")
            steps.add(Triple(s.optString("step"), s.optBoolean("ok"), detail))
        }
        return SelfTest(d.optInt("passed"), d.optInt("total"), steps)
    }

    private fun rect(x: Float, y: Float, w: Float, h: Float): JSONObject =
        JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("width", w.toDouble()).put("height", h.toDouble())

    private fun rgb(c: Triple<Float, Float, Float>): JSONObject =
        JSONObject().put("r", c.first.toDouble()).put("g", c.second.toDouble()).put("b", c.third.toDouble())

    private fun strings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) out.add(arr.optString(i))
        return out
    }

    private fun filesOf(arr: JSONArray?): List<File> {
        if (arr == null) return emptyList()
        val out = mutableListOf<File>()
        for (i in 0 until arr.length()) out.add(File(arr.optString(i)))
        return out
    }
}
