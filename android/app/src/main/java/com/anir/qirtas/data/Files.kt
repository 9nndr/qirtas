package com.anir.qirtas.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** File plumbing: pick a document, keep a private working copy, export a result. */
object Files {

    fun dir(context: Context, name: String): File =
        File(context.filesDir, name).apply { mkdirs() }

    fun cacheDir(context: Context, name: String): File =
        File(context.cacheDir, name).apply { mkdirs() }

    /** Copies a picked document into app storage so the engine can work on a real path. */
    fun import(context: Context, uri: Uri, suggestedName: String?): File {
        val target = dir(context, "docs")
        val name = suggestedName?.takeIf { it.isNotBlank() } ?: "document.pdf"
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "document.pdf" }
        val out = File(target, "${System.currentTimeMillis()}_$safe")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("cannot read the selected file")
        return out
    }

    fun importImage(context: Context, uri: Uri, suggestedName: String?): File {
        val target = cacheDir(context, "images")
        val name = (suggestedName ?: "image.png").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(target, "${System.currentTimeMillis()}_$name")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("cannot read the selected image")
        return out
    }

    fun writeTo(context: Context, uri: Uri, source: File) {
        context.contentResolver.openOutputStream(uri)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: throw IllegalStateException("cannot write the selected file")
    }

    fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }

    fun open(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
    }

    fun mimeFor(file: File): String = when (file.extension.lowercase()) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "md" -> "text/markdown"
        "html" -> "text/html"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/pdf"
    }

    fun displayName(file: File): String = file.name.substringAfter('_', file.name)
}
