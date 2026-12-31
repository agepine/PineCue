package cn.songge.prompt.probe

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import android.widget.ImageButton
import android.widget.TextView
import java.util.Locale

internal fun Context.english() = getSharedPreferences("reading", Context.MODE_PRIVATE)
    .getBoolean("english", false)

// Use the same locale for activity, service and accessibility windows without changing the device.
internal fun Context.localized(): Context {
    val locale = if (english()) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
    if (resources.configuration.locales[0] == locale) return this
    return createConfigurationContext(Configuration().apply { setLocale(locale) })
}

internal fun Context.surface(fill: String, radius: Int = 12) = RippleDrawable(
    ColorStateList.valueOf(0x306551EA), panel(fill, radius), panel("#FFFFFF", radius)
)

internal fun TextView.symbol(start: Int, color: String, size: Int = 20, end: Int = 0) {
    fun glyph(id: Int) = if (id == 0) null else context.getDrawable(id)?.mutate()?.apply {
        setTint(Color.parseColor(color))
        setBounds(0, 0, context.dp(size), context.dp(size))
    }
    compoundDrawablePadding = context.dp(8)
    setCompoundDrawablesRelative(glyph(start), null, glyph(end), null)
}

internal fun ImageButton.glyph(drawable: Int, title: String) {
    if (contentDescription == title) return
    setImageResource(drawable)
    contentDescription = title
    tooltipText = title
}

internal fun Context.icon(drawable: Int, name: Int, fill: String = "#00000000",
                          tint: String = "#6551EA", click: () -> Unit) = ImageButton(this).apply {
    background = surface(fill)
    setPadding(0, 0, 0, 0)
    setColorFilter(Color.parseColor(tint))
    glyph(drawable, localized().getString(name))
    setOnClickListener { click() }
}

internal fun ImageButton.playState(paused: Boolean, ui: Context) {
    if (paused) glyph(R.drawable.ui_play, ui.getString(R.string.resume))
    else glyph(R.drawable.ui_pause, ui.getString(R.string.pause))
}
