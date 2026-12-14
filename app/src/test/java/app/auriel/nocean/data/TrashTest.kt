package app.auriel.nocean.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class TrashTest {
    @get:Rule val folder = TemporaryFolder()

    private suspend fun open(): NoteRepository {
        val repo = NoteRepository(folder.root)
        repo.loaded.first { it }
        return repo
    }

    private val note = Note(
        "a", "Title", RichBody("$MEDIA_CHAR", listOf(SpanData("image", 0, 1, "photo.jpg"))),
        createdAt = 1, updatedAt = 2, pinned = true,
    )

    @Test fun trashSurvivesRestartAndRestorePreservesContent() = runBlocking {
        val repo = open()
        repo.mediaFile("photo.jpg").writeText("photo")
        repo.save(note)
        repo.moveToTrash(note.id)!!.join()

        val reopened = open()
        assertNotNull(reopened.get(note.id)?.deletedAt)
        assertEquals(0, ZipBackup.export(reopened, ByteArrayOutputStream()))
        assertEquals(0, reopened.mergeImported(listOf(note.copy(updatedAt = 3))))
        reopened.restore(note.id)
        assertEquals(note, reopened.get(note.id))
        assertEquals("photo", reopened.mediaFile("photo.jpg").readText())
        assertEquals(1, ZipBackup.export(reopened, ByteArrayOutputStream()))
    }

    @Test fun permanentDeletionRequiresTrashAndProtectsSharedMedia() = runBlocking {
        val repo = open()
        val photo = repo.mediaFile("photo.jpg")
        photo.writeText("photo")
        repo.save(note).join()
        repo.deleteForever("a").join()
        assertEquals(note, repo.get("a"))
        repo.save(note.copy(id = "b")).join()
        repo.moveToTrash("a")!!.join()
        repo.moveToTrash("b")!!.join()
        repo.deleteForever("a").join()
        assertTrue(photo.exists())
        repo.deleteForever("b").join()
        assertFalse(photo.exists())
        assertTrue(open().notes.value.isEmpty())
    }
}
