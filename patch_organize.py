import io

p = '/workspace/qirtas/android/app/src/main/java/com/anir/qirtas/ui/Organize.kt'
s = io.open(p, encoding='utf-8').read()

# ---- imports ----
s = s.replace('import androidx.compose.foundation.clickable\n',
              'import androidx.compose.foundation.clickable\nimport androidx.compose.foundation.combinedClickable\n', 1)
s = s.replace('import androidx.compose.material3.Text\n',
              'import androidx.compose.material.icons.Icons\n'
              'import androidx.compose.material.icons.rounded.CheckCircle\n'
              'import androidx.compose.material.icons.rounded.MenuBook\n'
              'import androidx.compose.material.icons.rounded.RadioButtonUnchecked\n'
              'import androidx.compose.material3.Icon\n'
              'import androidx.compose.material3.IconButton\n'
              'import androidx.compose.material3.Text\n', 1)
s = s.replace('import androidx.compose.foundation.lazy.grid.itemsIndexed\n',
              'import androidx.compose.foundation.lazy.grid.itemsIndexed\nimport androidx.compose.foundation.lazy.grid.rememberLazyGridState\n', 1)

# ---- state for the jump dialog and the grid position ----
old = '''    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("organize"), onBack = { state.screen = Screen.Studio }) {
            Text(
                text = "${selection().size}/${order.size}",
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                modifier = Modifier.testTag("organizeCount"),
            )
        }'''
new = '''    var jumpOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        AppBar(title = state.t("organize"), onBack = { state.screen = Screen.Studio }) {
            Text(
                text = "${state.page}/${order.size}" + if (selection().isNotEmpty()) " · ${selection().size}" else "",
                color = palette.muted,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                modifier = Modifier.testTag("organizeCount"),
            )
            IconButton(
                onClick = { jumpOpen = true },
                modifier = Modifier.testTag("organizeJump"),
            ) {
                Icon(Icons.Rounded.MenuBook, contentDescription = state.t("jump_page"), tint = palette.text)
            }
        }'''
assert old in s
s = s.replace(old, new, 1)

# ---- delete button matches the other actions; destructive is marked in the confirm dialog ----
old = 'GhostButton(state.t("delete_page"), Modifier.weight(1f), tint = palette.accent) { confirmDelete = true }'
new = 'GhostButton(state.t("delete_page"), Modifier.weight(1f)) { confirmDelete = true }'
assert old in s
s = s.replace(old, new, 1)

# ---- grid: tap opens the page, long press selects, a check box toggles selection ----
old = '''            itemsIndexed(order) { index, page ->
                val isSelected = selected[page] == true
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .testTag("page_$page")
                        .clip(shape)
                        .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.card)
                        .border(1.dp, if (isSelected) palette.accent else palette.line, shape)
                        .clickable {
                            if (selected[page] == true) selected.remove(page) else selected[page] = true
                        }'''
new = '''            itemsIndexed(order) { index, page ->
                val isSelected = selected[page] == true
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .testTag("page_$page")
                        .clip(shape)
                        .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.card)
                        .border(1.dp, if (isSelected) palette.accent else palette.line, shape)
                        .combinedClickable(
                            onClick = {
                                // A tap opens that page in the viewer.
                                state.page = page
                                state.screen = Screen.Studio
                            },
                            onLongClick = {
                                if (selected[page] == true) selected.remove(page) else selected[page] = true
                            },
                        )'''
assert old in s
s = s.replace(old, new, 1)

old = '''                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.74f).clip(RoundedCornerShape(6.dp)).background(palette.cardHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = thumbs[page]
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }'''
new = '''                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.74f).clip(RoundedCornerShape(6.dp)).background(palette.cardHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = thumbs[page]
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            IconButton(
                                onClick = {
                                    if (selected[page] == true) selected.remove(page) else selected[page] = true
                                },
                                modifier = Modifier.size(30.dp).testTag("select_$page"),
                            ) {
                                Icon(
                                    if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = state.t("select_page"),
                                    tint = if (isSelected) palette.accent else palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }'''
assert old in s
s = s.replace(old, new, 1)

# ---- grid state + jump dialog ----
old = '''            modifier = Modifier.fillMaxSize().testTag("pagesGrid"),
        ) {'''
new = '''            state = gridState,
            modifier = Modifier.fillMaxSize().testTag("pagesGrid"),
        ) {'''
assert old in s
s = s.replace(old, new, 1)

old = '''    if (confirmDelete) {'''
new = '''    if (jumpOpen) {
        var value by remember { mutableStateOf(state.page.toString()) }
        ToolDialog(title = state.t("jump_page"), onDismiss = { jumpOpen = false }) {
            Field("${state.t("page")} 1–${order.size}", value, { input -> value = input.filter { it.isDigit() } }, numeric = true, tag = "organizeJumpField")
            Spacer(Modifier.height(Space.sm))
            PrimaryButton(state.t("apply"), modifier = Modifier.testTag("organizeJumpApply")) {
                val target = value.toIntOrNull()
                if (target != null) {
                    val page = target.coerceIn(1, order.size)
                    state.page = page
                    jumpOpen = false
                    scope.launch { gridState.animateScrollToItem((page - 1).coerceAtLeast(0)) }
                } else {
                    jumpOpen = false
                }
            }
        }
    }

    if (confirmDelete) {'''
assert old in s
s = s.replace(old, new, 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('organize patched')
