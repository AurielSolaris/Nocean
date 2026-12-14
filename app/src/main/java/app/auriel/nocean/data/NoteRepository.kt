package app.auriel.nocean.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Offline storage: each note is a JSON file in filesDir/notes, media files live in filesDir/media.
 * The in-memory list is the source of truth for the UI and is written through to disk.
 */
class NoteRepository internal constructor(filesDir: File) {

    private val notesDir = File(filesDir, "notes").apply { mkdirs() }
    private val mediaDir = File(filesDir, "media").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val diskLock = Mutex()

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            val onDisk = notesDir.listFiles { f -> f.extension == "json" }.orEmpty()
                .mapNotNull { runCatching { json.decodeFromString(Note.serializer(), it.readText()) }.getOrNull() }
            _notes.update { current ->
                // Keep anything saved in memory before loading finished.
                val ids = current.map { it.id }.toSet()
                (current + onDisk.filterNot { it.id in ids }).sortedWith(listOrder)
            }
            _loaded.value = true
            collectUnusedMedia()
        }
    }

    fun get(id: String): Note? = _notes.value.firstOrNull { it.id == id }

    /** Updates memory immediately and persists in the background. */
    fun save(note: Note): Job {
        _notes.update { list -> (list.filterNot { it.id == note.id } + note).sortedWith(listOrder) }
        return scope.launch {
            diskLock.withLock {
                // A newer edit, trash action or restore may already have superseded this save.
                if (get(note.id) == note) writeNote(note)
            }
        }
    }

    /** Toggles the pin without touching updatedAt, so pinning never reorders the note by date. */
    fun setPinned(id: String, pinned: Boolean) {
        val note = get(id) ?: return
        if (note.pinned == pinned) return
        save(note.copy(pinned = pinned))
    }

    fun moveToTrash(id: String): Job? {
        val note = get(id) ?: return null
        if (note.deletedAt != null) return null
        return save(note.copy(deletedAt = System.currentTimeMillis()))
    }

    fun restore(id: String) {
        val note = get(id) ?: return
        if (note.deletedAt != null) save(note.copy(deletedAt = null))
    }

    fun deleteForever(id: String) = scope.launch {
        diskLock.withLock {
            val removed = get(id) ?: return@withLock
            if (removed.deletedAt == null) return@withLock
            val file = File(notesDir, "$id.json")
            if (file.exists() && !file.delete()) return@withLock
            _notes.update { list -> list.filterNot { it.id == id } }
            val stillUsed = _notes.value.flatMap { it.mediaFiles() }.toSet()
            removed.mediaFiles().filterNot { it in stillUsed }.forEach { mediaFile(it).delete() }
        }
    }

    fun mediaFile(name: String) = File(mediaDir, File(name).name)

    /** Copies a picked file into private storage. */
    suspend fun importMedia(context: Context, uri: Uri): ImportedMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        val kind = MediaKind.fromMime(mime) ?: return@withContext null
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: kind.typeName
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?: displayName.substringAfterLast('.', "bin")
        val name = "${UUID.randomUUID()}.$ext"
        val input = resolver.openInputStream(uri) ?: return@withContext null
        input.use { src -> File(mediaDir, name).outputStream().use { src.copyTo(it) } }
        ImportedMedia(name, displayName, kind)
    }

    /** Merges notes from a backup; a note replaces an existing one only if it is newer. */
    internal suspend fun mergeImported(imported: List<Note>): Int = diskLock.withLock {
        var count = 0
        for (note in imported) {
            val existing = get(note.id)
            if (existing != null && (existing.deletedAt != null || existing.updatedAt >= note.updatedAt)) continue
            _notes.update { list -> list.filterNot { it.id == note.id } + note }
            writeNote(note)
            count++
        }
        _notes.update { list -> list.sortedWith(listOrder) }
        count
    }

    internal suspend fun <T> withDiskLock(block: suspend () -> T): T = diskLock.withLock { block() }

    private fun writeNote(note: Note) {
        val tmp = File(notesDir, "${note.id}.json.tmp")
        tmp.writeText(json.encodeToString(Note.serializer(), note))
        tmp.renameTo(File(notesDir, "${note.id}.json"))
    }

    private suspend fun collectUnusedMedia() = diskLock.withLock {
        val used = _notes.value.flatMap { it.mediaFiles() }.toSet()
        // Leave very recent files alone: they may belong to an edit that hasn't been saved yet.
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000
        mediaDir.listFiles().orEmpty()
            .filter { it.name !in used && it.lastModified() < cutoff }
            .forEach { it.delete() }
    }

    data class ImportedMedia(val fileName: String, val displayName: String, val kind: MediaKind)

    companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Pinned first, then most recently edited. */
        private val listOrder = compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt }

        @Volatile private var instance: NoteRepository? = null
        fun get(context: Context): NoteRepository =
            instance ?: synchronized(this) {
                instance ?: NoteRepository(context.applicationContext.filesDir).also { instance = it }
            }
    }
}
