package com.anir.qirtas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One shape and one height for every button in the app. */
val ButtonShape = RoundedCornerShape(11.dp)
val ButtonHeight = 44.dp
/** One height for every single-line control: search field, chips, segmented control. */
val ControlHeight = 44.dp
/** One height for every tappable settings row. */
val RowHeight = 56.dp

@Composable
fun AppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: RowScopeContent = {},
) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .height(56.dp)
            .padding(horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("backButton")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = palette.text)
            }
        } else {
            Spacer(Modifier.width(Space.sm))
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

typealias RowScopeContent = @Composable androidx.compose.foundation.layout.RowScope.() -> Unit

@Composable
fun SectionLabel(text: String, trailing: String? = null) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Space.lg, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(text = trailing, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = palette.muted)
        }
    }
}

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.line), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(Space.md),
        content = content,
    )
}

@Composable
fun ToolTile(icon: ImageVector, title: String, tag: String? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.line), shape)
            .clickable { onClick() }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = Space.xs, vertical = Space.sm),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(palette.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(Space.xs + 2.dp))
        Text(
            text = title,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            color = palette.text,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = ButtonShape
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = ButtonHeight)
            .clip(shape)
            .background(if (enabled) palette.accent else palette.cardHigh)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = Space.lg, vertical = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) palette.onAccent else palette.muted,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, tint: Color? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = ButtonShape
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = ButtonHeight)
            .clip(shape)
            .border(BorderStroke(1.dp, palette.line), shape)
            .clickable { onClick() }
            .padding(horizontal = Space.md, vertical = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = tint ?: palette.text,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    numeric: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    tag: String? = null,
) {
    val palette = LocalPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.xxs)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    )
}

@Composable
fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val palette = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (id, label) ->
            val active = id == selected
            val shape = ButtonShape
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(ControlHeight)
                    .clip(shape)
                    .background(if (active) palette.accent.copy(alpha = 0.16f) else palette.card)
                    .border(BorderStroke(1.dp, if (active) palette.accent else palette.line), shape)
                    .clickable { onSelect(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                    color = if (active) palette.accent else palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, suffix: String = "") {
    val palette = LocalPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = Space.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${value.toInt()}$suffix", color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun ToolDialog(title: String, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .imePadding()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface)
                .border(BorderStroke(1.dp, palette.line), RoundedCornerShape(18.dp))
                .padding(Space.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    color = palette.text,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.muted)
                }
            }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

@Composable
fun BusyOverlay(busy: Boolean) {
    if (!busy) return
    val palette = LocalPalette.current
    Box(
        modifier = Modifier.fillMaxSize().background(palette.bg.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = palette.accent)
    }
}

@Composable
fun MessageBar(text: String, isError: Boolean, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isError) palette.accent.copy(alpha = 0.18f) else palette.cardHigh)
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = if (isError) palette.accent else palette.text,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onDismiss) { Text("×", color = palette.muted) }
    }
}

@Composable
fun EmptyState(text: String, action: (@Composable () -> Unit)? = null) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = palette.muted, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        if (action != null) {
            Spacer(Modifier.height(Space.md))
            action()
        }
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RowHeight)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.muted,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(Space.sm))
        trailing()
    }
}

@Composable
fun Chevron() {
    val palette = LocalPalette.current
    // Auto-mirrored: points to the trailing edge, which is the left in Arabic.
    Icon(
        Icons.AutoMirrored.Rounded.ArrowForward,
        contentDescription = null,
        tint = palette.muted,
        modifier = Modifier.size(15.dp),
    )
}

@Composable
fun GroupCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.line), shape),
        content = content,
    )
}
