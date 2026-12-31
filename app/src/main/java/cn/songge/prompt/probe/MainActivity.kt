package cn.songge.prompt.probe

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.WindowInsetsController
import android.os.Build
import android.widget.EditText
import android.widget.FrameLayout
import android.text.Editable
import android.text.TextWatcher
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.text.TextUtils
import kotlin.math.roundToInt

internal fun Context.dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
internal fun Context.panel(fill: String, radius: Int = 16) = GradientDrawable().apply {
    setColor(Color.parseColor(fill))
    cornerRadius = dp(radius).toFloat()
}
internal fun Context.label(value: String, size: Int, color: String) = TextView(this).apply {
    text = value
    textSize = size.toFloat()
    setTextColor(Color.parseColor(color))
}
internal fun Context.action(value: String, fill: String, color: String, click: () -> Unit) =
    Button(this).apply {
        text = value
        textSize = 15f
        setTextColor(Color.parseColor(color))
        isAllCaps = false
        background = surface(fill)
        setPadding(dp(10), 0, dp(10), 0)
        minWidth = 0
        minHeight = dp(44)
        stateListAnimator = null
        setOnClickListener { click() }
    }

enum class Mode(val title: Int, val mic: Boolean, val reading: Boolean = false) {
    READ(R.string.start, true, true),
    FLOAT(R.string.float_normal, true, true),
    LIVE(R.string.float_access, true, true),
    MIC(R.string.mic_only, true),
    WINDOW(R.string.window_only, false),
    NORMAL(R.string.test_normal, true),
    ACCESS(R.string.test_access, true);

