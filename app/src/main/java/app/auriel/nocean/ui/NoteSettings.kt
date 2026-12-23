package app.auriel.nocean.ui

import android.content.SharedPreferences
import app.auriel.nocean.data.Note
import app.auriel.nocean.data.RichBody
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class CardDate(val label: String, pattern: String? = null) {
    SMART("Smart"), DAY("DD/MM/YYYY", "dd/MM/yyyy"), MONTH("MM/DD/YYYY", "MM/dd/yyyy"),
    ISO("YYYY-MM-DD", "yyyy-MM-dd");

    private val formatter = pattern?.let { DateTimeFormatter.ofPattern(it) }
    fun format(time: Long) = formatter?.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))
        ?: formatTime(time)
}

enum class NoteOrder(val label: String, order: Comparator<Note>) {
    EDITED("Recently edited", compareByDescending { it.updatedAt }),
    CREATED("Newest created", compareByDescending { it.createdAt }),
    OLDEST("Oldest created", compareBy { it.createdAt }),
    TITLE("Title A–Z", compareBy(String.CASE_INSENSITIVE_ORDER) { it.title.trim() });

    val comparator = compareByDescending<Note> { it.pinned }.then(order)
}

data class NoteSettings(
    val list: Boolean = false,
    val textSize: Int = 17,
    val date: CardDate = CardDate.SMART,
    val prompt: Boolean = false,
    val order: NoteOrder = NoteOrder.EDITED,
    val titleLines: Int = 2,
    val previewLines: Int = 7,
    val showPreviewLines: Boolean = true,
) {
    fun save(prefs: SharedPreferences) {
        prefs.edit().putBoolean("list", list).putInt("textSize", textSize)
            .putString("date", date.name).putBoolean("prompt", prompt)
            .putString("order", order.name).putInt("titleLines", titleLines)
            .putInt("previewLines", previewLines)
            .putBoolean("showPreviewLines",showPreviewLines).apply()
    }

    companion object {
        fun read(prefs: SharedPreferences) = NoteSettings(
            list = prefs.getBoolean("list", false),
            textSize = prefs.getInt("textSize", 17),
            date = CardDate.entries.firstOrNull { it.name == prefs.getString("date", null) } ?: CardDate.SMART,
            prompt = prefs.getBoolean("prompt", false),
            order = NoteOrder.entries.firstOrNull { it.name == prefs.getString("order", null) } ?: NoteOrder.EDITED,
            titleLines = prefs.getInt("titleLines", 2),
            previewLines = prefs.getInt("previewLines", 7),
            showPreviewLines = prefs.getBoolean("showPreviewLines", true),
        )
    }
}

internal fun hasChanges(saved: Note?, title: String, body: RichBody): Boolean =
    if (saved == null) title.isNotBlank() || body.text.isNotBlank()
    else saved.title != title || saved.body != body
