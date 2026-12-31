package cn.songge.prompt.probe

import android.content.Context
import android.graphics.PixelFormat
import android.content.Intent
import android.widget.Toast
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import kotlin.math.roundToInt

internal class PromptWindow(
    private val context: Context,
    private val accessible: Boolean,
    private val finish: () -> Unit
) {
    private val ui = context.localized()
    private val manager = context.getSystemService(WindowManager::class.java)
    private fun dp(value: Int) = context.dp(value)
    private val geometry = context.getSharedPreferences("overlay", Context.MODE_PRIVATE)
    private var width = context.resources.displayMetrics.widthPixels
    private var height = context.resources.displayMetrics.heightPixels
    private val orientation get() = if (height >= width) "portrait" else "landscape"
    private val accent = context.highlight(true)
    private val timeout = context.readingPrefs.getInt("toolbar",3).coerceIn(0,10) * 1000L
    private var controlsHidden = false
    private var touching = false
    private var restoreTap = false
    private val header = context.row()
    private val panel: LinearLayout = object : LinearLayout(context) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                touching = true
                removeCallbacks(hide)
                restoreTap = controlsHidden
                if (controlsHidden) showControls()
            }
            // The first tap only reveals the toolbar. It must not move the cursor.
            val handled = restoreTap || super.dispatchTouchEvent(ev)
            if (!handled || ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                touching = false
                restoreTap = false
                scheduleHide()
            }
            return handled
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        background = context.panel("#10101D",20).apply {
            alpha = context.readingPrefs.getInt("opacity",80).coerceIn(40,100)*255/100
        }
        setPadding(dp(11),dp(8),dp(11),dp(8))
    }
    private val hide = Runnable {
        if (!mayHide()) return@Runnable
        // The weighted reader fills the freed space without changing the window bounds.
        controlsHidden = true
        header.visibility = View.GONE
        controls.visibility = View.GONE
        info.visibility = View.GONE
        panel.contentDescription = ui.getString(R.string.restore_bar)
    }

    private fun mayHide(): Boolean = timeout > 0 && Probe.reading && !Probe.paused &&
        Probe.audioReady && !controlsHidden && !touching && restore == null && panel.isShown &&
        !context.getSystemService(android.view.accessibility.AccessibilityManager::class.java).isTouchExplorationEnabled

    private fun scheduleHide() {
        panel.removeCallbacks(hide)
        if (mayHide()) panel.postDelayed(hide,timeout)
    }

    private fun showControls() {
        if (!controlsHidden) return
        controlsHidden = false
        panel.contentDescription = null
        header.visibility = View.VISIBLE
        controls.visibility = View.VISIBLE
        info.visibility = View.VISIBLE
    }

    private var wasReady = false
    private var wasPaused = false
    private val info = context.label("", 14, accent).apply { minLines = 2 }
    private var reader: Reader? = null
    private var pause: android.widget.ImageButton? = null
    private val controls = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val params = layout(minOf(dp(358), width - dp(24)), dp(if (Probe.reading) 316 else 206))
    private var restore: View? = null
    private val restoreParams = layout(dp(98), dp(48))
    private var lastHeight = 0

    private fun layout(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        if (accessible) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = (this@PromptWindow.width - w) / 2
        y = dp(44)
    }

    private fun loadBounds() {
        if (!Probe.reading) return
        val defaultW = minOf(dp(358), width - dp(24))
        val raw = WindowBounds(
            geometry.getInt("$orientation-x", (width - defaultW) / 2),
            geometry.getInt("$orientation-y", dp(44)),
            geometry.getInt("$orientation-w", defaultW),
            geometry.getInt("$orientation-h", dp(316))
        )
        val box = raw.fit(width, height, dp(286), dp(248))
        params.x = box.x
        params.y = box.y
        params.width = box.width
        params.height = box.height
    }

    private fun saveBounds() {
        if (Probe.reading && restore == null) geometry.edit()
            .putInt("$orientation-x",params.x).putInt("$orientation-y",params.y)
            .putInt("$orientation-w",params.width).putInt("$orientation-h",params.height).apply()
    }

    fun reflow() {
        if (!Probe.reading || !panel.isAttachedToWindow) return
        showControls()
        width = context.resources.displayMetrics.widthPixels
        height = context.resources.displayMetrics.heightPixels
        loadBounds()
        scheduleHide()
        restore?.let {
            lastHeight = params.height
            restoreParams.x = params.x
            val locked = controls.visibility == View.GONE
            if (locked) params.height -= dp(48)
            restoreParams.y = params.y + if (locked) params.height else 0
            manager.updateViewLayout(it, restoreParams)
        }
        manager.updateViewLayout(panel, params)
    }

    fun show() {
        loadBounds()
        val title = if (accessible) R.string.access_short else R.string.normal_short
        val handle = context.label(ui.getString(title), 14, "#D0CEDB").apply {
            symbol(R.drawable.ui_grip, "#C1BFCE", 22)
            compoundDrawablePadding = 0
            contentDescription = ui.getString(R.string.drag)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        handle.gravity = Gravity.CENTER_VERTICAL
        drag(handle, false)
        val top = header
        top.addView(handle, LinearLayout.LayoutParams(0, -1, 1f))
        if (Probe.reading) {
            reader = Reader(context, floating = true)
            reader?.addSizeControls(top)
        }
        fun openEditor() {
            try {
                context.startActivity(Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                })
            } catch (_: RuntimeException) {
                Toast.makeText(context, ui.getString(R.string.open_hint), Toast.LENGTH_SHORT).show()
            }
        }
        val open = context.icon(R.drawable.ui_fullscreen, R.string.open_app, "#393451", accent, ::openEditor)
        open.setPadding(0, 0, 0, 0)
        top.addView(open, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(5) })
        panel.addView(top, -1, dp(52))
        if (Probe.reading) {
            info.minLines = 1
            info.maxLines = 1
            info.ellipsize = android.text.TextUtils.TruncateAt.END
            info.setPadding(dp(4), 0, dp(4), dp(4))
            panel.addView(reader, LinearLayout.LayoutParams(-1, 0, 1f))
        } else panel.addView(context.label(ui.getString(R.string.sample), 20, "#FFFFFF"),
            LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(info, -1, -2)
        fun button(drawable: Int, title: Int, fill: String = "#373742", tint: String = "#F3F2FC",
                   click: () -> Unit) = context.icon(drawable, title, fill, tint, click).also {
            controls.addView(it, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(4) })
        }
        if (Probe.reading) {
            pause = button(R.drawable.ui_pause, R.string.pause, accent, "#101016") { Probe.pause?.invoke() }
        }
        button(R.drawable.ui_lock, R.string.lock) { tuck(false) }
        button(R.drawable.ui_minimize, R.string.minimize) { tuck(true) }
        button(R.drawable.ui_stop, R.string.end, "#493438", "#FFB6AC") {
            // Launch from the user tap while the overlay is still visible.
            if (Probe.reading && context.readingPrefs.getInt("afterEnd", 0) == 0) openEditor()
            finish()
        }
        val grip = android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ui_resize)
            setColorFilter(android.graphics.Color.parseColor("#C6BFE4"))
            contentDescription = ui.getString(R.string.resize)
        }
        drag(grip, true)
        controls.addView(grip, dp(48), dp(48))
        panel.addView(controls, -1, dp(48))
        manager.addView(panel, params)
        panel.post { scheduleHide() }
    }

    private fun drag(view: View, resize: Boolean) {
        var startX = 0f
        var startY = 0f
        var fromX = 0
        var fromY = 0
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    fromX = if (resize) params.width else params.x
                    fromY = if (resize) params.height else params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val x = fromX + (event.rawX - startX).roundToInt()
                    val y = fromY + (event.rawY - startY).roundToInt()
                    if (resize) {
                        params.width = x.coerceIn(minOf(dp(286), width - params.x), width - params.x)
                        params.height = y.coerceIn(minOf(dp(if (Probe.reading) 248 else 206), height - params.y), height - params.y)
                    } else {
                        params.x = x.coerceIn(0, width - params.width)
                        params.y = y.coerceIn(0, height - params.height)
                    }
                    manager.updateViewLayout(panel, params)
                }
                MotionEvent.ACTION_UP -> {
                    saveBounds()
                    if (event.rawX == startX && event.rawY == startY) target.performClick()
                }
            }
            true
        }
    }

    private fun tuck(minimize: Boolean) {
        if (restore != null) return
        panel.removeCallbacks(hide)
        val chip = context.action(if (minimize) ui.getString(R.string.expand) else ui.getString(R.string.unlock), "#5242B8", "#FFFFFF") {
            restore?.let { manager.removeView(it) }
            restore = null
            panel.visibility = View.VISIBLE
            controls.visibility = View.VISIBLE
            params.height = lastHeight
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.alpha = 1f
            manager.updateViewLayout(panel, params)
            scheduleHide()
        }
        lastHeight = params.height
        restoreParams.x = params.x
        restoreParams.y = if (minimize) params.y else params.y + params.height - dp(48)
        try {
            manager.addView(chip, restoreParams)
        } catch (_: RuntimeException) {
            finish()
            return
        }
        restore = chip
        if (minimize) {
            panel.visibility = View.GONE
        } else {
            controls.visibility = View.GONE
            params.height -= dp(48)
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            params.alpha = 0.75f
            manager.updateViewLayout(panel, params)
        }
    }

    fun display(visible: Boolean) {
        if (!visible) {
            panel.removeCallbacks(hide)
            showControls()
        }
        panel.visibility = when {
            !visible -> View.GONE
            restore != null && controls.visibility == View.VISIBLE -> View.GONE
            else -> View.VISIBLE
        }
        restore?.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            reader?.applyMirror()
            reader?.post { reader?.refresh(true); scheduleHide() }
        }
    }

    fun update(text: String, muted: Boolean) {
        if (Probe.audioReady != wasReady || Probe.paused != wasPaused) {
            wasReady = Probe.audioReady
            wasPaused = Probe.paused
            if (!wasReady) showControls()
            scheduleHide()
        }
        if (Probe.reading && muted && !accessible) {
            info.maxLines = 3
            info.setTextColor(android.graphics.Color.parseColor("#FFDC9D"))
            val hint = if (PromptAccessibility.connected == null) R.string.muted_enable
                else R.string.muted_switch
            info.text = ui.getString(hint)
        } else {
            if (Probe.reading && info.maxLines != 1) {
                info.maxLines = 1
                info.setTextColor(android.graphics.Color.parseColor(accent))
            }
            info.text = text
        }
        pause?.playState(Probe.paused, ui)
        reader?.refresh()
    }

    fun close() {
        panel.removeCallbacks(hide)
        restore?.let { if (it.isAttachedToWindow) manager.removeViewImmediate(it) }
        if (panel.parent != null) manager.removeViewImmediate(panel)
    }
}
