package app.auriel.nocean.data

import kotlinx.serialization.Serializable

@Serializable
data class Note(
    val id: String,
    val title: String = "",
    val body: RichBody = RichBody(),
    val createdAt: Long,
    val updatedAt: Long,
    /** Pinned notes sort ahead of every unpinned note, still newest-edited first among themselves. */
    val pinned: Boolean = false,
    val deletedAt: Long? = null,
) {
    val isBlank: Boolean get() = title.isBlank() && body.text.isBlank()

    /** Plain-text preview without media placeholder characters; computed once and capped for cheap list layout. */
    val preview: String by lazy(LazyThreadSafetyMode.NONE) {
        body.text.take(600).replace(MEDIA_CHAR.toString(), "").trim()
    }

    val mediaCount: Int by lazy(LazyThreadSafetyMode.NONE) { body.spans.count { it.type in MediaKind.typeNames } }

    fun mediaFiles(): Set<String> =
        body.spans.filter { it.type in MediaKind.typeNames }.mapNotNull { it.value }.toSet()
}

/** Plain text plus a list of style ranges; the on-disk rich text format. */
@Serializable
data class RichBody(
    val text: String = "",
    val spans: List<SpanData> = emptyList(),
)

/**
 * type: "bold" | "italic" | "font" (value = font id) | "heading" (value = "1".."3")
 *       | "image" | "video" | "audio" (value = stored file name, label = original name)
 */
@Serializable
data class SpanData(
    val type: String,
    val start: Int,
    val end: Int,
    val value: String? = null,
    val label: String? = null,
)

enum class MediaKind(val typeName: String) {
    IMAGE("image"), VIDEO("video"), AUDIO("audio");

    companion object {
        val typeNames = entries.map { it.typeName }.toSet()
        fun fromTypeName(name: String) = entries.firstOrNull { it.typeName == name }
        fun fromMime(mime: String?): MediaKind? = when {
            mime == null -> null
            mime.startsWith("image/") -> IMAGE
            mime.startsWith("video/") -> VIDEO
            mime.startsWith("audio/") -> AUDIO
            else -> null
        }
    }
}

/** Object replacement character that stands in for an inline media item. */
const val MEDIA_CHAR = '￼'
