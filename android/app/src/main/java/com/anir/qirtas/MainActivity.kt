package com.anir.qirtas

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.anir.qirtas.data.Files
import com.anir.qirtas.ui.AllToolsScreen
import com.anir.qirtas.ui.AppState
import com.anir.qirtas.ui.FormTool
import com.anir.qirtas.ui.HomeScreen
import com.anir.qirtas.ui.LocalLang
import com.anir.qirtas.ui.LocalPalette
import com.anir.qirtas.ui.OrganizeScreen
import com.anir.qirtas.ui.QirtasTheme
import com.anir.qirtas.ui.Screen
import com.anir.qirtas.ui.SettingsScreen
import com.anir.qirtas.ui.SpacesScreen
import com.anir.qirtas.ui.StudioScreen
import com.anir.qirtas.ui.BusyOverlay
import com.anir.qirtas.ui.MessageBar

class MainActivity : ComponentActivity() {

    private lateinit var state: AppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(this)
        handleIntent(intent)
        setContent {
            QirtasTheme(paperTheme = state.paper) {
                val direction = if (state.lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction, LocalLang provides state.lang) {
                    Root(state)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra("open_path")?.let { path ->
            if (java.io.File(path).exists()) {
                state.openPath(path)
                return
            }
        }
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri != null) state.open(uri, uri.lastPathSegment)
    }
}

@Composable
internal fun Root(state: AppState) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .safeDrawingPadding(),
    ) {
        var activeTool by remember { mutableStateOf<String?>(null) }
        val openPicker = com.anir.qirtas.ui.rememberFilePicker(state) { file ->
            state.openNew(file, Files.displayName(file))
        }

        val placement = mapOf(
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
        androidx.activity.compose.BackHandler(enabled = activeTool != null || state.screen != Screen.Home) {
            when {
                activeTool != null -> activeTool = null
                state.screen == Screen.Studio -> state.screen = state.origin
                else -> state.screen = Screen.Home
            }
        }

        val openTool: (String) -> Unit = { id ->
            val mode = placement[id]
            if (mode != null && state.doc != null) {
                state.pendingMode = mode
                state.screen = Screen.Studio
            } else if (mode != null) {
                state.error = state.t("no_document")
            } else {
                activeTool = id
            }
        }

        when (state.screen) {
            Screen.Home -> HomeScreen(
                state = state,
                onOpen = { openPicker() },
                onTool = openTool,
            )
            Screen.Tools -> AllToolsScreen(state = state, onTool = { id -> activeTool = id })
            Screen.Studio -> StudioScreen(state = state, onTool = { id -> activeTool = id })
            Screen.Organize -> OrganizeScreen(state = state)
            Screen.Spaces -> SpacesScreen(state = state)
            Screen.Settings -> SettingsScreen(state = state)
            Screen.Console -> com.anir.qirtas.ui.ConsoleScreen(state = state)
            Screen.Mcp -> com.anir.qirtas.ui.McpScreen(state = state)
            Screen.About -> SettingsScreen(state = state)
        }

        activeTool?.let { tool ->
            FormTool(state = state, toolId = tool, onClose = { activeTool = null })
        }

        val message = state.error ?: state.message
        if (message != null) {
            MessageBar(
                text = message,
                isError = state.error != null,
                onDismiss = { state.dismissMessage() },
            )
        }

        BusyOverlay(busy = state.busy)
    }
}
