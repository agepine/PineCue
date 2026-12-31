package cn.songge.prompt.probe

import android.app.AlertDialog
import android.content.Context
import android.view.View
import android.widget.*

internal class SettingsPage(
    private val app: Context,
    private val reload: () -> Unit,
    private val terms: () -> Unit,
    private val diagnostics: () -> Unit
) {
    private val p = app.readingPrefs
    private val c = app.palette()
    private lateinit var box: LinearLayout
    private val body = app.column()
    private fun str(id: Int) = app.getString(id)
    private fun group(title: Int) = with(app) {
        body.block(label(str(title),14,c.muted).apply {
            setPadding(dp(8),dp(15),0,dp(8))
            isAccessibilityHeading = true
        })
        box = column().apply { background = panel(c.sheet,19) }
        body.block(box)
    }

    private fun item(id: Int, glyph: Int, value: String = "", click: (TextView) -> Unit) = with(app) {
        if (box.childCount > 0) box.rule(c,52)
        val trailing = label(value,14,c.muted).apply { maxWidth = dp(150) }
        box.block(row().apply {
            minimumHeight = dp(58)
            setPadding(dp(16),dp(7),dp(12),dp(7))
            background = surface(EMPTY)
            addView(art(glyph,c.accent),dp(21),dp(21))
            addView(label(str(id),16,c.ink).apply { setPadding(dp(12),0,dp(5),0) },
                LinearLayout.LayoutParams(0,-2,1f))
            addView(trailing)
            addView(art(R.drawable.ui_next,c.muted,2),dp(21),dp(21))
            setOnClickListener { click(trailing) }
        })
    }

    private fun choice(id: Int, glyph: Int, key: String, labels: List<String>, default: Int = 0,
                       values: List<Int> = labels.indices.toList(), note: Int = 0) = with(app) {
        fun index() = values.indexOf(p.getInt(key,default)).coerceAtLeast(0)
        item(id,glyph,labels[index()]) { value ->
            val dialog = AlertDialog.Builder(app).setTitle(id)
                .setSingleChoiceItems(labels.toTypedArray(),index()) { d, i ->
                    d.dismiss()
                    p.edit().putInt(key,values[i]).apply()
                    value.text = labels[i]
                    if (key == "appearance") reload()
                }.setNegativeButton(R.string.cancel,null)
            if (note != 0) dialog.setView(label(str(note),14,c.muted).apply {
                setPadding(dp(24),dp(10),dp(24),dp(6))
            })
            dialog.show()
        }
    }

    private fun sizes() = app.getString(R.string.size_value,p.getInt("screenSize",27),p.getInt("overlaySize",21))

    private fun editSizes(trailing: TextView) = with(app) {
        val panel = column().apply { setPadding(dp(16),dp(8),dp(16),0) }
        fun slider(title: Int, initial: Int, range: IntRange): SeekBar {
            val caption = label("",16,c.ink)
            panel.block(caption,10)
            return SeekBar(app).apply {
                min = range.first
                max = range.last
                progress = initial
                contentDescription = str(title)
                fun update() { caption.text = getString(R.string.size_sample,str(title),progress) }
                update()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) = update()
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
                panel.addView(this,-1,dp(48))
            }
        }
        val screen = slider(R.string.screen_label,p.getInt("screenSize",27),17..47)
        val overlay = slider(R.string.overlay_group,p.getInt("overlaySize",21),15..35)
        AlertDialog.Builder(app).setTitle(R.string.size).setView(panel)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save) { _,_ ->
                p.edit().putInt("screenSize",screen.progress).putInt("overlaySize",overlay.progress).apply()
                trailing.text = sizes()
            }.show()
    }

    private fun showTrace() = with(app) {
        val page = Section(app,R.string.trace)
        val report = getSharedPreferences("follow_report", Context.MODE_PRIVATE)
        val scroll = ScrollView(app)
        val content = column()
        page.content.addView(scroll,-1,-1)
        scroll.addView(content)
        val summary = label(report.getString("summary",null) ?: str(R.string.no_results),14,c.body)
        val timeline = label("",14,c.ink).apply { setTextIsSelectable(true) }
        val filter = CheckBox(app).apply {
            text = str(R.string.trace_filter)
            setTextColor(android.graphics.Color.parseColor(c.body))
            isChecked = true
        }
        fun showEvents() {
            val rows = report.getString("events",null).orEmpty()
            filter.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
            timeline.text = rows.split("\n\n")
                .filterNot { filter.isChecked && it.startsWith("T|") }
                .joinToString("\n\n") { it.substringAfter('|') }
        }
        filter.setOnCheckedChangeListener { _,_ -> showEvents() }
        content.block(CheckBox(app).apply {
            text = str(R.string.trace_enable)
            setTextColor(android.graphics.Color.parseColor(c.ink))
            isChecked = p.getBoolean("traceEnabled",false)
            setOnCheckedChangeListener { _,checked ->
                p.edit().putBoolean("traceEnabled",checked).apply()
                if (!checked) {
                    report.edit().remove("events").apply()
                    showEvents()
                }
            }
        })
        content.block(label(str(R.string.trace_note),13,c.muted),4)
        content.block(label(str(R.string.trace_recent),16,c.ink).bold(),18)
        content.block(summary,10)
        content.block(filter,8)
        content.block(timeline,8)
        showEvents()
        page.show()
    }

    fun build(): Section = with(app) {
        val page = Section(app,R.string.preferences)
        val scroll = ScrollView(app)
        scroll.addView(body)
        page.content.addView(scroll,-1,-1)
        group(R.string.read_mode)
        box.block(semanticToggle().apply {
            text = str(R.string.semantic)
            setPadding(dp(16),0,dp(16),0)
        })
        item(R.string.trace,R.drawable.ui_tune) { showTrace() }
        choice(R.string.after_end, R.drawable.ui_stop, "afterEnd",
            listOf(R.string.end_editor, R.string.end_close).map(::str), note = R.string.end_note)
        item(R.string.terms,R.drawable.ui_book) { terms() }
        item(R.string.size,R.drawable.ui_size,sizes()) { editSizes(it) }
        for (option in ReadingDisplay.entries) {
            choice(option.title, option.icon, option.key, option.labels.map(::str), note = option.note)
        }
        choice(R.string.reading_bg,R.drawable.ui_layers,"readerTheme",
            listOf(R.string.same_as_app,R.string.light,R.string.dark).map(::str),2)
        choice(R.string.highlight,R.drawable.ui_wave,"highlight",
            listOf(R.string.lavender,R.string.sky,R.string.jade,R.string.gold).map(::str))
        group(R.string.overlay_group)
        item(R.string.diagnostics,R.drawable.ui_wave,str(R.string.check_auto)) { diagnostics() }
        val levels = listOf(40,55,70,80,90,100)
        choice(R.string.opacity,R.drawable.ui_layers,"opacity",levels.map { getString(R.string.percent,it) },80,levels)
        val seconds = listOf(0,3,5,10)
        choice(R.string.toolbar,R.drawable.ui_timer,"toolbar",seconds.map {
            if (it == 0) str(R.string.always) else getString(R.string.after_seconds,it)
        },3,seconds,R.string.hide_note)
        group(R.string.general)
        choice(R.string.appearance,R.drawable.ui_moon,"appearance",
            listOf(R.string.system_theme,R.string.light,R.string.dark).map(::str))
        item(R.string.language,R.drawable.ui_globe,str(R.string.lang_current)) {
            AlertDialog.Builder(app).setTitle(R.string.language)
                .setSingleChoiceItems(arrayOf("简体中文","English"),if (english()) 1 else 0) { d,i ->
                    d.dismiss()
                    if ((i == 1) != english()) {
                        p.edit().putBoolean("english",i == 1).apply()
                        reload()
                    }
                }.setView(label(str(R.string.lang_note),14,c.muted).apply {
                    setPadding(dp(24),dp(10),dp(24),dp(6))
                }).setNegativeButton(R.string.cancel,null).show()
        }
        item(R.string.about, R.drawable.ui_info) { showAbout() }
        body.block(label(str(R.string.offline_languages),13,c.muted).apply {
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setPadding(0,dp(18),0,dp(16))
        })
        page
    }
}
