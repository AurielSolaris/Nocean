package app.auriel.nocean.ui

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.auriel.nocean.data.MEDIA_CHAR
import app.auriel.nocean.EditorDraft
import app.auriel.nocean.data.Note
import app.auriel.nocean.data.NoteRepository
import app.auriel.nocean.data.RichBody
import app.auriel.nocean.editor.MediaSpan
import app.auriel.nocean.editor.NoteFonts
import app.auriel.nocean.editor.RichEditText
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tray { NONE, FONTS, MEDIA }

@Composable
fun EditorScreen(repo: NoteRepository, noteId: String, draft: EditorDraft, focusOnOpen: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlass.current

    val settings = remember { NoteSettings.read(context.getSharedPreferences("settings", 0)) }
    var confirmSave by remember { mutableStateOf(false) }
    val initial = remember(noteId) { draft.note?.takeIf { it.id == noteId } ?: repo.get(noteId) }
    val createdAt = remember(noteId) { initial?.createdAt ?: System.currentTimeMillis() }
    var title by remember(noteId) { mutableStateOf(initial?.title.orEmpty()) }
    var edits by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf(RichEditText.FormatState()) }
    var tray by remember { mutableStateOf(Tray.NONE) }
    var viewing by remember { mutableStateOf<MediaSpan?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var showInfo by remember { mutableStateOf(false) }

    val editor = remember(noteId) {
        RichEditText(context).apply {
            resolveMediaFile = repo::mediaFile
            setBody(initial?.body ?: RichBody())
            onUserEdit = { edits++ }
            onFormatStateChanged = { format = it }
            onMediaClick = { viewing = it }
        }
    }

    fun persist() {
        if (deleted) return
        val body = editor.body()
        val existing = repo.get(noteId)
        if (title.isBlank() && body.text.isBlank()) {
            if (existing != null) repo.moveToTrash(noteId)
            return
        }
        if (existing != null && existing.deletedAt == null && existing.title == title && existing.body == body) return
        // pinned is owned by the list screen, so carry the existing value through an edit.
        repo.save(Note(noteId, title, body, createdAt, System.currentTimeMillis(), pinned = existing?.pinned == true))
    }

    fun leave() {
        draft.note = null
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(editor.windowToken, 0)
        onClose()
    }

    fun close() {
        if (settings.prompt) {
            if (hasChanges(repo.get(noteId), title, editor.body())) {
                confirmSave = true
                return
            }
        } else persist()
        leave()
    }

    if (settings.prompt) {
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (!deleted) draft.note = Note(noteId, title, editor.body(), createdAt, createdAt)
        }
    } else {
        LaunchedEffect(edits) {
            if (edits > 0) {
                delay(600)
                persist()
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { persist() }
        DisposableEffect(Unit) { onDispose { persist() } }
    }
    BackHandler(enabled = viewing == null && !showInfo) {
        if (tray != Tray.NONE) tray = Tray.NONE else close()
    }
    LaunchedEffect(Unit) {
        if (focusOnOpen) {
            delay(350) // let the open transition settle first
            editor.requestFocus()
            context.getSystemService(InputMethodManager::class.java)?.showSoftInput(editor, 0)
        }
    }

    fun onPicked(uri: Uri?) {
        uri ?: return
        tray = Tray.NONE
        scope.launch {
            val media = repo.importMedia(context, uri)
            if (media == null) toast = "That file type isn't supported"
            else {
                editor.requestFocus()
                editor.insertMedia(media.kind, media.fileName, media.displayName)
            }
        }
    }
    val visualPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { onPicked(it) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked(it) }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            Aurora()
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                Spacer(Modifier.height(64.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    if (title.isEmpty()) {
                        Text("Title", style = MaterialTheme.typography.headlineMedium.copy(fontSize = (settings.textSize + 11).sp), color = colors.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it; edits++ },
                        textStyle = MaterialTheme.typography.headlineMedium.copy(color = colors.onSurface, fontSize = (settings.textSize + 11).sp),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    "EDITED ${formatTime(repo.get(noteId)?.updatedAt ?: createdAt)}",
                    style = MonoSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 4.dp),
                )
                AndroidView(
                    factory = { editor },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    update = { view ->
                        val dp = view.resources.displayMetrics.density
                        view.setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), (120 * dp).toInt())
                        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.textSize.toFloat())
                        // Fixed extra spacing (not a multiplier) so tall inline images don't get padded above.
                        view.setLineSpacing(6 * dp, 1f)
                        view.setTextColor(colors.onSurface.toArgb())
                        view.setHintTextColor(colors.onSurfaceVariant.copy(alpha = 0.6f).toArgb())
                        view.highlightColor = colors.secondary.copy(alpha = 0.30f).toArgb()
                        view.hint = "Start writing…"
                        view.textCursorDrawable = GradientDrawable().apply {
                            setColor(colors.primary.toArgb())
                            setSize((2 * dp).toInt(), 0)
                        }
                        view.darkMedia = glass.dark
                        view.mediaAccent = colors.primary.toArgb()
                    },
                )
            }
        }

        // Top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", hazeState) { close() }
            Spacer(Modifier.weight(1f))
            GlassIconButton(Icons.Rounded.IosShare, "Share note", hazeState, tint = glass.success) {
                val text = editor.text?.toString().orEmpty().replace(MEDIA_CHAR.toString(), "").trim()
                if (title.isBlank() && text.isEmpty()) {
                    toast = "Nothing to share yet"
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, listOf(title.trim(), text).filter { it.isNotEmpty() }.joinToString("\n\n"))
                    }
                    context.startActivity(Intent.createChooser(send, "Share note"))
                }
            }
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Rounded.Info, "Note info", hazeState) {
                if (!settings.prompt) persist()
                showInfo = true
            }
            Spacer(Modifier.width(8.dp))
            // Destructive: tinted with the error color and always confirmed first.
            GlassIconButton(Icons.Rounded.DeleteOutline, "Move to Trash", hazeState, tint = colors.error) { confirmDelete = true }
        }

        // Formatting toolbar, riding above the keyboard
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassToast(toast, hazeState, onShown = { toast = null }, modifier = Modifier.padding(bottom = 10.dp))
            AnimatedVisibility(
                visible = tray == Tray.FONTS,
                enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                FontTray(hazeState, format.fontId) { editor.setFont(it) }
            }
            AnimatedVisibility(
                visible = tray == Tray.MEDIA,
                enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                MediaTray(
                    hazeState,
                    onImage = { visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onVideo = { visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    onAudio = { audioPicker.launch(arrayOf("audio/*")) },
                )
            }
            Row(
                Modifier
                    .glass(hazeState, CircleShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (level in 1..3) {
                    ToolToggle(format.heading == level, { editor.toggleHeading(level) }) {
                        Text("H$level", fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                Divider()
                ToolToggle(format.bold, { editor.toggleBold() }) { Icon(Icons.Rounded.FormatBold, "Bold") }
                ToolToggle(format.italic, { editor.toggleItalic() }) { Icon(Icons.Rounded.FormatItalic, "Italic") }
                Divider()
                FontButton(format.fontId, open = tray == Tray.FONTS) { tray = if (tray == Tray.FONTS) Tray.NONE else Tray.FONTS }
                ToolToggle(tray == Tray.MEDIA, { tray = if (tray == Tray.MEDIA) Tray.NONE else Tray.MEDIA }) {
                    Icon(Icons.Rounded.AddPhotoAlternate, "Insert media")
                }
            }
        }

        AnimatedVisibility(
            visible = showInfo,
            enter = slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 400f)) { it / 3 } + fadeIn(),
            exit = slideOutHorizontally { it / 3 } + fadeOut(),
        ) {
            val snapshot = remember { editor.body() }
            InfoScreen(
                repo = repo,
                title = title,
                body = snapshot,
                createdAt = createdAt,
                updatedAt = repo.get(noteId)?.updatedAt ?: createdAt,
                onBack = { showInfo = false },
            )
        }
    }

    viewing?.let { span ->
        MediaViewer(
            span = span,
            file = repo.mediaFile(span.fileName),
            onDismiss = { viewing = null },
            onRemove = {
                editor.removeMedia(span)
                viewing = null
            },
        )
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Save changes?") },
            text = { Text(if (title.isBlank() && editor.body().text.isBlank())
                "Saving an empty note moves the previous version to Trash."
                else "Discarding will lose your changes to this note.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSave = false
                    persist()
                    leave()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmSave = false
                    leave()
                }) { Text("Discard", color = colors.error) }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Move to Trash?") },
            text = { Text("You can restore this note and its media from Trash.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    persist()
                    deleted = true
                    repo.moveToTrash(noteId)
                    leave()
                }) { Text("Move to Trash", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            shape = RoundedCornerShape(28.dp),
            containerColor = colors.surfaceContainerHigh,
        )
    }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)),
    )
}

