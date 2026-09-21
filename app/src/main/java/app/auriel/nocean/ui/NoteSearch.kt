package app.auriel.nocean.ui

import app.auriel.nocean.data.Note

/**
 * How a search query is matched against notes. The mode is chosen in the search field and kept
 * across launches.
 *
 * - [PLAIN] is a case-insensitive substring match.
 * - [FUZZY] matches the query as a subsequence, the way a command palette does, and ranks results
 *   by how tightly the characters cluster.
 * - [REGEX] compiles the query as a case-insensitive regular expression.
 */
enum class NoteSearchMode(val label: String, val badge: String, val hint: String) {
    PLAIN("Plain", "ABC", "Search notes"),
    FUZZY("Fuzzy", "~", "Fuzzy search"),
    REGEX("Regex", ".*", "Regular expression");

    fun next() = entries[(ordinal + 1) % entries.size]

    companion object {
        fun byName(name: String?) = entries.firstOrNull { it.name == name } ?: PLAIN
    }
}

/** The outcome of a search: the notes to show, plus the regex error to surface if there was one. */
data class NoteSearchResult(val notes: List<Note>, val error: String? = null)

/**
 * Filters [notes] by [query]. The input list is already pinned-first / newest-first, and plain and
 * regex results keep that order; fuzzy results are re-ranked by match quality, with pinned notes
 * still held at the front so a pin stays useful while searching.
 */
fun searchNotes(notes: List<Note>, query: String, mode: NoteSearchMode): NoteSearchResult {
    if (query.isBlank()) return NoteSearchResult(notes)
    return when (mode) {
        NoteSearchMode.PLAIN -> NoteSearchResult(
            notes.filter { it.title.contains(query, true) || it.body.text.contains(query, true) }
        )

        NoteSearchMode.REGEX -> {
            val regex = runCatching { Regex(query, RegexOption.IGNORE_CASE) }
                .getOrElse { return NoteSearchResult(emptyList(), it.message?.lineSequence()?.first() ?: "Invalid pattern") }
            NoteSearchResult(notes.filter { regex.containsMatchIn(it.title) || regex.containsMatchIn(it.body.text) })
        }

        NoteSearchMode.FUZZY -> {
            val scored = notes.mapNotNull { note ->
                // The title is the stronger signal, so it gets a bonus over a body-only hit.
                val title = fuzzyScore(note.title, query)?.plus(TITLE_BONUS)
                val body = fuzzyScore(note.body.text, query)
                val best = listOfNotNull(title, body).maxOrNull() ?: return@mapNotNull null
                note to best
            }
            NoteSearchResult(
                scored
                    .sortedWith(
                        compareByDescending<Pair<Note, Int>> { it.first.pinned }
                            .thenByDescending { it.second }
                            .thenByDescending { it.first.updatedAt }
                    )
                    .map { it.first }
            )
        }
    }
}

private const val TITLE_BONUS = 40

/** Long haystacks are capped so a huge note can't make every keystroke expensive. */
private const val FUZZY_LIMIT = 4000

/**
 * Scores a subsequence match of [query] in [haystack], or returns null when the characters don't
 * all appear in order. Higher is better: adjacent matches and matches at a word start score more,
 * and gaps between matches cost a little.
 */
private fun fuzzyScore(haystack: String, query: String): Int? {
    if (query.isEmpty()) return 0
    val text = if (haystack.length > FUZZY_LIMIT) haystack.substring(0, FUZZY_LIMIT) else haystack
    if (text.isEmpty()) return null

    var score = 0
    var run = 0
    var at = -1
    var first = -1
    for (needle in query) {
        if (needle.isWhitespace()) continue
        val found = text.indexOf(needle, at + 1, ignoreCase = true)
        if (found < 0) return null
        val gap = found - at - 1
        when {
            at >= 0 && gap == 0 -> {
                run++
                score += 8 + run * 4       // reward an unbroken run, more the longer it gets
            }
            else -> {
                run = 0
                val boundary = found == 0 || !text[found - 1].isLetterOrDigit()
                score += if (boundary) 10 else 3
                score -= minOf(gap, 12)    // distant next match is a weaker hit, but never fatal
            }
        }
        if (first < 0) first = found
        at = found
    }
    // A match near the start of the text is usually the one the user means.
    return score + maxOf(0, 12 - first / 8)
}
