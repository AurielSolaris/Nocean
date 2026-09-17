package app.auriel.nocean.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreHoriz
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Note?>(null) }
    var headerHeight by remember { mutableStateOf(140.dp) }
    val gridState = rememberLazyStaggeredGridState()
    // Header height is measured after first layout (and changes with search); keep the list pinned to the top.
    LaunchedEffect(headerHeight) {
        if (gridState.firstVisibleItemIndex == 0) gridState.scrollToItem(0)
    }

    val visible by remember(notes) {
        derivedStateOf {
            if (query.isBlank()) notes
            else notes.filter { it.title.contains(query, true) || it.body.text.contains(query, true) }
        }
    }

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
                        onLongClick = { pendingDelete = note },
                    )
                }
            }
            AnimatedVisibility(
                visible = visible.isEmpty(),
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut(),
            ) {
                EmptyState(filtered = query.isNotBlank())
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
                        for (option in AppTheme.entries) {
                            DropdownMenuItem(
                                text = { Text("${option.label} theme") },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .background(option.colors(!option.forceLight && LocalGlass.current.dark).primary, CircleShape),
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
                SearchField(query, onChange = { query = it }, modifier = Modifier.padding(top = 12.dp, end = 8.dp))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(note: Note, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction)
            .glass(null, RoundedCornerShape(22.dp), tint = glass.cardTint)
            .combinedClickable(interaction, indication = null, onLongClick = onLongClick, onClick = onClick)
            .padding(16.dp),
    ) {
        if (note.title.isNotBlank()) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            Text(formatTime(note.updatedAt), style = MonoSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (note.mediaCount > 0) {
                Icon(Icons.Rounded.Image, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(" ${note.mediaCount}", style = MonoSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    Row(
        modifier.fillMaxWidth().glass(null, RoundedCornerShape(16.dp), tint = glass.cardTint).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Search notes", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
private fun EmptyState(filtered: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
        Icon(Icons.Rounded.EditNote, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        Spacer(Modifier.height(12.dp))
        Text(if (filtered) "No matches" else "A calm place for your thoughts", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            if (filtered) "TRY A DIFFERENT SEARCH" else "TAP NEW NOTE TO BEGIN",
            style = MonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
