package com.anir.qirtas.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.anir.qirtas.data.Files
import java.io.File

/** Opens the system document picker and hands back a private copy of the chosen PDF. */
@Composable
fun rememberFilePicker(state: AppState, onPicked: (File) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            state.run {
                val file = Files.import(context, uri, uri.lastPathSegment)
                onPicked(file)
            }
        }
    }
    return remember {
        { launcher.launch(arrayOf("application/pdf")) }
    }
}

@Composable
fun rememberImagePicker(state: AppState, onPicked: (File) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            state.run {
                val file = Files.importImage(context, uri, uri.lastPathSegment)
                onPicked(file)
            }
        }
    }
    return remember {
        { launcher.launch(arrayOf("image/*")) }
    }
}

/** "Save a copy" through the system create-document dialog. */
@Composable
fun rememberSaver(state: AppState, suggested: String, onSaved: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) {
            state.run {
                val doc = state.doc ?: return@run
                Files.writeTo(context, uri, doc.current)
                onSaved(uri.lastPathSegment ?: suggested)
            }
        }
    }
    return remember {
        { launcher.launch(suggested) }
    }
}
