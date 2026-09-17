package app.auriel.nocean.editor

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import app.auriel.nocean.data.MEDIA_CHAR
import app.auriel.nocean.data.MediaKind
import app.auriel.nocean.data.RichBody
import app.auriel.nocean.data.SpanData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import androidx.core.view.doOnLayout
import kotlin.coroutines.resume
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A native EditText with span-based rich text: bold, italic, per-range fonts,
 * paragraph headings (H1–H3) and inline media. Spans shift with edits automatically;
 * this class adds word-processor style "typing attributes" and (de)serialization.
 */
class RichEditText(context: Context) : EditText(context) {

    data class FormatState(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val heading: Int = 0,
        val fontId: String = NoteFonts.DEFAULT,
    )

    var onFormatStateChanged: ((FormatState) -> Unit)? = null
    var onUserEdit: (() -> Unit)? = null
    var onMediaClick: ((MediaSpan) -> Unit)? = null
    var resolveMediaFile: (String) -> File = { File(it) }
    var darkMedia = false
    var mediaAccent = 0xFF0F62FE.toInt()

    private enum class Inline { BOLD, ITALIC }

    // onSelectionChanged runs from the TextView constructor, before these are initialized.
    private var ready = false
    private val pending = HashMap<Inline, Boolean>()
    private var pendingFont: String? = null
    private var loading = false
    private var inTextChange = false
    private var skipTypingStyles = false
    private var changeStart = 0
    private var changeEnd = 0
    private var typingBold = false
    private var typingItalic = false
    private var typingFont = NoteFonts.DEFAULT
    private var lastState: FormatState? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        setHorizontallyScrolling(false)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                if (loading) return
                inTextChange = true
                // Replacing text keeps the style of what it replaces; inserting continues the previous character.
                val probe = if (count > 0) start else start - 1
                typingBold = pending[Inline.BOLD] ?: hasSpanAt(s, BoldSpan::class.java, probe)
                typingItalic = pending[Inline.ITALIC] ?: hasSpanAt(s, ItalicSpan::class.java, probe)
                typingFont = pendingFont ?: fontAt(s, probe)
            }

            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                changeStart = start
                changeEnd = start + count
            }

            override fun afterTextChanged(e: Editable) {
                if (loading) return
                if (changeEnd > changeStart && !skipTypingStyles) {
                    setInline(e, BoldSpan::class.java, changeStart, changeEnd, typingBold) { BoldSpan() }
                    setInline(e, ItalicSpan::class.java, changeStart, changeEnd, typingItalic) { ItalicSpan() }
                    applyFont(e, changeStart, changeEnd, typingFont)
                }
                // Paragraph normalization walks the whole text, so skip it when there are no headings.
                if (e.getSpans(0, e.length, HeadingSpan::class.java).isNotEmpty()) {
                    writeParagraphLevels(e, readParagraphLevels(e))
                }
                pending.clear()
                pendingFont = null
                inTextChange = false
                onUserEdit?.invoke()
                publishState()
            }
        })
        ready = true
    }

    // ---- Public API ------------------------------------------------------------------------

    fun setBody(body: RichBody) {
        loading = true
        val ssb = SpannableStringBuilder(body.text)
        val len = ssb.length
        for (d in body.spans) {
            if (d.start !in 0..len || d.end !in d.start..len) continue
            val span: Any = when (d.type) {
                "bold" -> BoldSpan()
                "italic" -> ItalicSpan()
                "font" -> NoteFonts.byId(d.value)?.takeIf { it.res != null }
                    ?.let { FontSpan(it.id, NoteFonts.typeface(context, it.id)) }
                "heading" -> d.value?.toIntOrNull()?.takeIf { it in 1..3 }?.let { HeadingSpan(it) }
                else -> MediaKind.fromTypeName(d.type)?.takeIf {
                    d.value != null && d.end == d.start + 1 && ssb[d.start] == MEDIA_CHAR
                }?.let { mediaSpan(it, d.value!!, d.label) }
            } ?: continue
            val empty = d.start == d.end
            when {
                span is HeadingSpan -> ssb.setSpan(span, d.start, d.end, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
                !empty -> ssb.setSpan(span, d.start, d.end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        setText(ssb)
        loading = false
        pending.clear()
        pendingFont = null
        publishState()
    }

    fun body(): RichBody {
        val e = text ?: return RichBody()
        val spans = e.getSpans(0, e.length, RichSpan::class.java).mapNotNull { span ->
            val s = e.getSpanStart(span)
            val end = e.getSpanEnd(span)
            if (s < 0) return@mapNotNull null
            when (span) {
                is BoldSpan -> if (end > s) SpanData("bold", s, end) else null
                is ItalicSpan -> if (end > s) SpanData("italic", s, end) else null
                is FontSpan -> if (end > s) SpanData("font", s, end, span.fontId) else null
                is HeadingSpan -> SpanData("heading", s, end, span.level.toString())
                is MediaSpan -> SpanData(span.kind.typeName, s, end, span.fileName, span.label)
            }
        }
        return RichBody(e.toString(), spans.sortedWith(compareBy({ it.start }, { it.type })))
    }

    fun toggleBold() = toggleInline(Inline.BOLD)
    fun toggleItalic() = toggleInline(Inline.ITALIC)

    fun setFont(fontId: String) {
        val e = text ?: return
        val (s, end) = selection()
        if (s == end) {
            commitComposition()
            pendingFont = fontId
        } else {
            applyFont(e, s, end, fontId)
            onUserEdit?.invoke()
        }
        publishState()
    }

    /** Applies [level] to every paragraph touched by the selection, or clears it if they all have it. */
    fun toggleHeading(level: Int) {
        val e = text ?: return
        val (s, end) = selection()
        val paragraphs = readParagraphLevels(e)
        val touched = paragraphs.filter { it.end >= s && it.start <= end }
        val newLevel = if (touched.isNotEmpty() && touched.all { it.level == level }) 0 else level
        touched.forEach { it.level = newLevel }
        writeParagraphLevels(e, paragraphs)
        onUserEdit?.invoke()
        publishState()
    }

    fun insertMedia(kind: MediaKind, fileName: String, label: String?) {
        val e = text ?: return
        val (s, end) = selection()
        val insert = SpannableStringBuilder()
        if (s > 0 && e[s - 1] != '\n') insert.append('\n')
        val at = insert.length
        insert.append(MEDIA_CHAR)
        insert.setSpan(mediaSpan(kind, fileName, label), at, at + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        insert.append('\n')
        skipTypingStyles = true
        e.replace(s, end, insert)
        skipTypingStyles = false
        setSelection(min(s + insert.length, e.length))
    }

    fun removeMedia(span: MediaSpan) {
        val e = text ?: return
        val s = e.getSpanStart(span)
        if (s < 0) return
        var end = e.getSpanEnd(span)
        if (end < e.length && e[end] == '\n') end++
        e.delete(s, end)
    }

    // ---- Inline styles ---------------------------------------------------------------------

    private fun toggleInline(type: Inline) {
        val e = text ?: return
        val cls = if (type == Inline.BOLD) BoldSpan::class.java else ItalicSpan::class.java
        val (s, end) = selection()
        if (s == end) {
            commitComposition()
            pending[type] = !(pending[type] ?: hasSpanAt(e, cls, s - 1))
        } else {
            val on = !rangeFullyHas(e, cls, s, end)
            if (type == Inline.BOLD) setInline(e, BoldSpan::class.java, s, end, on) { BoldSpan() }
            else setInline(e, ItalicSpan::class.java, s, end, on) { ItalicSpan() }
            onUserEdit?.invoke()
        }
        publishState()
    }

    private fun <T : RichSpan> setInline(e: Editable, cls: Class<T>, s: Int, end: Int, on: Boolean, create: () -> T) {
        removeRange(e, cls, s, end) { create() }
        if (on) e.setSpan(create(), s, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        mergeAdjacent(e, cls, s, end) { _, _ -> true }
    }

    private fun applyFont(e: Editable, s: Int, end: Int, fontId: String) {
        removeRange(e, FontSpan::class.java, s, end) { FontSpan(it.fontId, NoteFonts.typeface(context, it.fontId)) }
        if (fontId != NoteFonts.DEFAULT) {
            e.setSpan(FontSpan(fontId, NoteFonts.typeface(context, fontId)), s, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        mergeAdjacent(e, FontSpan::class.java, s, end) { a, b -> a.fontId == b.fontId }
    }

    /** Removes [cls] from [s, end), splitting spans that extend past either side. */
    private fun <T> removeRange(e: Editable, cls: Class<T>, s: Int, end: Int, copy: (T) -> T) {
        if (s >= end) return
        for (span in e.getSpans(s, end, cls)) {
            val ss = e.getSpanStart(span)
            val se = e.getSpanEnd(span)
            if (se <= s || ss >= end) continue
            e.removeSpan(span)
            if (ss < s) e.setSpan(copy(span), ss, s, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (se > end) e.setSpan(copy(span), end, se, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Merges touching spans of [cls] around [from, to); the rest of the text is already merged. */
    private fun <T> mergeAdjacent(e: Editable, cls: Class<T>, from: Int, to: Int, same: (T, T) -> Boolean) {
        val spans = e.getSpans(max(0, from - 1), min(e.length, to + 1), cls).sortedBy { e.getSpanStart(it) }
        var current: T? = null
        var cs = 0
        var ce = 0
        for (span in spans) {
            val ss = e.getSpanStart(span)
            val se = e.getSpanEnd(span)
            val cur = current
            if (cur != null && ss <= ce && same(cur, span)) {
                ce = max(ce, se)
                e.removeSpan(span)
                e.setSpan(cur, cs, ce, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                current = span
                cs = ss
                ce = se
            }
        }
    }

    private fun hasSpanAt(s: CharSequence, cls: Class<*>, index: Int): Boolean {
        if (index < 0 || index >= s.length || s !is Spannable) return false
        return s.getSpans(index, index + 1, cls).any { s.getSpanStart(it) <= index && s.getSpanEnd(it) > index }
    }

    private fun fontAt(s: CharSequence, index: Int): String {
        if (index < 0 || index >= s.length || s !is Spannable) return NoteFonts.DEFAULT
        return s.getSpans(index, index + 1, FontSpan::class.java)
            .firstOrNull { s.getSpanStart(it) <= index && s.getSpanEnd(it) > index }?.fontId ?: NoteFonts.DEFAULT
    }

    private fun rangeFullyHas(e: Editable, cls: Class<*>, s: Int, end: Int): Boolean {
        var covered = s
        for ((a, b) in e.getSpans(s, end, cls).map { e.getSpanStart(it) to e.getSpanEnd(it) }.sortedBy { it.first }) {
            if (a > covered) break
            covered = max(covered, b)
        }
        return covered >= end
    }

    // ---- Paragraph headings ----------------------------------------------------------------

    private class Paragraph(val start: Int, val end: Int, var level: Int)

    private fun readParagraphLevels(e: Editable): List<Paragraph> {
        val ranges = e.getSpans(0, e.length, HeadingSpan::class.java)
            .map { Triple(e.getSpanStart(it), e.getSpanEnd(it), it.level) }
        val out = ArrayList<Paragraph>()
        var start = 0
        while (start <= e.length) {
            val nl = e.indexOf('\n', start)
            val end = if (nl < 0) e.length else nl
            val level = ranges.firstOrNull { (ss, se, _) ->
                // A span ending exactly where this paragraph begins belongs to the previous one (Enter at end of heading).
                ss <= end && se >= start && !(se == start && ss < start)
            }?.third ?: 0
            val mediaOnly = end - start == 1 && e[start] == MEDIA_CHAR
            out += Paragraph(start, end, if (mediaOnly) 0 else level)
            if (nl < 0) break
            start = nl + 1
        }
        return out
    }

    /** Heading level of the paragraph containing [pos], without scanning the whole text. */
    private fun headingAt(e: Editable, pos: Int): Int {
        val start = if (pos <= 0) 0 else e.lastIndexOf('\n', pos - 1) + 1
        val nl = e.indexOf('\n', pos)
        val end = if (nl < 0) e.length else nl
        return e.getSpans(start, end, HeadingSpan::class.java).firstOrNull {
            val ss = e.getSpanStart(it)
            val se = e.getSpanEnd(it)
            ss <= end && se >= start && !(se == start && ss < start)
        }?.level ?: 0
    }

    private fun writeParagraphLevels(e: Editable, paragraphs: List<Paragraph>) {
        val existing = e.getSpans(0, e.length, HeadingSpan::class.java)
        val unchanged = existing.size == paragraphs.count { it.level > 0 } && paragraphs.filter { it.level > 0 }.all { p ->
            existing.any { e.getSpanStart(it) == p.start && e.getSpanEnd(it) == p.end && it.level == p.level }
        }
        if (unchanged) return
        existing.forEach { e.removeSpan(it) }
        paragraphs.filter { it.level > 0 }.forEach {
            e.setSpan(HeadingSpan(it.level), it.start, it.end, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
        }
    }

    // ---- State, media, touch ---------------------------------------------------------------

    private fun selection(): Pair<Int, Int> {
        val a = selectionStart.coerceAtLeast(0)
        val b = selectionEnd.coerceAtLeast(0)
        return min(a, b) to max(a, b)
    }

    private fun commitComposition() {
        val e = text ?: return
        BaseInputConnection.removeComposingSpans(e)
        context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
    }

    private fun contentWidth() =
        ((if (width > 0) width else resources.displayMetrics.widthPixels) - totalPaddingLeft - totalPaddingRight).coerceIn(200, 1440)

    private fun mediaSpan(kind: MediaKind, fileName: String, label: String?): MediaSpan {
        val span = MediaSpan(kind, fileName, label, MediaRenderer.placeholder(context, kind, contentWidth(), darkMedia))
        scope.launch {
            // Notes are loaded before the view is laid out; wait so previews match the real content width.
            if (width == 0) suspendCancellableCoroutine { cont -> doOnLayout { cont.resume(Unit) } }
            span.drawable = MediaRenderer.render(context, resolveMediaFile(fileName), kind, label, contentWidth(), darkMedia, mediaAccent)
            val e = text ?: return@launch
            val start = e.getSpanStart(span)
            if (start < 0) return@launch
            val end = e.getSpanEnd(span)
            val flags = e.getSpanFlags(span)
            // Re-attaching the span makes the layout re-measure the line with the loaded size.
            e.removeSpan(span)
            e.setSpan(span, start, end, flags)
        }
        return span
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        scope.coroutineContext.cancelChildren()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (!ready) return
        if (!inTextChange && !loading) {
            pending.clear()
            pendingFont = null
        }
        publishState()
    }

    private fun publishState() {
        if (!ready) return
        val e = text ?: return
        val (s, end) = selection()
        val collapsed = s == end
        val state = FormatState(
            bold = pending[Inline.BOLD] ?: if (collapsed) hasSpanAt(e, BoldSpan::class.java, s - 1) else rangeFullyHas(e, BoldSpan::class.java, s, end),
            italic = pending[Inline.ITALIC] ?: if (collapsed) hasSpanAt(e, ItalicSpan::class.java, s - 1) else rangeFullyHas(e, ItalicSpan::class.java, s, end),
            heading = headingAt(e, s),
            fontId = pendingFont ?: fontAt(e, if (collapsed) s - 1 else s),
        )
        if (state != lastState) {
            lastState = state
            onFormatStateChanged?.invoke(state)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_UP -> {
                val isTap = abs(event.x - downX) < touchSlop && abs(event.y - downY) < touchSlop &&
                    event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
                val span = if (isTap) mediaAt(event.x, event.y) else null
                if (span != null) {
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                    onMediaClick?.invoke(span)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun mediaAt(x: Float, y: Float): MediaSpan? {
        val layout = layout ?: return null
        val e = text ?: return null
        val lx = x - totalPaddingLeft + scrollX
        val ly = (y - totalPaddingTop + scrollY).toInt()
        val line = layout.getLineForVertical(ly)
        if (ly < layout.getLineTop(line) || ly > layout.getLineBottom(line)) return null
        val offset = layout.getOffsetForHorizontal(line, lx)
        return e.getSpans(max(0, offset - 1), min(e.length, offset + 1), MediaSpan::class.java).firstOrNull { span ->
            val s = e.getSpanStart(span)
            val left = layout.getPrimaryHorizontal(s)
            layout.getLineForOffset(s) == line && lx >= left && lx <= left + span.drawable.bounds.width()
        }
    }
}
