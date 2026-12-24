package com.anir.qirtas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.anir.qirtas.cli.Cli
import com.anir.qirtas.data.Files
import com.anir.qirtas.mcp.McpServer
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The desktop CLI, typed into the app. Closed interpreter: only the PDF commands exist. */
@Composable
fun ConsoleScreen(state: AppState) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<File?>(null) }
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf(Cli.help()) }
    var running by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    val picker = rememberFilePicker(state) { file -> target = file }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("cli_console"), onBack = { state.screen = Screen.Settings })

        Column(modifier = Modifier.padding(horizontal = Space.md)) {
            GroupCard {
                SettingRow(
                    title = state.t("target_file"),
                    subtitle = target?.name ?: state.t("select_pdf"),
                    onClick = { picker() },
                ) { Chevron() }
            }
            Spacer(Modifier.height(Space.sm))
            Field(state.t("cli_command"), input, { input = it })
            Spacer(Modifier.height(Space.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                PrimaryButton(state.t("run"), modifier = Modifier.weight(1f), enabled = input.isNotBlank() && !running) {
                    val command = input
                    history.add(0, command)
                    running = true
                    scope.launch {
                        val result = withTimeoutOrNull(120_000) {
                            withContext(Dispatchers.IO) {
                                Cli.run(command, target, Files.cacheDir(context, "cli"))
                            }
                        }
                        running = false
                        output = if (result == null) {
                            state.t("error_prefix") + state.t("cli_timeout")
                        } else {
                            (if (result.ok) "" else state.t("error_prefix")) + result.output
                        }
                    }
                }
                GhostButton(state.t("clear"), modifier = Modifier.weight(1f)) {
                    output = ""
                    input = ""
                }
            }
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(Space.sm))
                Text(state.t("history"), color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                LazyColumn(modifier = Modifier.height(76.dp)) {
                    items(history) { entry ->
                        Text(
                            text = entry,
                            color = palette.text,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { input = entry }
                                .padding(vertical = 3.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Space.sm))
        Text(
            text = output,
            color = palette.text,
            // Command output is always left to right, even in an Arabic interface.
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            ),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Space.md)
                .verticalScroll(rememberScrollState()),
        )
    }
}

/** Switch for the local MCP server, with the token it needs and who is connected. */
@Composable
fun McpScreen(state: AppState) {
    val palette = LocalPalette.current
    var portText by remember { mutableStateOf(McpServer.port.toString()) }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("mcp_server"), onBack = { state.screen = Screen.Settings })
        LazyColumn(contentPadding = PaddingValues(Space.md)) {
            item {
                GroupCard {
                    SettingRow(
                        title = state.t("mcp_enable"),
                        subtitle = if (McpServer.running) "${state.t("mcp_on")} :${McpServer.port}" else state.t("mcp_off"),
                    ) {
                        Switch(
                            checked = McpServer.running,
                            onCheckedChange = { on ->
                                if (on) {
                                    val port = portText.toIntOrNull() ?: 8791
                                    val error = McpServer.start(port)
                                    if (error != null) state.error = error
                                } else {
                                    McpServer.stop()
                                }
                            },
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    SettingRow(title = state.t("mcp_port"), subtitle = state.t("mcp_port_hint")) {
                        Text(portText, color = palette.muted)
                    }
                    Box(modifier = Modifier.padding(horizontal = Space.lg)) {
                        Field(state.t("mcp_port"), portText, { portText = it.filter { c -> c.isDigit() } }, numeric = true)
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    SettingRow(title = state.t("mcp_token"), subtitle = McpServer.token.ifBlank { state.t("mcp_token_hint") }) {
                        GhostButton(state.t("mcp_regenerate")) { McpServer.regenerateToken() }
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    SettingRow(title = state.t("mcp_clients"), subtitle = "${McpServer.clients.size}") {}
                    McpServer.clients.forEach { client ->
                        Text(
                            text = client.substringBefore(" — "),
                            color = palette.muted,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Space.lg, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(Space.sm))
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    Text(
                        text = state.t("mcp_warning"),
                        color = palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(Space.lg),
                    )
                }
            }
            item {
                Spacer(Modifier.height(Space.sm))
                GroupCard {
                    Text(
                        text = "${McpServer.TOOLS.size} ${state.t("tools_list")}" + McpServer.TOOLS.joinToString(", "),
                        color = palette.muted,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(Space.lg),
                    )
                }
            }
        }
    }
}
