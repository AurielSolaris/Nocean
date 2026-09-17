package app.auriel.nocean.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import app.auriel.nocean.data.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Renders inline media for the editor. Tuned for low-RAM devices:
 *  - decoding happens off the main thread with bounded parallelism,
 *  - bitmaps are decoded at display width and shared through an LRU cache (1/8 of the heap),
 *  - rounded corners and overlays are drawn at draw time, so no second bitmap copy is made.
 */
object MediaRenderer {

    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024
    }

    /** Cheap stand-in shown until the real drawable has loaded. */
    fun placeholder(context: Context, kind: MediaKind, width: Int, dark: Boolean): Drawable {
        val density = context.resources.displayMetrics.density
        val height = if (kind == MediaKind.AUDIO) (68 * density).toInt() else width * 9 / 16
        return PlaceholderDrawable(dark, 16 * density).apply { setBounds(0, 0, width, height) }
    }

    suspend fun render(
        context: Context,
        file: File,
        kind: MediaKind,
        label: String?,
        width: Int,
        dark: Boolean,
        accent: Int,
    ): Drawable = withContext(decodeDispatcher) {
        val density = context.resources.displayMetrics.density
        val mono = NoteFonts.typeface(context, "geist_mono")
        val inter = NoteFonts.typeface(context, "inter")
        val card = { title: String, subtitle: String? ->
            CardDrawable(width, density, dark, accent, title, subtitle, kind, inter, mono)
        }
        val drawable: Drawable = when {
            !file.exists() -> card("Missing ${label ?: kind.typeName}", null)
            kind == MediaKind.IMAGE -> cached("img:${file.name}:$width") { decodeImage(file, width) }
                ?.let { BitmapCardDrawable(it, 14 * density, null, density, mono) }
                ?: card(label ?: "Image", null)
            kind == MediaKind.VIDEO -> cached("vid:${file.name}:$width") { videoFrame(file, width) }
                ?.let { BitmapCardDrawable(it, 14 * density, durationOf(file) ?: "", density, mono) }
                ?: card(label ?: "Video", durationOf(file))
            else -> card(label ?: "Audio", durationOf(file))
        }
        drawable.apply { setBounds(0, 0, intrinsicWidth, intrinsicHeight) }
    }

    /** Decodes at most [maxWidth] wide. The editor needs software bitmaps for shader drawing. */
    fun decodeImage(file: File, maxWidth: Int, hardware: Boolean = false): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val w = info.size.width
            if (w > maxWidth) decoder.setTargetSize(maxWidth, info.size.height * maxWidth / w)
            decoder.allocator = if (hardware) ImageDecoder.ALLOCATOR_HARDWARE else ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    private inline fun cached(key: String, load: () -> Bitmap?): Bitmap? =
        cache.get(key) ?: load()?.also { cache.put(key, it) }

    private fun videoFrame(file: File, maxWidth: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (w > maxWidth && h > 0) {
                // Let the decoder scale down instead of materializing a full-resolution frame.
                retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxWidth, h * maxWidth / w)
            } else {
                retriever.frameAtTime
            }
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    private fun durationOf(file: File): String? {
        if (!file.exists()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            val s = ms / 1000
            "%d:%02d".format(s / 60, s % 60)
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }
}

private abstract class StaticDrawable : Drawable() {
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class PlaceholderDrawable(dark: Boolean, private val radius: Float) : StaticDrawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.argb(18, 255, 255, 255) else Color.argb(28, 0, 0, 0)
    }
    private val rect = RectF()
    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        canvas.drawRoundRect(rect, radius, radius, paint)
    }
}

/** An image or video frame with rounded corners; videos get a play badge and duration pill. */
private class BitmapCardDrawable(
    bitmap: Bitmap,
    private val radius: Float,
    private val videoDuration: String?,
    private val density: Float,
    mono: Typeface,
) : StaticDrawable() {
    private val w = bitmap.width
    private val h = bitmap.height
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    private val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12 * density
        typeface = mono
    }
    private val rect = RectF()

    override fun getIntrinsicWidth() = w
    override fun getIntrinsicHeight() = h

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (videoDuration != null) {
            val cx = w / 2f
            val cy = h / 2f
            val r = 28 * density
            canvas.drawCircle(cx, cy, r, scrim)
            canvas.drawPath(playTriangle(cx, cy, r * 0.45f), white)
            if (videoDuration.isNotEmpty()) {
                val pad = 8 * density
                val tw = text.measureText(videoDuration)
                rect.set(w - tw - pad * 3, h - 28 * density - pad, w - pad, h - pad)
                canvas.drawRoundRect(rect, 10 * density, 10 * density, scrim)
                canvas.drawText(videoDuration, rect.left + pad, rect.centerY() - (text.ascent() + text.descent()) / 2, text)
            }
        }
        canvas.restore()
    }
}

/** A glassy pill used for audio and for anything that can't be previewed. */
private class CardDrawable(
    private val width: Int,
    private val density: Float,
    dark: Boolean,
    accent: Int,
    title: String,
    private val subtitle: String?,
    private val kind: MediaKind,
    inter: Typeface,
    mono: Typeface,
) : StaticDrawable() {
    private val height = (68 * density).toInt()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) Color.argb(40, 255, 255, 255) else Color.argb(150, 255, 255, 255) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = if (dark) Color.argb(50, 255, 255, 255) else Color.argb(40, 0, 0, 0)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.WHITE else Color.rgb(24, 24, 27)
        textSize = 15 * density
        typeface = inter
    }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.argb(170, 255, 255, 255) else Color.argb(160, 24, 24, 27)
        textSize = 12 * density
        typeface = mono
    }
    private val cx = 34 * density
    private val textLeft = cx + 32 * density
    private val shownTitle = TextUtils.ellipsize(title, titlePaint, width - textLeft - 16 * density, TextUtils.TruncateAt.MIDDLE).toString()
    private val rect = RectF()

    override fun getIntrinsicWidth() = width
    override fun getIntrinsicHeight() = height

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        val radius = 18 * density
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, radius, radius, fill)
        rect.inset(density / 2, density / 2)
        canvas.drawRoundRect(rect, radius, radius, stroke)

        val cy = height / 2f
        canvas.drawCircle(cx, cy, 20 * density, accentPaint)
        if (kind == MediaKind.IMAGE) {
            canvas.drawRect(cx - 7 * density, cy - 7 * density, cx + 7 * density, cy + 7 * density, glyph)
        } else {
            canvas.drawPath(playTriangle(cx, cy, 8 * density), glyph)
        }
        if (subtitle != null) {
            canvas.drawText(shownTitle, textLeft, cy - 3 * density, titlePaint)
            canvas.drawText(subtitle, textLeft, cy + 15 * density, subPaint)
        } else {
            canvas.drawText(shownTitle, textLeft, cy - (titlePaint.ascent() + titlePaint.descent()) / 2, titlePaint)
        }
        canvas.restore()
    }
}

private fun playTriangle(cx: Float, cy: Float, size: Float) = Path().apply {
    moveTo(cx - size * 0.7f, cy - size)
    lineTo(cx + size, cy)
    lineTo(cx - size * 0.7f, cy + size)
    close()
}