private fun familyFor(fontId: String): FontFamily =
    NoteFonts.byId(fontId)?.res?.let { FontFamily(Font(it)) } ?: FontFamily.Default

@Composable
private fun FontButton(fontId: String, open: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val font = NoteFonts.byId(fontId) ?: NoteFonts.all.first()
    Row(
        Modifier
            .pressScale(interaction, 0.92f)
            .height(42.dp)
            .clip(CircleShape)
            .background(if (open) colors.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Aa", fontFamily = familyFor(font.id), fontSize = 17.sp, color = colors.onSurface)
        Spacer(Modifier.width(6.dp))
        Text(font.label, style = MonoSmall, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun FontTray(hazeState: HazeState, selected: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(bottom = 10.dp)
            .glass(hazeState, RoundedCornerShape(24.dp))
            .horizontalScroll(rememberScrollState())
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (font in NoteFonts.all) {
            val active = font.id == selected
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .pressScale(interaction, 0.92f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(interaction, indication = null) { onSelect(font.id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Aa", fontFamily = familyFor(font.id), fontSize = 22.sp, color = if (active) colors.primary else colors.onSurface)
                Text(font.label, style = MonoSmall.copy(fontSize = 10.sp), color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MediaTray(hazeState: HazeState, onImage: () -> Unit, onVideo: () -> Unit, onAudio: () -> Unit) {
    Row(
        Modifier.padding(bottom = 10.dp).glass(hazeState, RoundedCornerShape(24.dp)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MediaChoice(Icons.Rounded.Image, "Image", onImage)
        MediaChoice(Icons.Rounded.Movie, "Video", onVideo)
        MediaChoice(Icons.Rounded.AudioFile, "Audio", onAudio)
    }
}

@Composable
private fun MediaChoice(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressScale(interaction, 0.92f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