    val accessible get() = this == ACCESS || this == LIVE
    val window get() = this != MIC && this != READ
}

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var home: ScrollView
    private lateinit var editor: EditText
    private lateinit var resume: android.widget.CheckBox
    private lateinit var drafts: Drafts
    private lateinit var draftTitle: Button
    private lateinit var meta: TextView
    private var editing = ""
    private var sendHome = false
    private var unregisterReaderBack: (() -> Unit)? = null
    private val saves = android.os.Handler(android.os.Looper.getMainLooper())
    private var dirty = false
    private val saveDraft = Runnable { flushDraft() }
    private var stage: LinearLayout? = null
    private var page: Reader? = null
    private var displayDialog: AlertDialog? = null
    private lateinit var headline: TextView
    private lateinit var transcript: TextView
    private lateinit var toggle: android.widget.ImageButton
    private lateinit var settingsButton: android.widget.ImageButton
    private lateinit var status: TextView
    private lateinit var stop: Button
    private val choices = mutableListOf<Button>()
    private var pending: Mode? = null
    private var previous: Boolean? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    private val colors by lazy { palette() }
    private val readingColors get() = palette(true)
    private lateinit var semantic: android.widget.Switch
    private var settingsPage: Section? = null
    private var diagnostics: DeviceCheckPage? = null
    private var reopenSettings = false
    private lateinit var meter: android.widget.ProgressBar
    private lateinit var percentLabel: TextView
    private lateinit var clock: android.widget.Chronometer

    private fun showSettings() {
        if (Probe.running) return
        hideKeyboard()
        val dialog = SettingsPage(this, {
            reopenSettings = true
            Probe.status = ""
            recreate()
        }, ::editTerms, ::showDiagnostics).build()
        settingsPage = dialog
        dialog.setOnDismissListener {
            settingsPage = null
            semantic.isChecked = readingPrefs.getBoolean("semantic",false)
        }
        dialog.show()
    }

    private fun showDiagnostics() {
        val page = DeviceCheckPage(this, ::begin, ::finishProbe)
        diagnostics = page
        page.dialog.setOnDismissListener { diagnostics = null }
        page.dialog.setOnCancelListener { if (Probe.quickTest) finishProbe() }
        page.render()
        page.dialog.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        flushDraft()
        super.onSaveInstanceState(outState)
        outState.putBoolean("settings", settingsPage?.isShowing == true || reopenSettings)
        outState.putInt("cursor", editor.selectionStart)
        outState.putInt("scroll", editor.scrollY)
    }

    override fun onDestroy() {
        unregisterReaderBack?.invoke()
        displayDialog?.dismiss()
        diagnostics?.dialog?.dismiss()
        settingsPage?.dismiss()
        super.onDestroy()
    }

    private fun hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            .hideSoftInputFromWindow(editor.windowToken, 0)
        editor.clearFocus()
    }

    private fun newDraft() {
        flushDraft()
        drafts.create()
        loadDraft()
        editor.requestFocus()
        editor.post {
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .showSoftInput(editor, 0)
        }
    }

    private fun scriptMenu() {
        flushDraft()
        hideKeyboard()
        val actions = listOf(R.string.rename,R.string.history,R.string.clear,R.string.move_trash)
        AlertDialog.Builder(this).setTitle(drafts.title(editing))
            .setItems(actions.map { getString(it) }.toTypedArray()) { _,index ->
                when (actions[index]) {
                    R.string.rename -> renameDraft()
                    R.string.clear -> if (editor.length() > 0) {
                        AlertDialog.Builder(this).setTitle(R.string.clear_confirm)
                            .setMessage(R.string.clear_note)
                            .setNegativeButton(R.string.cancel,null)
                            .setPositiveButton(R.string.clear) { _,_ -> editor.setText("") }.show()
                    }
                    R.string.history -> picker().history(editing)
                    R.string.move_trash -> picker().delete(editing)
                }
            }.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(colors.theme)
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.isNavigationBarContrastEnforced = false
        val c = colors
        val content = column().apply { setPadding(dp(18),dp(10),dp(18),dp(16)) }
        val header = row().apply {
            setPadding(dp(4),0,0,0)
            addView(android.widget.ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.pine_mark)
                background = panel("#191921",11)
            },dp(36),dp(36))
            addView(label(getString(R.string.app_name),24,c.ink).bold().apply {
                setPadding(dp(10),0,0,0)
            }, LinearLayout.LayoutParams(0,-2,1f))
        }
        settingsButton = icon(R.drawable.ui_gear,R.string.preferences,tint=c.ink) { showSettings() }
        header.addView(settingsButton,dp(48),dp(48))
        content.block(header)
        drafts = Drafts(this)
        val card = column().apply {
            background = panel(c.sheet,23).apply { setStroke(dp(1),Color.parseColor(c.rule)) }
            setPadding(dp(8),dp(8),dp(8),dp(4))
        }
        val bar = row().apply { setPadding(0,0,dp(2),dp(7)) }
        bar.addView(action(getString(R.string.scripts),EMPTY,c.accent) { library() }.apply {
            gravity = Gravity.CENTER_VERTICAL
            textSize = 16f
            minHeight = dp(48)
            symbol(R.drawable.ui_folder,c.accent,20,R.drawable.ui_down)
        })
        bar.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
        bar.addView(icon(R.drawable.ui_plus,R.string.new_draft,c.pale,c.accent) { newDraft() },dp(48),dp(48))
        card.block(bar)
        card.rule(c,11,11)
        draftTitle = action("",EMPTY,c.ink) { renameDraft() }.apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface,android.graphics.Typeface.BOLD)
            textSize = 20f
            minHeight = dp(50)
            symbol(0,c.muted,19,R.drawable.ui_edit)
        }
        card.block(draftTitle,6)
        editor = object : EditText(this) {
            override fun onDraw(canvas: android.graphics.Canvas) {
                val lines = layout
                if (isFocused || lines == null || !canScrollVertically(1)) {
                    super.onDraw(canvas)
                    return
                }
                val bottom = scrollY + height - paddingTop
                val last = lines.getLineForVertical(bottom - 1)
                val state = canvas.save()
                if (lines.getLineBottom(last) > bottom)
                    canvas.clipRect(0,scrollY,width,paddingTop + lines.getLineTop(last))
                super.onDraw(canvas)
                canvas.restoreToCount(state)
            }

            override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                if (canScrollVertically(-1) || canScrollVertically(1))
                    parent.requestDisallowInterceptTouchEvent(
                        event.actionMasked != android.view.MotionEvent.ACTION_UP &&
                            event.actionMasked != android.view.MotionEvent.ACTION_CANCEL)
                return super.dispatchTouchEvent(event)
            }
        }.apply {
            hint = getString(R.string.draft_hint)
            gravity = Gravity.TOP or Gravity.START
            textSize = 18f
            setTextColor(Color.parseColor(c.body))
            setHintTextColor(Color.parseColor(c.muted))
            background = null
            setPadding(dp(11), dp(2), dp(11), dp(8))
            setLineSpacing(dp(4).toFloat(), 1f)
            isVerticalScrollBarEnabled = true
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable) {
                    if (editing.isEmpty()) return
                    // One bounded batch even if typing never stops. Flush before changing drafts.
                    if (!dirty) {
                        dirty = true
                        saves.postDelayed(saveDraft, 300)
                    }
                    resume.visibility = View.GONE
                    meta.text = resources.getQuantityString(R.plurals.chars, s.length, s.length)
                    if (s.isEmpty()) flushDraft()
                }
            })

        }
        val editorHeight = (resources.configuration.screenHeightDp - 625).coerceIn(170,465)
        card.addView(editor,-1,dp(editorHeight))
        card.rule(c,11,11)
        val footer = row().apply { setPadding(dp(11),0,0,0) }
        meta = label("",13,c.muted).apply { symbol(R.drawable.ui_tick,c.accent,17) }
        footer.addView(meta,LinearLayout.LayoutParams(0,-2,1f))
        footer.addView(icon(R.drawable.ui_more,R.string.more_draft,tint=c.muted) { scriptMenu() },dp(48),dp(48))
        card.block(footer)
        content.block(card,14)
        resume = android.widget.CheckBox(this).apply {
            setTextColor(Color.parseColor(c.body))
            textSize = 14f
            minHeight = dp(40)
        }
        content.block(resume)
        loadDraft()
        semantic = semanticToggle().apply { setPadding(dp(7),0,dp(7),0) }
        content.block(semantic,8)
        fun launchButton(mode: Mode, glyph: Int): Button {
            val full = mode == Mode.READ
            val fg = if (full) c.onMain else c.accent
            val bg = if (full) c.main else c.pale
            return action(getString(mode.title),bg,fg) { begin(mode) }.apply {
                bold()
                textSize = if (full) 18f else 16f
                minHeight = dp(58)
                background = surface(bg,17)
                gravity = Gravity.CENTER
                setPadding(dp(5),dp(6),dp(5),dp(6))
                addOnLayoutChangeListener { _,l,_,r,_,_,_,_,_ ->
                    // Keep each label intact on narrow screens and at larger font scales.
                    val free = r - l - paint.measureText(text.toString()).toInt()
                    val iconSize = if (full) 21 else 19
                    // Use the same icon treatment for both overlay buttons.
                    val widest = if (full) text.toString() else getString(R.string.float_access)
                    val showIcon = r - l >= paint.measureText(widest) + dp(iconSize + 20)
                    if (showIcon != (compoundDrawablesRelative[0] != null)) {
                        symbol(if (showIcon) glyph else 0,fg,iconSize)
                    }
                    val inset = if (showIcon) (free - dp(iconSize + 8)) / 2 else dp(5)
                    if (paddingLeft != inset) setPadding(inset,dp(6),dp(5),dp(6))
                    gravity = if (showIcon) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
                }
                choices.add(this)
            }
        }
        content.block(launchButton(Mode.READ,R.drawable.ui_play),8)
        val overlays = row()
        overlays.addView(launchButton(Mode.FLOAT,R.drawable.ui_overlay),
            LinearLayout.LayoutParams(0,-1,1f).apply { marginEnd = dp(5) })
        overlays.addView(launchButton(Mode.LIVE,R.drawable.ui_access),
            LinearLayout.LayoutParams(0,-1,1f).apply { marginStart = dp(5) })
        content.block(overlays,12)
        status = label("",14,c.muted)
        content.block(status,10)
        stop = action(getString(R.string.stop_test),"#F8E1DB","#922917") { finishProbe() }
        content.block(stop,8)
        home = ScrollView(this).apply { addView(content); isFocusableInTouchMode = true }
        root = FrameLayout(this).apply {
            addView(home)
            fitInsets()
        }
        homeBackground()
        setContentView(root)
        home.requestFocus()
        if (savedInstanceState != null) {
            editor.setSelection(savedInstanceState.getInt("cursor").coerceIn(0,editor.length()))
            editor.post { editor.scrollTo(0,savedInstanceState.getInt("scroll")) }
            if (savedInstanceState.getBoolean("settings") && !Probe.running) showSettings()
        }
    }

    private fun homeBackground() {
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor(colors.wash),Color.parseColor(colors.canvas),Color.parseColor(colors.canvas)))
    }


    private fun flushDraft() {
        if (!dirty) return
        saves.removeCallbacks(saveDraft)
        dirty = false
        drafts.save(editing, editor.text.toString())
        updateDraftTitle()
    }

    private fun updateDraftTitle() {
        draftTitle.text = drafts.title(editing)
        draftTitle.contentDescription = getString(R.string.rename) + " · " + draftTitle.text
        meta.text = resources.getQuantityString(R.plurals.draft_count, editor.length(), editor.length())
    }

    private fun loadDraft() {
        // Handle a final IME edit delivered while the picker was opening.
        flushDraft()
        editing = ""
        editor.setText(drafts.body())
        editor.setSelection(0)
        editor.scrollTo(0, 0)
        editor.error = null
        editing = drafts.selected
        drafts.beginEdit()
        updateDraftTitle()
        showResume()
    }

    private fun showResume() {
        val at = drafts.position(editing)
        resume.visibility = if (at > 0) View.VISIBLE else View.GONE
        resume.isChecked = at > 0
        resume.text = getString(R.string.resume_short, at)
    }

    private fun picker() = DraftPicker(this,drafts,::loadDraft,::chooseBackup,::newDraft)

    private fun library() {
        flushDraft()
        hideKeyboard()
        picker().show()
    }

    @Suppress("DEPRECATION")
    private fun chooseBackup(restore: Boolean) {
        flushDraft()
        val request = Intent(if (restore) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        request.type = if (restore) "*/*" else "application/octet-stream"
        if (!restore) request.putExtra(Intent.EXTRA_TITLE, getString(R.string.archive_file) + System.currentTimeMillis() + ".sgdraft")
        val info = if (restore) getString(R.string.restore_note)
            else getString(R.string.backup_note)
        AlertDialog.Builder(this).setTitle(if (restore) getString(R.string.restore_local) else getString(R.string.backup_all))
            .setMessage(info).setNegativeButton(getString(R.string.cancel),null)
            .setPositiveButton(getString(R.string.pick_file)) { _, _ ->
                try {
                    startActivityForResult(request, if (restore) 72 else 71)
                } catch (_: android.content.ActivityNotFoundException) {
                    Toast.makeText(this, getString(R.string.no_picker), Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    @Deprecated("Uses the platform file chooser")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (resultCode != RESULT_OK || requestCode !in 71..72) return
        val uri = data?.data ?: return
        if (uri.scheme != "content") return
        val context = applicationContext.localized()
        val items = if (requestCode == 71) drafts.copies() else emptyList()
        kotlin.concurrent.thread(name = "draft-backup") {
            val message = try {
                val resolver = context.contentResolver
                if (requestCode == 71) {
                    Archive.write(requireNotNull(resolver.openOutputStream(uri,"wt")),items)
                    context.getString(R.string.backup_ok, items.size)
                } else {
                    val copies = Archive.read(requireNotNull(resolver.openInputStream(uri)))
                    val count = Drafts(context).restore(copies)
                    context.getString(R.string.restore_ok, count)
                }
            } catch (_: Exception) { getString(R.string.backup_fail) }
            runOnUiThread { Toast.makeText(context,message,Toast.LENGTH_LONG).show() }
        }
    }

    private fun editTerms() {
        val prefs = getSharedPreferences("reading", MODE_PRIVATE)
        val input = EditText(this).apply {
            minLines = 4
            maxLines = 8
            gravity = Gravity.TOP or Gravity.START
            textSize = 16f
            setText(prefs.getString("terms", ""))
            hint = getString(R.string.terms_hint)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        val frame = FrameLayout(this).apply {
            setPadding(dp(22), dp(8), dp(22), 0)
            addView(input)
        }
        val dialog = AlertDialog.Builder(this).setTitle(getString(R.string.terms))
            .setMessage(getString(R.string.terms_info))
            .setView(frame).setNegativeButton(getString(R.string.cancel), null).setPositiveButton(getString(R.string.save), null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val raw = input.text.toString().trim()
            try {
                Terms.definitions(raw)
                prefs.edit().putString("terms", raw).apply()
                dialog.dismiss()
            } catch (e: Terms.Invalid) {
                input.error = e.line?.let { getString(R.string.terms_invalid, it) } ?: getString(R.string.terms_limit)
            }
        }
    }

    private fun renameDraft() {
        flushDraft()
        val input = EditText(this).apply {
            isSingleLine = true
            hint = getString(R.string.rename_hint)
            filters = arrayOf(android.text.InputFilter.LengthFilter(50))
            setText(drafts.name(editing))
            selectAll()
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val frame = FrameLayout(this).apply {
            setPadding(dp(22), dp(8), dp(22), 0)
            addView(input)
        }
        AlertDialog.Builder(this).setTitle(getString(R.string.rename_title)).setView(frame)
            .setNegativeButton(getString(R.string.cancel), null).setPositiveButton(getString(R.string.save)) { _, _ ->
                drafts.rename(editing, input.text.toString())
                updateDraftTitle()
            }.show()
    }

    @Suppress("DEPRECATION")
    private fun darkBars(dark: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (dark) 0 else mask, mask)
        } else {
            window.decorView.systemUiVisibility = if (dark) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun setReaderRotation(active: Boolean) {
        val desired = if (active) readerRotation(ReadingDisplay.ROTATION.value(this))
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (requestedOrientation != desired) requestedOrientation = desired
    }

    private fun displayButton(option: ReadingDisplay): android.widget.ImageButton {
        val c = readingColors
        val button = icon(option.icon,option.title,c.rule,c.ink) {}
        fun update() {
            val index = option.value(this)
            val enabled = if (option == ReadingDisplay.MIRROR) index != 0 else index >= 2
            button.background = surface(if (enabled) c.pale else c.rule)
            button.setColorFilter(Color.parseColor(if (enabled) highlight(c.dark) else c.ink))
            button.contentDescription = getString(option.title) + " · " + getString(option.labels[index])
            button.tooltipText = button.contentDescription
        }
        update()
        button.setOnClickListener {
            displayDialog = AlertDialog.Builder(android.view.ContextThemeWrapper(this,c.theme))
                .setTitle(option.title)
                .setSingleChoiceItems(option.labels.map { getString(it) }.toTypedArray(),option.value(this)) { dialog, i ->
                    dialog.dismiss()
                    readingPrefs.edit().putInt(option.key,i).apply()
                    update()
                    if (option == ReadingDisplay.MIRROR) page?.applyMirror() else setReaderRotation(true)
                }.setNegativeButton(R.string.cancel,null).show()
        }
        return button
    }

    private fun showReading() {
        if (stage == null) {
            if (Build.VERSION.SDK_INT >= 33) {
                val dispatcher = onBackInvokedDispatcher
                val callback = android.window.OnBackInvokedCallback { readerBack() }
                dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
                unregisterReaderBack = { dispatcher.unregisterOnBackInvokedCallback(callback) }
            }
            home.visibility = View.GONE
            val c = readingColors
            val accent = highlight(c.dark)
            val wide = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE &&
                resources.configuration.screenWidthDp >= 540
            val container = column().apply {
                setPadding(dp(14),dp(if (wide) 3 else 10),dp(14),dp(if (wide) 4 else 22))
            }
            root.setBackgroundColor(Color.parseColor(c.canvas))
            darkBars(c.dark)
            headline = label("",15,accent).apply {
                symbol(R.drawable.ui_wave,accent,18)
                maxLines = 2
            }
            val top = row().apply { setPadding(dp(8),0,dp(6),0) }
            top.addView(headline,LinearLayout.LayoutParams(0,-2,1f))
            for (option in ReadingDisplay.entries) {
                top.addView(displayButton(option),LinearLayout.LayoutParams(dp(48),dp(48)).apply {
                    marginStart = dp(4)
                })
            }
            page = Reader(this)
            page?.addSizeControls(top)
            container.addView(top,-1,dp(if (wide) 54 else 60))
            container.addView(page,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=dp(if (wide) 4 else 12) })
            transcript = label("",14,c.muted).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8),0,dp(8),0)
                maxLines = 2
            }
            val progress = row().apply { setPadding(dp(8),0,dp(8),0) }
            if (wide) {
                transcript.maxLines = 1
                transcript.ellipsize = TextUtils.TruncateAt.END
                progress.addView(transcript, LinearLayout.LayoutParams(0,-2,1.6f))
            } else container.addView(transcript,-1,dp(52))
            clock = android.widget.Chronometer(this).apply {
                base = Probe.startedAt
                setTextColor(Color.parseColor(c.muted))
                start()
            }
            progress.addView(clock)
            meter = android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
                progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(accent))
                max = 100
            }
            progress.addView(meter,LinearLayout.LayoutParams(0,dp(7),1f).apply {
                marginStart=dp(14); marginEnd=dp(14)
            })
            percentLabel = label("",14,c.muted)
            progress.addView(percentLabel)
            container.addView(progress,-1,dp(if (wide) 28 else 34))
            val bar = row()
            fun control(drawable: Int, name: Int, fill: String = c.rule, tint: String = c.ink,
                        click: () -> Unit): android.widget.ImageButton {
                val size = if (wide) 48 else if (name == R.string.pause) 68 else 54
                val button = icon(drawable,name,fill,tint,click).apply { background = surface(fill,size/2) }
                val holder = FrameLayout(this)
                holder.addView(button,FrameLayout.LayoutParams(dp(size),dp(size),Gravity.CENTER))
                if (wide) top.addView(holder,LinearLayout.LayoutParams(dp(54),dp(52)))
                else bar.addView(holder,LinearLayout.LayoutParams(0,dp(72),1f))
                return button
            }
            control(R.drawable.ui_restart,R.string.rewind) { Probe.seek?.invoke(0, SeekKind.RESTART) }
            toggle = control(R.drawable.ui_pause,R.string.pause,accent,c.canvas) { Probe.pause?.invoke() }
            control(R.drawable.ui_overlay,R.string.float_btn) { showOverlay() }
            control(R.drawable.ui_stop,R.string.end,if(c.dark) "#382A30" else "#FDE6E5",
                if(c.dark) "#FF9289" else "#BC3F46") { finishProbe() }
            if (!wide) container.block(bar,9)
            stage = container
            root.addView(container)
            setReaderRotation(true)
        }
        page?.refresh()
        val percent = if (Probe.finished) 100 else
            (100L * Probe.focus.offset / Probe.script.length.coerceAtLeast(1)).toInt()
        headline.text = Probe.status
        percentLabel.text = getString(R.string.percent,percent)
        meter.progress = percent
        meter.contentDescription = getString(R.string.progress,Probe.status,percent)

        transcript.text = when {
            Probe.paused -> getString(R.string.seek_hint)
            Probe.recent.isBlank() -> getString(R.string.read_hint)
            else -> getString(R.string.heard, Probe.recent)
        }
        toggle.playState(Probe.paused, this)
    }

    private fun desktop() {
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            moveTaskToBack(true)
        }
    }

    private fun readerBack() {
        if (Probe.windowVisibility != null) desktop() else finishProbe()
    }

    // API 33+ uses the platform dispatcher registered in showReading().
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION")
    @Deprecated("Legacy system back for Android 10–12")
    override fun onBackPressed() {
        if (Probe.reading) readerBack() else super.onBackPressed()
    }

    private fun finishProbe() {
        val leave = Probe.reading && readingPrefs.getInt("afterEnd", 0) == 1
        stopService(Intent(this, MicService::class.java))
        if (leave) moveTaskToBack(true)
    }

    private fun hasWindowPermission(mode: Mode): Boolean {
        if (mode.accessible && PromptAccessibility.connected == null) {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.access_title))
                .setMessage(getString(R.string.access_note))
                .setPositiveButton(getString(R.string.access_consent)) { _, _ -> openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .setNegativeButton(getString(R.string.cancel), null).show()
            return false
        }
        if (mode == Mode.NORMAL && PromptAccessibility.connected != null) {
            AlertDialog.Builder(this)
                .setMessage(getString(R.string.disable_access))
                .setPositiveButton(getString(R.string.settings)) { _, _ -> openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .setNegativeButton(getString(R.string.cancel), null).show()
            return false
        }
        if (mode.window && !mode.accessible && !Settings.canDrawOverlays(this)) {
            openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return false
        }
        return true
    }

    private fun showOverlay() {
        val modes = listOf(Mode.FLOAT, Mode.LIVE)
        AlertDialog.Builder(this)
            .setTitle(R.string.float_btn)
            .setItems(modes.map { getString(it.title) }.toTypedArray()) { _, index ->
                val mode = modes[index]
                if (!hasWindowPermission(mode)) return@setItems
                try {
                    Probe.enableOverlay?.invoke(mode) ?: return@setItems
                    desktop()
                } catch (error: RuntimeException) {
                    Toast.makeText(this,getString(R.string.start_failed,error.javaClass.simpleName),Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.cancel,null).show()
    }

    private fun begin(mode: Mode) {
        flushDraft()
        if (Probe.running) return
        if (mode.reading) {
            if (editor.text.none { it.isLetterOrDigit() }) {
                editor.error = getString(R.string.empty_script)
                return
            }
            if (editor.length() > 30000) {
                editor.error = getString(R.string.too_long)
                return
            }
            editor.clearFocus()
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(editor.windowToken, 0)
        }
        if (!hasWindowPermission(mode)) return
        if (mode.mic && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pending = mode
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        val intent = Intent(this, MicService::class.java).setAction(mode.name)
            .putExtra("resume", mode.reading && resume.visibility == View.VISIBLE && resume.isChecked)
        try {
            sendHome = mode.reading && mode.window
            if (mode != Mode.MIC) {
                diagnostics?.dialog?.dismiss()
                settingsPage?.dismiss()
            }
            if (mode.mic) startForegroundService(intent) else startService(intent)
            if (mode.reading) drafts.beginEdit()
        } catch (e: RuntimeException) {
            sendHome = false
            status.visibility = View.VISIBLE
            status.text = getString(R.string.start_failed, e.javaClass.simpleName)
            if (diagnostics != null) Toast.makeText(this, status.text, Toast.LENGTH_LONG).show()
        }
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.permission_help), Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        val mode = pending
        pending = null
        if (mode != null && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            begin(mode)
        } else {
            status.visibility = View.VISIBLE
            status.setText(R.string.need_mic)
            if (diagnostics != null) Toast.makeText(this, R.string.need_mic, Toast.LENGTH_LONG).show()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) darkBars(if (stage != null) readingColors.dark else colors.dark)
    }

    override fun onStart() {
        super.onStart()
        Probe.readerVisible = true
        if (!sendHome) Probe.windowVisibility?.invoke(false)
        if (!Probe.running) showResume()
        Probe.observer = ::render
        render()
    }

    private fun render() {
        if (sendHome && Probe.running && Probe.windowVisibility != null) {
            sendHome = false
            desktop()
            return
        }
        if (!Probe.running) sendHome = false
        if (Probe.reading) {
            showReading()
            return
        }
        stage?.let {
            displayDialog?.dismiss()
            displayDialog = null
            setReaderRotation(false)
            unregisterReaderBack?.invoke()
            unregisterReaderBack = null
            root.removeView(it)
            page = null
            stage = null
            clock.stop()
            homeBackground()
            darkBars(colors.dark)
            home.visibility = View.VISIBLE
            showResume()
            previous = null
        }
        status.visibility = if (Probe.status.isEmpty() || Probe.status == getString(R.string.ended)) View.GONE else View.VISIBLE
        status.text = Probe.status
        status.setOnClickListener(null)
        status.isClickable = false
        if (!Probe.running && Probe.status == getString(R.string.ended) &&
            getSharedPreferences("results", MODE_PRIVATE).getString("result",null) == CheckResult.MUTED.name) {
            status.visibility = View.VISIBLE
            status.setText(R.string.check_notice)
            status.setOnClickListener { showDiagnostics() }
        }
        if (previous != Probe.running) {
            previous = Probe.running
            settingsButton.isEnabled = !Probe.running
            stop.visibility = if (Probe.running) View.VISIBLE else View.GONE
            if (Probe.running) home.post { home.fullScroll(View.FOCUS_DOWN) }
            choices.forEach {
                it.isEnabled = !Probe.running
                it.alpha = if (Probe.running) 0.45f else 1f
            }
        }
        if (Probe.quickTest || Probe.showCheck) {
            Probe.showCheck = false
            diagnostics?.render() ?: showDiagnostics()
        } else if (!Probe.running) {
            diagnostics?.render()
        }
    }

    override fun onResume() {
        super.onResume()
        Probe.readerResumed = true
        val deferred = Probe.deferredCapture
        Probe.deferredCapture = null
        deferred?.invoke()
    }

    override fun onPause() {
        Probe.readerResumed = false
        flushDraft()
        super.onPause()
    }

    override fun onStop() {
        flushDraft()
        Probe.observer = null
        // An attached overlay owns the session when the editor leaves the screen.
        if (!isChangingConfigurations) {
            Probe.readerVisible = false
            if (Probe.reading && Probe.windowVisibility == null && !Probe.paused) {
                Probe.pause?.invoke()
            }
        }
        sendHome = false
        Probe.windowVisibility?.invoke(true)
        super.onStop()
    }
}
