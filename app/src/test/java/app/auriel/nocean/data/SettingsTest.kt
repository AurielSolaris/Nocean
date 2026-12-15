package app.auriel.nocean.data

import app.auriel.nocean.ui.NoteOrder
import app.auriel.nocean.ui.NoteSettings
import app.auriel.nocean.ui.hasChanges
import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    private val a = Note("a", "alpha", RichBody("note"), 1, 4)
    private val b = Note("b", "Beta", createdAt = 2, updatedAt = 3)
    private val pinned = Note("p", "Z", createdAt = 0, updatedAt = 0, pinned = true)

    @Test fun sortKeepsPinsFirst() {
        val notes = listOf(b, pinned, a)
        assertEquals(listOf(pinned, a, b), notes.sortedWith(NoteOrder.EDITED.comparator))
        assertEquals(listOf(pinned, b, a), notes.sortedWith(NoteOrder.CREATED.comparator))
        assertEquals(listOf(pinned, a, b), notes.sortedWith(NoteOrder.OLDEST.comparator))
        assertEquals(listOf(pinned, a, b), notes.sortedWith(NoteOrder.TITLE.comparator))
    }

    @Test fun promptOnlyForChangedContent() {
        assertFalse(NoteSettings().prompt)
        assertFalse(hasChanges(null, " ", RichBody()))
        assertFalse(hasChanges(a, a.title, a.body))
        assertTrue(hasChanges(null, "new", RichBody()))
        assertTrue(hasChanges(a, "", RichBody()))
        assertTrue(hasChanges(a, a.title, RichBody("note", listOf(SpanData("bold", 0, 4)))))
    }

    @Test fun retentionPreservesNewestArchive() {
        val history = listOf("old", "previous", "latest")
        assertEquals(emptyList<String>(), expiredBackups(history, 5))
        assertEquals(listOf("old"), expiredBackups(history, 2))
        assertEquals(listOf("old", "previous"), expiredBackups(history, 0))
    }
}
