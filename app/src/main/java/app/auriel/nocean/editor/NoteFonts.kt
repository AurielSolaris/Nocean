package app.auriel.nocean.editor

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import app.auriel.nocean.R

/** Google Fonts bundled in res/font, so they work fully offline. */
data class NoteFont(val id: String, val label: String, @FontRes val res: Int?)

object NoteFonts {
    const val DEFAULT = "default"

    val all = listOf(
        NoteFont(DEFAULT, "System", null),
        NoteFont("inter", "Inter", R.font.inter),
        NoteFont("lora", "Lora", R.font.lora),
        NoteFont("playfair", "Playfair Display", R.font.playfair_display),
        NoteFont("dm_serif", "DM Serif Display", R.font.dm_serif_display),
        NoteFont("nunito", "Nunito", R.font.nunito),
        NoteFont("oswald", "Oswald", R.font.oswald),
        NoteFont("caveat", "Caveat", R.font.caveat),
        NoteFont("geist_mono", "Geist Mono", R.font.geist_mono),
    )

    private val cache = HashMap<String, Typeface>()

    fun byId(id: String?): NoteFont? = all.firstOrNull { it.id == id }

    fun typeface(context: Context, id: String): Typeface {
        val font = byId(id)?.res ?: return Typeface.DEFAULT
        return synchronized(cache) {
            cache.getOrPut(id) { runCatching { context.resources.getFont(font) }.getOrDefault(Typeface.DEFAULT) }
        }
    }
}
