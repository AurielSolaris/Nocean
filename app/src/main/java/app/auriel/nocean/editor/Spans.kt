package app.auriel.nocean.editor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.style.ReplacementSpan
import android.text.style.MetricAffectingSpan
import app.auriel.nocean.data.MediaKind

/** Marker for every span the editor owns and serializes. */
sealed interface RichSpan

class BoldSpan : MetricAffectingSpan(), RichSpan {
    override fun updateDrawState(tp: TextPaint) = tp.addStyle(Typeface.BOLD)
    override fun updateMeasureState(tp: TextPaint) = tp.addStyle(Typeface.BOLD)
}

class ItalicSpan : MetricAffectingSpan(), RichSpan {
    override fun updateDrawState(tp: TextPaint) = tp.addStyle(Typeface.ITALIC)
    override fun updateMeasureState(tp: TextPaint) = tp.addStyle(Typeface.ITALIC)
}

class FontSpan(val fontId: String, private val family: Typeface) : MetricAffectingSpan(), RichSpan {
    override fun updateDrawState(tp: TextPaint) = apply(tp)
    override fun updateMeasureState(tp: TextPaint) = apply(tp)

    private fun apply(tp: TextPaint) {
        // Keep bold/italic that other spans may already have applied.
        val style = tp.typeface?.style ?: Typeface.NORMAL
        tp.setTypefaceWithStyle(Typeface.create(family, style), style)
    }
}

class HeadingSpan(val level: Int) : MetricAffectingSpan(), RichSpan {
    private val scale = when (level) {
        1 -> 1.75f
        2 -> 1.45f
        else -> 1.2f
    }

    override fun updateDrawState(tp: TextPaint) = apply(tp)
    override fun updateMeasureState(tp: TextPaint) = apply(tp)

    private fun apply(tp: TextPaint) {
        tp.textSize *= scale
        tp.addStyle(Typeface.BOLD)
    }
}

/**
 * An inline image / video / audio item, drawn in place of a [app.auriel.nocean.data.MEDIA_CHAR].
 * Starts with a placeholder; [drawable] is swapped once the real preview has loaded off-thread.
 */
class MediaSpan(
    val kind: MediaKind,
    val fileName: String,
    val label: String?,
    var drawable: Drawable,
) : ReplacementSpan(), RichSpan {

    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        val b = drawable.bounds
        if (fm != null) {
            fm.ascent = -b.height()
            fm.descent = 0
            fm.top = fm.ascent
            fm.bottom = 0
        }
        return b.right
    }

    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        canvas.save()
        canvas.translate(x, (bottom - drawable.bounds.bottom).toFloat())
        drawable.draw(canvas)
        canvas.restore()
    }
}

private fun TextPaint.addStyle(style: Int) {
    val old = typeface
    val wanted = (old?.style ?: Typeface.NORMAL) or style
    val tf = if (old == null) Typeface.defaultFromStyle(wanted) else Typeface.create(old, wanted)
    setTypefaceWithStyle(tf, wanted)
}

/** Sets a typeface and synthesizes any style the font itself doesn't provide (same approach as StyleSpan). */
private fun TextPaint.setTypefaceWithStyle(tf: Typeface, wanted: Int) {
    val fake = wanted and tf.style.inv()
    if (fake and Typeface.BOLD != 0) isFakeBoldText = true
    if (fake and Typeface.ITALIC != 0) textSkewX = -0.25f
    typeface = tf
}
