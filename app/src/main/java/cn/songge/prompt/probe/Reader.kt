package cn.songge.prompt.probe

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.text.Spannable
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt

/** Keep original line breaks. Only move a line after the tracker commits a position. */
internal class Reader @JvmOverloads constructor(context: Context, private val floating: Boolean = false) : TextView(context) {
    private val settings = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
    private val sizeKey = if (floating) "overlaySize" else "screenSize"
    private val range = if (floating) 15..35 else 17..47
    private var size = settings.getInt(sizeKey, if (floating) 21 else 27).coerceIn(range)
    private var resizing = false
    private val colors = if (floating) Palette(true) else context.palette(true)
    private val accent = context.highlight(colors.dark)
    private val stripe = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(accent)
    }
    private var hotLine = -1
    private val read = ForegroundColorSpan(Color.parseColor(if (colors.dark) "#9898A6" else "#717180"))
    private val current = ForegroundColorSpan(Color.parseColor(accent))
    private var offset = -1
    private var scroll: ObjectAnimator? = null
    private var targetY = -1
    private var down = 0f
    private var origin = 0
    private var dragging = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        textSize = size.toFloat()
        setTextColor(Color.parseColor(colors.ink))
        val gutter = context.dp(if (floating) 4 else 12)
        setPadding(gutter,0,gutter,0)
        setLineSpacing(context.dp(5).toFloat(), 1.08f)
        setText(Probe.script, BufferType.SPANNABLE)
        isClickable = true
        keepScreenOn = true
        applyMirror()
    }

    fun applyMirror() {
        // Transform the View itself so Android also maps touch input back to the correct line.
        val mirror = ScriptMirror.entries[ReadingDisplay.MIRROR.value(context)]
        scaleX = mirror.x
        scaleY = mirror.y
    }

    private val ui = context.localized()

    fun addSizeControls(bar: LinearLayout) {
        for (step in listOf(-2, 2)) {
            val title = if (step < 0) "A−" else "A+"
            val button = context.action(title, colors.rule, colors.ink) {
                val value = (size + step).coerceIn(range)
                if (value != size) {
                    size = value
                    settings.edit().putInt(sizeKey, size).apply()
                    resizing = true
                    textSize = size.toFloat()
                    requestLayout()
                } else Toast.makeText(context, if (step < 0) ui.getString(R.string.min_size) else ui.getString(R.string.max_size),
                    Toast.LENGTH_SHORT).show()
            }
            button.contentDescription = if (step < 0) ui.getString(R.string.smaller) else ui.getString(R.string.larger)
            button.tooltipText = button.contentDescription
            button.setPadding(0, 0, 0, 0)
            bar.addView(button, LinearLayout.LayoutParams(context.dp(48), context.dp(48)).apply {
                marginStart = context.dp(4)
            })
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (resizing) {
            resizing = false
            refresh(true)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { if (isAttachedToWindow) refresh(true) }
    }

    fun refresh(force: Boolean = false) {
        val lines = layout ?: return
        val next = Probe.focus.offset.coerceIn(0, length())
        if (dragging || (!force && offset == next)) return
        offset = next
        var at = offset
        while (at < length() && !text[at].isLetterOrDigit()) at++
        val line = lines.getLineForOffset(if (at == length()) (offset - 1).coerceAtLeast(0) else at)
        hotLine = if (at < length()) line else -1
        val spans = text as Spannable
        spans.removeSpan(read)
        spans.removeSpan(current)
        if (at > 0) spans.setSpan(read, 0, at, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (at < length()) spans.setSpan(current, at, lines.getLineEnd(line), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val first = ReadingViewport.firstLine(line, lines.lineCount, height, lines::getLineTop)
        val base = lines.getLineTop(first)
        val speed = Probe.focus.speed
        val remaining = lines.getLineVisibleEnd(line) - at
        // Never slide the only line of context out of view. Keep the opening rows still.
        val preview = line - first == 2 && line < lines.lineCount - 1
        val lead = if (!force && preview &&
            !Probe.paused && !Probe.focus.held && !Probe.focus.jump)
            ((lines.getLineTop(first + 1) - base) * Pace.lead(speed, remaining)).roundToInt() else 0
        // Keep the preview short and monotonic until another word is confirmed.
        val y = if (preview && !force && !Probe.focus.jump && targetY in base..(base + lineHeight/2))
            maxOf(targetY, base + lead) else base + lead
        if (targetY == y && !force) return
        targetY = y
        scroll?.cancel()
        if (force || Probe.focus.jump || abs(scrollY - y) > 3 * lineHeight) scrollTo(0, y)
        else scroll = ObjectAnimator.ofInt(this, "scrollY", scrollY, y).apply {
            duration = Pace.duration(speed)
            interpolator = android.view.animation.DecelerateInterpolator(1.35f)
            start()
        }
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        // Do not show a sliver of the next line against the status row.
        val lines = layout
        if (!floating && lines != null && hotLine in 0 until lines.lineCount) {
            val top = lines.getLineTop(hotLine).toFloat()
            val bottom = lines.getLineBottom(hotLine).toFloat()
            val r = context.dp(11).toFloat()
            stripe.alpha = if (colors.dark) 42 else 25
            canvas.drawRoundRect(0f,top,width.toFloat(),bottom,r,r,stripe)
            stripe.alpha = 255
            canvas.drawRoundRect(0f,top+r/2,context.dp(3).toFloat(),bottom-r/2,r,r,stripe)
        }
        if (lines == null || dragging || scroll?.isRunning == true) {
            super.onDraw(canvas)
            return
        }
        val bottom = scrollY + height
        val last = lines.getLineForVertical(bottom - 1)
        val limit = if (lines.getLineBottom(last) > bottom && lines.getLineTop(last) > scrollY)
            lines.getLineTop(last) else bottom
        val save = canvas.save()
        canvas.clipRect(0, scrollY, width, limit)
        super.onDraw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val lines = layout ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroll?.cancel()
                origin = scrollY
                down = event.y
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                val first = ReadingViewport.firstLine(lines.lineCount - 1, lines.lineCount, height, lines::getLineTop)
                val maximum = lines.getLineTop(first)
                scrollTo(0, (origin + down - event.y).roundToInt().coerceIn(0, maximum))
            }
            MotionEvent.ACTION_UP -> {
                val tap = abs(down - event.y) < slop
                val line = if (tap) lines.getLineForVertical(scrollY + event.y.toInt()) else {
                    val top = lines.getLineForVertical(scrollY)
                    val middle = (lines.getLineTop(top) + lines.getLineBottom(top)) / 2
                    val first = if (scrollY >= middle && top + 1 < lines.lineCount) top + 1 else top
                    ReadingViewport.dragFocus(first, lines.lineCount, height, lines::getLineTop)
                }
                dragging = false
                if (tap) performClick()
                Probe.seek?.invoke(lines.getLineStart(line), if (tap) SeekKind.TAP else SeekKind.DRAG)
                refresh(true)
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; refresh(true) }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        scroll?.cancel()
        super.onDetachedFromWindow()
    }
}
