package app.auriel.nocean.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.auriel.nocean.data.Note
import app.auriel.nocean.data.NoteRepository
import app.auriel.nocean.data.ZipBackup
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun NoteListScreen(repo: NoteRepository, onOpen: (String) -> Unit, onCreate: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()
    val notes by repo.notes.collectAsStateWithLifecycle()

    val prefs = remember(context) { context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchMode by rememberSaveable { mutableStateOf(NoteSearchMode.byName(prefs.getString("searchMode", null))) }
    var menuOpen by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Note?>(null) }
    var headerHeight by remember { mutableStateOf(140.dp) }
    val gridState = rememberLazyStaggeredGridState()
    // Header height is measured after first layout (and changes with search); keep the list pinned to the top.
    LaunchedEffect(headerHeight) {
        if (gridState.firstVisibleItemIndex == 0) gridState.scrollToItem(0)
    }

    val result by remember(notes) { derivedStateOf { searchNotes(notes, query, searchMode) } }
    val visible = result.notes

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            toast = runCatching {
                val count = context.contentResolver.openOutputStream(uri)!!.use { ZipBackup.export(repo, it) }
                "Exported $count ${if (count == 1) "note" else "notes"}"
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            toast = runCatching {
                val r = context.contentResolver.openInputStream(uri)!!.use { ZipBackup.import(repo, it) }
                buildString {
                    append("Imported ${r.notesImported} ${if (r.notesImported == 1) "note" else "notes"}")
                    if (r.notesSkipped > 0) append(" · ${r.notesSkipped} already up to date")
                }
            }.getOrElse { "Import failed: ${it.message}" }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            Aurora()
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(160.dp),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = headerHeight + 8.dp, bottom = 128.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
            ) {
                items(visible, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        modifier = Modifier.animateItem(),
                        onClick = { onOpen(note.id) },
                        onTogglePin = { repo.setPinned(note.id, !note.pinned) },
                        onDelete = { pendingDelete = note },
                    )
                }
            }
            AnimatedVisibility(
                visible = visible.isEmpty(),
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut(),
            ) {
                EmptyState(filtered = query.isNotBlank(), error = result.error)
            }
        }

        // Floating header
        Column(
            Modifier
                .fillMaxWidth()
                // Measure the full header, including status bar inset and padding.
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                .glass(hazeState, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .statusBarsPadding()
                .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nocean", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp))
                    Text(
                        "${notes.size} ${if (notes.size == 1) "NOTE" else "NOTES"} · OFFLINE",
                        style = MonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GlassIconButton(
                    if (searching) Icons.Rounded.Close else Icons.Rounded.Search,
                    "Search",
                    hazeState = null,
                ) {
                    searching = !searching
                    if (!searching) query = ""
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    GlassIconButton(Icons.Rounded.MoreHoriz, "More", hazeState = null) { menuOpen = true }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        val themes = LocalThemeController.current
                        val systemDark = isSystemInDarkTheme()
                        for (option in AppTheme.entries) {
                            DropdownMenuItem(
                                text = { Text("${option.label} theme") },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .background(option.colors(option.resolveDark(systemDark, themes.mode)).primary, CircleShape),
                                    )
                                },
                                trailingIcon = {
                                    if (themes.current == option) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                },
                                onClick = {
                                    menuOpen = false
                                    themes.select(option)
                                },
                            )
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ModePicker(themes)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        DropdownMenuItem(
                            text = { Text("Export to .zip") },
                            leadingIcon = { Icon(Icons.Rounded.Upload, null) },
                            onClick = {
                                menuOpen = false
                                exportLauncher.launch("nocean-backup-${LocalDate.now()}.zip")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Import from .zip") },
                            leadingIcon = { Icon(Icons.Rounded.Download, null) },
                            onClick = {
                                menuOpen = false
                                importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            },
                        )
                    }
                }
            }
            AnimatedVisibility(visible = searching) {
                SearchField(
                    query = query,
                    mode = searchMode,
                    error = result.error,
                    onChange = { query = it },
                    onCycleMode = {
                        searchMode = searchMode.next()
                        prefs.edit().putString("searchMode", searchMode.name).apply()
                    },
                    modifier = Modifier.padding(top = 12.dp, end = 8.dp),
                )
            }
        }

        // New note
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassToast(toast, hazeState, onShown = { toast = null }, modifier = Modifier.padding(bottom = 12.dp))
            NewNoteButton(hazeState, onCreate)
        }
    }

    pendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete note?") },
            text = { Text("“${note.title.ifBlank { "Untitled" }}” and its media will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { repo.delete(note.id); pendingDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

/**
 * Auto / Light / Dark segmented control. Only Ocean and Pepper render both modes, so under a
 * single-mode theme the row is greyed out, shows that theme's fixed mode and stops responding --
 * the info button explains why. The stored choice is untouched and returns with a dual-mode theme.
 */
@Composable
private fun ModePicker(themes: ThemeController) {
    val colors = MaterialTheme.colorScheme
    val enabled = themes.current.followsMode
    // A fixed theme shows its own mode as the active segment, so the row never contradicts the screen.
    val shown = when {
        themes.current.forceDark -> ThemeMode.DARK
        themes.current.forceLight -> ThemeMode.LIGHT
        else -> themes.mode
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("APPEARANCE", style = MonoSmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            AppearanceInfoButton(themes.current)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .alpha(if (enabled) 1f else 0.45f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.onSurface.copy(alpha = 0.07f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (option in ThemeMode.entries) {
                val selected = shown == option
                val interaction = remember { MutableInteractionSource() }
                val fill = when {
                    !selected -> Color.Transparent
                    enabled -> colors.primary
                    else -> colors.onSurface.copy(alpha = 0.22f)   // inert grey for a locked mode
                }
                Box(
                    Modifier
                        .then(if (enabled) Modifier.pressScale(interaction, 0.94f) else Modifier)
                        .clip(RoundedCornerShape(10.dp))
                        .background(fill)
                        .combinedClickable(
                            interaction,
                            indication = null,
                            enabled = enabled,
                            onClick = { themes.selectMode(option) },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected && enabled) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Tap for a short note on which themes honour the light/dark choice. */
@Composable
private fun AppearanceInfoButton(theme: AppTheme) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // Gold rather than the muted label grey: the icon has to look like something worth tapping.
    val gold = LocalGlass.current.hint
    var open by remember { mutableStateOf(false) }
    Box {
        Icon(
            Icons.Outlined.Info,
            "About appearance",
            Modifier
                .size(17.dp)
                .clip(CircleShape)
                .background(gold.copy(alpha = 0.16f))
                .clickable { open = !open },
            tint = gold,
        )
        if (open) {
            Popup(
                alignment = Alignment.TopStart,
                // Clears the segmented row below, so the callout never hides the control it describes.
                offset = with(density) { IntOffset(-(116.dp).roundToPx(), 62.dp.roundToPx()) },
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .width(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(1.dp, colors.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Text("Light and dark", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ocean and Pepper are drawn in both modes, so they follow this setting. " +
                            "Cherry is a light-only palette and Tokyo Night is dark-only, so they ignore it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (!theme.followsMode) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${theme.label.uppercase()} IS ALWAYS ${if (theme.forceDark) "DARK" else "LIGHT"}",
                            style = MonoSmall,
                            color = gold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    modifier: Modifier,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    var actionsOpen by remember { mutableStateOf(false) }
    Column(
        modifier
            .pressScale(interaction)
            .glass(null, RoundedCornerShape(22.dp), tint = if (note.pinned) glass.pinnedCardTint else glass.cardTint)
            .combinedClickable(interaction, indication = null, onLongClick = { actionsOpen = true }, onClick = onClick)
            .padding(16.dp),
    ) {
        NoteActionsMenu(
            expanded = actionsOpen,
            pinned = note.pinned,
            onDismiss = { actionsOpen = false },
            onTogglePin = {
                actionsOpen = false
                onTogglePin()
            },
            onDelete = {
                actionsOpen = false
                onDelete()
            },
        )
        if (note.title.isNotBlank()) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    note.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (note.pinned) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.PushPin,
                        "Pinned",
                        Modifier.size(14.dp).padding(top = 2.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (note.preview.isNotBlank()) {
            Text(
                note.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 7,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (note.pinned && note.title.isBlank()) {
                Icon(Icons.Rounded.PushPin, "Pinned", Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
            }
            Text(formatTime(note.updatedAt), style = MonoSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (note.mediaCount > 0) {
                Icon(Icons.Rounded.Image, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(" ${note.mediaCount}", style = MonoSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Long-press actions for a single card: pin to the top, or delete. */
@Composable
private fun NoteActionsMenu(
    expanded: Boolean,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        DropdownMenuItem(
            text = { Text(if (pinned) "Unpin" else "Pin to top") },
            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
            onClick = onTogglePin,
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = onDelete,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    mode: NoteSearchMode,
    error: String?,
    onChange: (String) -> Unit,
    onCycleMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    val colors = MaterialTheme.colorScheme
    val invalid = error != null
    // Opening search should put the caret in the field; there is nothing else to tap here.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier.fillMaxWidth().glass(null, RoundedCornerShape(16.dp), tint = glass.cardTint).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Search,
                null,
                Modifier.size(18.dp),
                tint = if (invalid) colors.error else colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(mode.hint, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onChange,
                    singleLine = true,
                    // A pattern reads far better in a monospace face.
                    textStyle = MaterialTheme.typography.bodyLarge.let {
                        it.copy(color = colors.onSurface, fontFamily = if (mode == NoteSearchMode.REGEX) Mono else it.fontFamily)
                    },
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Spacer(Modifier.width(8.dp))
            SearchModeChip(mode, onCycleMode)
        }
        AnimatedVisibility(visible = invalid) {
            Text(
                error.orEmpty().uppercase(),
                style = MonoSmall,
                color = colors.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 28.dp, top = 8.dp, end = 8.dp),
            )
        }
    }
}

/** Tap to cycle plain → fuzzy → regex; the badge shows which mode is live. */
@Composable
private fun SearchModeChip(mode: NoteSearchMode, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val active = mode != NoteSearchMode.PLAIN
    Row(
        Modifier
            .pressScale(interaction, 0.9f)
            .background(
                if (active) colors.primary.copy(alpha = 0.16f) else colors.onSurface.copy(alpha = 0.07f),
                RoundedCornerShape(10.dp),
            )
            .combinedClickable(interaction, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            mode.badge,
            style = MonoSmall.copy(fontSize = 12.sp),
            color = if (active) colors.primary else colors.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            mode.label.uppercase(),
            style = MonoSmall,
            color = if (active) colors.primary else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun NewNoteButton(hazeState: HazeState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressScale(interaction, 0.92f)
            .glass(hazeState, CircleShape, tint = colors.primary.copy(alpha = 0.78f))
            .combinedClickable(interaction, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("New note", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = colors.onPrimary)
    }
}

@Composable
private fun EmptyState(filtered: Boolean, error: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
        Icon(Icons.Rounded.EditNote, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        Spacer(Modifier.height(12.dp))
        val title = when {
            error != null -> "Incomplete pattern"
            filtered -> "No matches"
            else -> "A calm place for your thoughts"
        }
        val caption = when {
            error != null -> "KEEP TYPING, OR SWITCH SEARCH MODE"
            filtered -> "TRY A DIFFERENT SEARCH MODE"
            else -> "TAP NEW NOTE TO BEGIN"
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(caption, style = MonoSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val dayFormat = DateTimeFormatter.ofPattern("MMM d")
private val yearFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

fun formatTime(millis: Long): String {
    val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    return when {
        dt.toLocalDate() == today -> "TODAY ${dt.format(timeFormat)}"
        dt.year == today.year -> dt.format(dayFormat).uppercase()
        else -> dt.format(yearFormat).uppercase()
    }
}
