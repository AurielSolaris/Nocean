package app.auriel.nocean.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.auriel.nocean.BuildConfig
import app.auriel.nocean.data.NoteRepository
import app.auriel.nocean.data.ZipBackup
import app.auriel.nocean.data.scheduleBackups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(repo: NoteRepository, settings: NoteSettings, change: (NoteSettings) -> Unit, back: () -> Unit) {
    BackHandler(onBack = back)
    val themes = LocalThemeController.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to notes", null, onClick = back)
            Spacer(Modifier.width(12.dp))
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Section("Appearance") {
                Choice("View", if (settings.list) "List" else "Grid", listOf("Grid", "List"), { it }) {
                    change(settings.copy(list = it == "List"))
                }
                RangeSetting("Text size", settings.textSize, 13..25, " sp") { change(settings.copy(textSize = it)) }
                Choice("Card dates", settings.date, CardDate.entries, { it.label }) { change(settings.copy(date = it)) }
                Choice("Theme", themes.current, AppTheme.entries, { it.label }, themes.select)
                ModePicker(themes)
            }
            Section("Behaviour") {
                Toggle("Ask before saving", settings.prompt) { change(settings.copy(prompt = it)) }
                Hint(if (settings.prompt) "Choose Save or Discard when you leave a note. Unsaved edits can be lost if Android closes the app."
                     else "Changes save automatically as you type.")
                Choice("Sort notes", settings.order, NoteOrder.entries, { it.label }) { change(settings.copy(order = it)) }
                Hint("Pinned notes always appear first.")
            }
            Section("Content density") {
                RangeSetting("Title lines", settings.titleLines, 1..5) { change(settings.copy(titleLines = it)) }
                Toggle("Show preview lines", settings.showPreviewLines) { change(settings.copy(showPreviewLines = it)) }
                RangeSetting("Preview lines", settings.previewLines, 1..15, enabled = settings.showPreviewLines) { change(settings.copy(previewLines = it)) }
            }
            Section("Backup") { BackupSettings(repo) }
            Section("About") {
                val context = LocalContext.current
                val project = "https://github.com/AurielSolaris/Nocean"
                var showUrl by remember { mutableStateOf(false) }
                Text("Nocean ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Hint("© 2026 Auriel · MIT License")
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(project)))
                    } catch (_: ActivityNotFoundException) {
                        showUrl = true
                    }
                }) { Text("View on GitHub") }
                if (showUrl) Hint(project)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass(null, RoundedCornerShape(22.dp), tint = LocalGlass.current.cardTint)
        .padding(18.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = change)
    }
}

@Composable
private fun <T> Choice(label: String, value: T, options: List<T>, name: (T) -> String, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { open = true },
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Box(Modifier.weight(1.4f), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name(value), Modifier.weight(1f, fill = false), color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (option in options) {
                    DropdownMenuItem(
                        text = { Text(name(option)) },
                        trailingIcon = { if (option == value) Icon(Icons.Rounded.Check, null) },
                        onClick = { open = false; change(option) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RangeSetting(
    label: String,
    value: Int,
    range: IntRange,
    suffix: String = "",
    enabled: Boolean = true,
    change: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, Modifier.weight(1f))
        Text("$value$suffix", color = MaterialTheme.colorScheme.primary)
    }

    Slider(
        value = value.toFloat(),
        onValueChange = { change(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = range.last - range.first - 1,
        enabled = enabled
    )
}

@Composable
private fun BackupSettings(repo: NoteRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            toast = runCatching {
                val count = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use { ZipBackup.export(repo, it) }
                }
                "Exported $count ${if (count == 1) "note" else "notes"}"
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            toast = runCatching {
                val r = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { ZipBackup.import(repo, it) }
                }
                buildString {
                    append("Imported ${r.notesImported} ${if (r.notesImported == 1) "note" else "notes"}")
                    if (r.notesSkipped > 0) append(" · ${r.notesSkipped} already up to date")
                }
            }.getOrElse { "Import failed: ${it.message}" }
        }
    }

    val prefs = remember(context) { context.getSharedPreferences("backups", Context.MODE_PRIVATE) }
    var folder by remember { mutableStateOf(prefs.getString("folder", null)) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    var hours by remember { mutableIntStateOf(prefs.getInt("hours", 24)) }
    var keep by remember { mutableIntStateOf(prefs.getInt("keep", 5)) }
    var last by remember { mutableLongStateOf(prefs.getLong("lastBackup", 0)) }
    var error by remember { mutableStateOf(prefs.getString("error", null)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ ->
            last = p.getLong("lastBackup", 0)
            error = p.getString("error", null)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun schedule(on: Boolean) {
        enabled = on
        prefs.edit().putBoolean("enabled", on).putInt("hours", hours).apply()
        scheduleBackups(context, on, hours)
    }
    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
            val previous = folder
            folder = uri.toString()
            prefs.edit().putString("folder", folder).remove("lastBackup").remove("error").apply()
            schedule(true)
            if (previous != null && previous != folder) {
                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(previous), flags) }
            }
        } catch (_: SecurityException) {
            toast = "Folder access denied. Choose another folder."
        }
    }
    Row {
        TextButton(onClick = { exportLauncher.launch("nocean-backup-${LocalDate.now()}.zip") }) { Text("Export ZIP") }
        TextButton(onClick = {
            importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }) { Text("Import ZIP") }
    }
    toast?.let { Hint(it) }
    Hint("Backups include notes and media. Trash is excluded.")
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Toggle("Automatic backups", enabled) {
        if (it && folder == null) chooseFolder.launch(null) else schedule(it)
    }
    if (enabled) {
        folder?.let {
            Hint(DocumentsContract.getTreeDocumentId(Uri.parse(it)))
            TextButton(onClick = { chooseFolder.launch(Uri.parse(it)) }) { Text("Change folder") }
        }
        Choice("Frequency", hours, listOf(6, 12, 24, 168), {
            when (it) { 24 -> "Daily"; 168 -> "Weekly"; else -> "Every $it hours" }
        }) { hours = it; schedule(true) }
        RangeSetting("Backups to keep", keep, 1..30) {
            keep = it
            prefs.edit().putInt("keep", it).apply()
        }
        Hint("Android schedules backups in the background. Older automatic backups in this folder are removed after a successful backup.")
        if (last > 0) Hint("Last backup · ${formatTime(last)}")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
