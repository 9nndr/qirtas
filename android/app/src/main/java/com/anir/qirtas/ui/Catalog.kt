package com.anir.qirtas.ui

/** One entry of the tool catalogue: the same 34 tools the desktop studio lists. */
data class Tool(
    val id: String,
    val titleKey: String,
    val category: String,
    val needsDocument: Boolean = true,
)

object Catalog {

    const val EDIT = "edit"
    const val CREATE = "create"
    const val ORGANIZE = "organize"
    const val SECURE = "secure"
    const val REVIEW = "review"
    const val MULTI = "multi"

    val categories = listOf(EDIT, CREATE, ORGANIZE, SECURE, REVIEW, MULTI)

    fun categoryTitle(key: String): String = when (key) {
        EDIT -> "edit_category"
        CREATE -> "create_category"
        ORGANIZE -> "organize_category"
        SECURE -> "secure_category"
        REVIEW -> "review_category"
        else -> "multi_category"
    }

    val tools = listOf(
        Tool("edit", "edit_pdf", EDIT),
        Tool("add_text", "add_text", EDIT),
        Tool("comment", "sticky_note", EDIT),
        Tool("highlight", "highlight", EDIT),
        Tool("draw", "ink", EDIT),
        Tool("stamp", "stamp", EDIT),
        Tool("watermark", "watermark", EDIT),
        Tool("insert_image", "insert_image", EDIT),

        Tool("export_docx", "export_docx", CREATE),
        Tool("export_md", "export_md", CREATE),
        Tool("export_html", "export_html", CREATE),
        Tool("export_images", "export_images", CREATE),
        Tool("images_to_pdf", "images_to_pdf", CREATE, needsDocument = false),
        Tool("create_template", "template", CREATE, needsDocument = false),

        Tool("combine", "merge", ORGANIZE, needsDocument = false),
        Tool("organize", "organize_pages", ORGANIZE),
        Tool("split", "split", ORGANIZE),
        Tool("burst", "burst", ORGANIZE),
        Tool("compress", "compress", ORGANIZE),
        Tool("crop", "crop", ORGANIZE),
        Tool("insert_blank", "insert_blank", ORGANIZE),
        Tool("bates", "header_footer", ORGANIZE),

        Tool("sign", "sign", SECURE),
        Tool("forms", "forms", SECURE),
        Tool("protect", "protect", SECURE),
        Tool("unlock", "unlock", SECURE, needsDocument = false),
        Tool("redact", "redact", SECURE),
        Tool("sanitize", "sanitize", SECURE),

        Tool("compare", "compare", REVIEW, needsDocument = false),
        Tool("preflight", "preflight", REVIEW),
        Tool("bookmarks", "bookmarks", REVIEW),
        Tool("text", "extract_text", REVIEW),

        Tool("spaces", "spaces", MULTI, needsDocument = false),
        Tool("summary", "summary", MULTI),
    )

    fun byId(id: String): Tool? = tools.firstOrNull { it.id == id }

    /** Tools that work by tapping or dragging on the page, and the viewer mode they need. */
    val placement: Map<String, String> = mapOf(
        "add_text" to "add_text",
        "comment" to "note",
        "highlight" to "region",
        "redact" to "region",
        "stamp" to "region",
        "sign" to "region",
        "insert_image" to "region",
        "draw" to "draw",
        "edit" to "text",
    )

    fun modeFor(id: String): String? = placement[id]
}
