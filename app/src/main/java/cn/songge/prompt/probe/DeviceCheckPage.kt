package cn.songge.prompt.probe

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

internal class DeviceCheckPage(private val app: Context, private val begin: (Mode) -> Unit,
                              private val stop: () -> Unit) {
    val dialog = Section(app, R.string.diagnostics)
    private val body = app.column()
    private val c = app.palette()
    private val scroll = ScrollView(app)
    private var countdown: TextView? = null
    private var showReading = false

    init {
        scroll.addView(body)
        dialog.content.addView(scroll,-1,-1)
    }

    private fun card() = app.column().apply {
        background = app.panel(c.sheet,19)
        val pad = app.dp(17)
        setPadding(pad,pad,pad,pad)
        body.block(this,12)
    }

    private fun fold(title: Int, contents: LinearLayout) = with(app) {
        contents.visibility = View.GONE
        val arrow = art(R.drawable.ui_down,c.muted)
        body.block(row().apply {
            minimumHeight = dp(52)
            background = surface(EMPTY)
            setPadding(dp(6),0,dp(6),0)
            addView(label(getString(title),16,c.ink),LinearLayout.LayoutParams(0,-2,1f))
            addView(arrow,dp(22),dp(22))
            setOnClickListener {
                val open = contents.visibility == View.GONE
                contents.visibility = if (open) View.VISIBLE else View.GONE
                arrow.rotation = if (open) 180f else 0f
                if (open) scroll.post { scroll.smoothScrollTo(0, top) }
            }
        })
        body.block(contents)
    }

    fun render(): Unit = with(app) {
        if (Probe.quickTest && countdown != null) {
            countdown?.text = Probe.status
            return@with
        }
        body.removeAllViews()
        scroll.scrollTo(0,0)
        countdown = null
        val top = card()
        if (Probe.quickTest) {
            showReading = false
            top.block(label(getString(R.string.check_listen),21,c.ink).bold())
            countdown = label(Probe.status,17,c.accent).also { top.block(it,14) }
            top.block(label(getString(R.string.check_private),14,c.muted),12)
            top.block(action(getString(R.string.stop_test),c.pale,c.accent,stop),18)
            return@with
        }
        val reading = getSharedPreferences("follow_report",Context.MODE_PRIVATE)
        val p = if (showReading) reading else getSharedPreferences("results",Context.MODE_PRIVATE)
        val mode = Mode.entries.find { it.name == p.getString("mode",null) }
        val result = CheckResult.entries.find { it.name == p.getString("result",null) }
        val (title,tip) = when (result) {
            CheckResult.SOUND -> R.string.check_sound to
                if (mode == Mode.MIC) R.string.check_tip_mic else R.string.check_tip_sound
            CheckResult.QUIET -> R.string.check_quiet to R.string.check_tip_quiet
            CheckResult.SHORT -> R.string.check_short to R.string.check_tip_short
            CheckResult.WINDOW -> R.string.check_window to R.string.check_tip_window
            CheckResult.ERROR -> R.string.check_error to R.string.check_tip_error
            CheckResult.MUTED -> R.string.check_muted to
                if (mode == Mode.FLOAT || mode == Mode.NORMAL) R.string.check_tip_muted else R.string.check_tip_busy
            null -> R.string.check_empty to R.string.check_intro
        }
        if (mode != null) {
            val date = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,resources.configuration.locales[0])
            val time = date.format(Date(p.getLong("checkedAt",0)))
            val heading = if (showReading) R.string.check_reading_title else R.string.check_last
            top.block(label(getString(heading) + "  ·  " + time,13,c.muted))
        }
        top.block(label(getString(title),21,c.ink).bold(),6)
        if (mode != null) {
            val type = p.getInt("inputType",-1)
            val details = listOf(getString(mode.title),if (type < 0) "" else resources.inputName(type),
                getString(R.string.elapsed,p.getLong("duration",0))).filter { it.isNotBlank() }
            top.block(label(details.joinToString(" · "),14,c.accent),8)
            if (mode.window && result != CheckResult.WINDOW) {
                val opened = p.getBoolean("attached",false)
                top.block(label(getString(if (opened) R.string.check_window else R.string.check_failed_window),14,c.body),4)
            }
        }
        top.block(label(getString(tip),15,c.body).apply { setLineSpacing(dp(3).toFloat(),1f) },10)
        top.block(action(getString(R.string.check_quick),c.main,c.onMain) { begin(Mode.MIC) },16)
        if (showReading || (mode?.reading == false && reading.contains("result"))) {
            val toggle = if (showReading) R.string.check_latest else R.string.check_reading
            top.block(action(getString(toggle),c.pale,c.accent) {
                showReading = !showReading
                render()
            },8)
        }
        val access = card()
        access.block(label(getString(R.string.check_permissions),16,c.ink).bold())
        fun line(icon: Int, name: Int, enabled: Boolean, service: Boolean = false) {
            val status = when {
                service -> if (enabled) R.string.check_connected else R.string.check_disconnected
                enabled -> R.string.check_granted
                else -> R.string.check_denied
            }
            access.block(row().apply {
                minimumHeight = dp(41)
                addView(art(icon,c.accent),dp(20),dp(20))
                addView(label(getString(name),15,c.body).apply { setPadding(dp(10),0,dp(6),0) },
                    LinearLayout.LayoutParams(0,-2,1f))
                addView(label(getString(status),14,if (enabled) c.accent else c.muted))
            },4)
        }
        line(R.drawable.ui_wave,R.string.check_mic,
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        line(R.drawable.ui_overlay,R.string.float_normal,Settings.canDrawOverlays(app))
        line(R.drawable.ui_access,R.string.float_access,PromptAccessibility.connected != null,true)
        access.block(label(getString(R.string.check_optional),13,c.muted),8)
        body.block(View(app),10)
        fold(R.string.check_manual,column().apply {
            for (m in listOf(Mode.WINDOW, Mode.NORMAL, Mode.ACCESS)) {
                block(action(getString(m.title),c.pale,c.accent) { begin(m) },6)
            }
        })
        val technical = p.getString(if (showReading) "summary" else "last",null)
        if (!technical.isNullOrEmpty()) {
            body.rule(c)
            fold(R.string.check_details,column().apply {
                block(label(technical,14,c.body).apply { setTextIsSelectable(true) },6)
            })
        }
    }
}
