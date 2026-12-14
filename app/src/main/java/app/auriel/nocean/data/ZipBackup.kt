package app.auriel.nocean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup layout:
 *   manifest.json
 *   notes/<id>.json
 *   media/<file>
 */
object ZipBackup {

    private const val FORMAT = "nocean-backup"
    private val safeName = Regex("^[A-Za-z0-9._-]{1,128}$")

    @Serializable
    private data class Manifest(val format: String, val version: Int, val exportedAt: Long, val noteCount: Int)

    data class ImportResult(val notesImported: Int, val notesSkipped: Int, val mediaImported: Int)

    suspend fun export(repo: NoteRepository, out: OutputStream): Int = withContext(Dispatchers.IO) {
        repo.withDiskLock {
            val notes = repo.notes.value.filter { it.deletedAt == null }
            ZipOutputStream(out.buffered()).use { zip ->
                val manifest = Manifest(FORMAT, 1, System.currentTimeMillis(), notes.size)
                zip.putEntry("manifest.json", NoteRepository.json.encodeToString(Manifest.serializer(), manifest))
                for (note in notes) {
                    zip.putEntry("notes/${note.id}.json", NoteRepository.json.encodeToString(Note.serializer(), note))
                }
                for (name in notes.flatMap { it.mediaFiles() }.toSet()) {
                    val file = repo.mediaFile(name)
                    if (!file.exists()) continue
                    zip.putNextEntry(ZipEntry("media/${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            notes.size
        }
    }

    suspend fun import(repo: NoteRepository, input: InputStream): ImportResult = withContext(Dispatchers.IO) {
        val notes = mutableListOf<Note>()
        var media = 0
        var sawManifest = false
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val path = entry.name.replace('\\', '/')
                val dir = path.substringBeforeLast('/', "")
                val name = path.substringAfterLast('/')
                // Only flat, well-formed names are accepted, which rules out zip-slip path traversal.
                if (!safeName.matches(name)) continue
                when {
                    path == "manifest.json" -> {
                        val manifest = runCatching {
                            NoteRepository.json.decodeFromString(Manifest.serializer(), zip.readBytes().decodeToString())
                        }.getOrNull()
                        sawManifest = manifest?.format == FORMAT
                    }
                    dir == "notes" && name.endsWith(".json") -> runCatching {
                        NoteRepository.json.decodeFromString(Note.serializer(), zip.readBytes().decodeToString())
                    }.getOrNull()?.let { notes += sanitize(it) }
                    dir == "media" -> {
                        val target = repo.mediaFile(name)
                        if (!target.exists()) {
                            target.outputStream().use { zip.copyTo(it) }
                            media++
                        }
                    }
                }
            }
        }
        require(sawManifest) { "Not a Nocean backup" }
        val imported = repo.mergeImported(notes)
        ImportResult(imported, notes.size - imported, media)
    }

    /** Drops spans that don't fit the text so a malformed backup can't crash the editor. */
    private fun sanitize(note: Note): Note {
        val len = note.body.text.length
        val spans = note.body.spans.filter { it.start in 0..len && it.end in it.start..len }
        return note.copy(body = note.body.copy(spans = spans))
    }

    private fun ZipOutputStream.putEntry(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray())
        closeEntry()
    }
}
