package cn.songge.prompt.probe

import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

internal data class Palette(val dark: Boolean) {
    val canvas = if (dark) "#101016" else "#F6F6F9"
    val wash = if (dark) "#201E30" else "#ECEBFA"
    val sheet = if (dark) "#1C1C26" else "#FFFFFF"
    val ink = if (dark) "#F7F6FC" else "#181821"
    val body = if (dark) "#E5E4ED" else "#31313B"
    val muted = if (dark) "#A7A6B9" else "#666878"
    val rule = if (dark) "#30303F" else "#ECECF1"
    val accent = if (dark) "#C6BAFF" else "#5944D9"
    val pale = if (dark) "#312C4C" else "#EAE7FF"
    val main = if (dark) "#C6BAFF" else "#191921"
    val onMain = if (dark) "#181622" else "#FFFFFF"
    val theme = if (dark) R.style.PineDark else R.style.ProbeTheme
}

internal const val EMPTY = "#00000000"
internal val Context.readingPrefs get() = getSharedPreferences("reading", Context.MODE_PRIVATE)
internal fun Context.palette(reader: Boolean = false): Palette {
    val system = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    return resolvePalette(system, readingPrefs.getInt("appearance", 0),
        if (reader) readingPrefs.getInt("readerTheme", 2) else 0)
}

internal fun resolvePalette(system: Boolean, appearance: Int, readerTheme: Int): Palette {
    val app = when (appearance) {
        1 -> false
        2 -> true
        else -> system
    }
    val dark = when (readerTheme) {
        1 -> false
        2 -> true
        else -> app
    }
    return Palette(dark)
}

internal val highlights = listOf(
    "#C6BAFF" to "#5944D9", "#96C9FF" to "#145DC4",
    "#88F1C3" to "#006B52", "#FFBF78" to "#934300"
)
internal fun Context.highlight(dark: Boolean): String {
    val colors = highlights[readingPrefs.getInt("highlight", 0).coerceIn(highlights.indices)]
    return if (dark) colors.first else colors.second
}

internal fun TextView.bold() = apply { setTypeface(typeface, Typeface.BOLD) }
internal fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
internal fun Context.art(id: Int, tint: String, padding: Int = 0) = ImageView(this).apply {
    setImageResource(id)
    setColorFilter(Color.parseColor(tint))
    setPadding(dp(padding),dp(padding),dp(padding),dp(padding))
}
internal fun LinearLayout.block(view: View, gap: Int = 0) {
    addView(view, LinearLayout.LayoutParams(-1,-2).apply { topMargin = context.dp(gap) })
}
internal fun LinearLayout.rule(colors: Palette, left: Int = 0, right: Int = 0) {
    addView(View(context).apply { setBackgroundColor(Color.parseColor(colors.rule)) },
        LinearLayout.LayoutParams(-1,context.dp(1)).apply {
            marginStart = context.dp(left)
            marginEnd = context.dp(right)
        })
}
internal fun View.fitInsets() {
    setOnApplyWindowInsetsListener { v, ins ->
        @Suppress("DEPRECATION")
        v.setPadding(ins.systemWindowInsetLeft, ins.systemWindowInsetTop,
            ins.systemWindowInsetRight, ins.systemWindowInsetBottom)
        ins
    }
}

internal class Section(private val app: Context, title: Int, end: View? = null) :
    Dialog(app, app.palette().theme) {
    val content = app.column()
    init {
        val c = app.palette()
        val wrapper = app.column().apply {
            setBackgroundColor(Color.parseColor(c.canvas))
            fitInsets()
        }
        val head = app.row().apply {
            setPadding(app.dp(8), app.dp(6), app.dp(8), app.dp(6))
            addView(app.icon(R.drawable.ui_back, R.string.back, tint=c.ink) { dismiss() },app.dp(48),app.dp(48))
            addView(app.label(app.getString(title),21,c.ink).bold().apply {
                gravity = Gravity.CENTER
                isAccessibilityHeading = true
            },LinearLayout.LayoutParams(0,-2,1f))
            addView(end ?: View(app),app.dp(48),app.dp(48))
        }
        wrapper.block(head)
        content.setPadding(app.dp(18),0,app.dp(18),app.dp(10))
        wrapper.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(wrapper)
        window?.apply {
            setLayout(-1,-1)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
    }
}

@Suppress("DEPRECATION")
internal fun Context.semanticToggle(): Switch {
    val c = palette()
    return Switch(this).apply {
        text = getString(R.string.semantic_short)
        textSize = 16f
        minHeight = dp(56)
        setTextColor(Color.parseColor(c.ink))
        symbol(R.drawable.ui_wave,c.accent,21)
        tooltipText = getString(R.string.experimental)
        switchPadding = dp(6)
        switchMinWidth = dp(46)
        trackTintList = null
        thumbTintList = null
        trackDrawable = android.graphics.drawable.StateListDrawable().apply {
            fun track(color: String) = panel(color,20).apply { setSize(dp(46),dp(27)) }
            addState(intArrayOf(android.R.attr.state_checked),track("#6551EA"))
            addState(intArrayOf(),track(if(c.dark) "#4D4D5A" else "#B9BBC7"))
        }
        thumbDrawable = object : android.graphics.drawable.ShapeDrawable() {
            init {
                intrinsicWidth = dp(25)
                intrinsicHeight = dp(27)
                paint.color = Color.WHITE
            }

            override fun draw(canvas: android.graphics.Canvas) {
                canvas.drawCircle(bounds.exactCenterX(),bounds.exactCenterY(),dp(10).toFloat(),paint)
            }
        }
        splitTrack = false
        isChecked = readingPrefs.getBoolean("semantic", false)
        setOnCheckedChangeListener { _, value ->
            readingPrefs.edit().putBoolean("semantic",value).apply()
        }
    }
}
