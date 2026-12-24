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

    /**
     * A file to render into, in a directory that stays bounded. A long document renders one image
     * per page and nothing ever deleted them, so the cache grew without limit on the phone.
     */
    fun renderTarget(context: Context, dir: String, name: String, keep: Int = 24): File {
        val folder = cacheDir(context, dir)
        val files = folder.listFiles()?.filter { it.isFile }.orEmpty()
        if (files.size > keep) {
            files.sortedBy { it.lastModified() }
                .take(files.size - keep)
                .forEach { runCatching { it.delete() } }
        }
        return File(folder, name)
    }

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
        // A tool can be reached from a context that is not the activity (the app's own context in
        // a background job), and a chooser started from one of those needs its own task.
        val chooser = Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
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
