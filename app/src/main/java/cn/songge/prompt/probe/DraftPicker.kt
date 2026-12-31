package cn.songge.prompt.probe

import android.app.Activity
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class DraftPicker(
    private val app: Activity,
    private val store: Drafts,
    private val changed: () -> Unit,
    private val backup: (Boolean) -> Unit,
    private val newDraft: () -> Unit
) {
    private val colors = app.palette()
    private val worker by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { job -> Thread(job, "draft-search") }
    }
    private val pending = Runnable { populate() }
    private var job: java.util.concurrent.Future<*>? = null
    private var request = 0

    private fun invalidateSearch() {
        request++
        search.removeCallbacks(pending)
        job?.cancel(true)
    }
    private val dialog by lazy {
        val add = app.icon(R.drawable.ui_plus,R.string.new_draft,colors.pale,colors.accent) {
            close()
            newDraft()
        }
        Section(app,R.string.scripts,add)
    }
    private lateinit var list: ListView
    private lateinit var search: EditText
    private fun close() { if (::list.isInitialized) dialog.dismiss() }

    fun show() = with(app) {
        val panel = dialog.content
        val find = row()
        search = EditText(app).apply {
            hint = getString(R.string.search)
            isSingleLine = true
            textSize = 16f
            background = panel(colors.rule,14)
            symbol(R.drawable.ui_search,colors.muted)
            setPadding(dp(14),0,dp(10),0)
            setTextColor(android.graphics.Color.parseColor(colors.ink))
            setHintTextColor(android.graphics.Color.parseColor(colors.muted))
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        find.addView(search,LinearLayout.LayoutParams(0,dp(48),1f))
        find.addView(icon(R.drawable.ui_sort,R.string.sort_drafts,tint=colors.muted) {
            AlertDialog.Builder(app).setTitle(R.string.sort_drafts)
                .setSingleChoiceItems(arrayOf(getString(R.string.recents),getString(R.string.by_title)),
                    if (readingPrefs.getBoolean("byTitle",false)) 1 else 0) { d,i ->
                    readingPrefs.edit().putBoolean("byTitle",i==1).apply()
                    d.dismiss()
                    populate()
                }.show()
        },dp(48),dp(48))
        panel.block(find,6)
        list = ListView(app).apply {
            divider = null
            isVerticalScrollBarEnabled = false
        }
        panel.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        val buttons = row()
        fun tool(title: Int, glyph: Int, click: () -> Unit) {
            buttons.addView(action(getString(title),EMPTY,colors.body,click).apply {
                setPadding(dp(3),0,dp(3),0)
                symbol(glyph,colors.muted,18)
                compoundDrawablePadding = dp(4)
                textSize = 14f
            },LinearLayout.LayoutParams(0,dp(52),1f))
        }
        tool(R.string.trash,R.drawable.ui_trash) { trash() }
        tool(R.string.backup,R.drawable.ui_upload) { close(); backup(false) }
        tool(R.string.restore_backup,R.drawable.ui_restart) { close(); backup(true) }
        panel.rule(colors)
        panel.block(buttons)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                invalidateSearch()
                search.postDelayed(pending, 160)
            }
        })
        dialog.setOnDismissListener {
            invalidateSearch()
            worker.shutdownNow()
        }
        dialog.show()
        populate()
    }

    private fun populate() = with(app) {
        if (!dialog.isShowing) return@with
        invalidateSearch()
        val current = request
        val query = search.text.toString().trim()
        val byTitle = readingPrefs.getBoolean("byTitle",false)
        job = worker.submit {
            val matches = store.ids().filter {
                if (Thread.currentThread().isInterrupted) return@submit
                query.isEmpty() || store.title(it).contains(query,true) || store.body(it).contains(query,true)
            }
            val ids = if (byTitle) matches.sortedWith(compareByDescending<String> { store.pinned(it) }
                .thenBy { store.title(it).lowercase() }) else matches
            app.runOnUiThread {
                if (current == request && dialog.isShowing) display(ids, byTitle)
            }
        }
    }

    private fun display(ids: List<String>, byTitle: Boolean) = with(app) {
        if (ids.isEmpty()) {
            list.adapter = ArrayAdapter(app,android.R.layout.simple_list_item_1,listOf(getString(R.string.no_match)))
            return@with
        }
        val fmt = SimpleDateFormat("MM-dd HH:mm",Locale.ROOT)
        list.adapter = object : ArrayAdapter<String>(app,android.R.layout.simple_list_item_2,ids) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val id = ids[position]
                val active = store.selected == id
                val pinned = store.pinned(id)
                val first = position == 0 || pinned != store.pinned(ids[position-1])
                val last = position == ids.lastIndex || pinned != store.pinned(ids[position+1])
                val group = column()
                if (first) {
                    val title = if (pinned) R.string.pin_group else if (byTitle) R.string.by_title else R.string.recents
                    group.block(label(getString(title),14,colors.muted).apply {
                        setPadding(dp(6),dp(16),0,dp(9))
                        isAccessibilityHeading = true
                    })
                }
                val r = dp(18).toFloat()
                val t = if (first) r else 0f
                val b = if (last) r else 0f
                val row = row().apply {
                    background = panel(colors.sheet).apply { cornerRadii = floatArrayOf(t,t,t,t,b,b,b,b) }
                    setPadding(dp(14),dp(11),dp(4),dp(11))
                }
                val cell = row().apply {
                    minimumHeight = dp(56)
                    background = surface(EMPTY)
                    setOnClickListener {
                        store.select(id)
                        close()
                        changed()
                    }
                }
                cell.addView(art(R.drawable.ui_doc,if(active) colors.accent else colors.muted,9).apply {
                    background = panel(if(active) colors.pale else colors.rule,11)
                },dp(40),dp(46))
                val lines = column().apply { setPadding(dp(12),0,0,0) }
                lines.block(label(store.title(id),16,if(active) colors.accent else colors.ink).bold().apply {
                    maxLines=1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val detail = buildList {
                    if (active) add(getString(R.string.current))
                    val date = store.modified(id)
                    if (date > 0) add(if (android.text.format.DateUtils.isToday(date)) getString(R.string.today)
                        else fmt.format(Date(date)).take(5))
                    val size = store.body(id).length
                    add(resources.getQuantityString(R.plurals.chars,size,size))
                    if (store.position(id)>0) add(getString(R.string.last_at,store.position(id)))
                }.joinToString(" · ")
                lines.block(label(detail,13,colors.muted),4)
                cell.addView(lines,LinearLayout.LayoutParams(0,-2,1f))
                row.addView(cell,LinearLayout.LayoutParams(0,-2,1f))
                row.addView(icon(R.drawable.ui_more,R.string.manage,tint=colors.muted) { options(id) },dp(48),dp(48))
                group.block(row)
                if (!last) group.rule(colors,65)
                return group
            }
        }
    }

    fun delete(id: String) {
        AlertDialog.Builder(app).setTitle(R.string.trash_confirm).setMessage(store.title(id))
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.move) { _,_ ->
                store.delete(id)
                changed()
                if (::list.isInitialized) populate()
            }.show()
    }


    private fun options(id: String) {
        val pin = if (store.pinned(id)) app.getString(R.string.unpin) else app.getString(R.string.pin)
        AlertDialog.Builder(app).setTitle(store.title(id)).setItems(arrayOf(pin,app.getString(R.string.history),app.getString(R.string.move_trash))) { _, i ->
            when(i) {
                0 -> { store.pin(id); populate() }
                1 -> history(id)
                2 -> delete(id)
            }
        }.show()
    }

    fun history(id: String) {
        val past = store.history(id)
        if (past.isEmpty()) {
            Toast.makeText(app,app.getString(R.string.no_history),Toast.LENGTH_SHORT).show()
            return
        }
        val fmt = SimpleDateFormat("MM-dd HH:mm",Locale.CHINA)
        val rows = past.map { (date,text) -> fmt.format(Date(date)) + " · " + app.resources.getQuantityString(R.plurals.chars, text.length, text.length) + "\n" + text.take(32).replace('\n',' ') }
        AlertDialog.Builder(app).setTitle(app.getString(R.string.last_five)).setItems(rows.toTypedArray()) { _, i ->
            val saved = past[i].second
            AlertDialog.Builder(app).setTitle(app.getString(R.string.restore_copy_confirm)).setMessage(saved.take(400))
                .setNegativeButton(app.getString(R.string.cancel),null).setPositiveButton(app.getString(R.string.restore_copy)) { _, _ ->
                    val name = app.getString(R.string.copy_name, store.title(id).take(42))
                    store.create()
                    store.rename(store.selected,name)
                    store.save(store.selected,saved)
                    close()
                    changed()
                }.show()
        }.show()
    }

    private fun trash() {
        val ids = store.ids(true)
        if (ids.isEmpty()) {
            Toast.makeText(app,app.getString(R.string.trash_empty),Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(app).setTitle(app.getString(R.string.trash)).setItems(ids.map(store::title).toTypedArray()) { _, i ->
            val id = ids[i]
            AlertDialog.Builder(app).setTitle(store.title(id)).setMessage(store.body(id).take(160))
                .setPositiveButton(app.getString(R.string.restore)) { _, _ ->
                    store.recover(id)
                    close()
                    changed()
                }.setNegativeButton(app.getString(R.string.cancel),null)
                .setNeutralButton(app.getString(R.string.delete)) { _, _ ->
                    AlertDialog.Builder(app).setTitle(app.getString(R.string.delete_confirm))
                        .setMessage(app.getString(R.string.irreversible)).setNegativeButton(app.getString(R.string.cancel),null)
                        .setPositiveButton(app.getString(R.string.delete)) { _, _ -> store.purge(id) }.show()
                }.show()
        }.show()
    }
}
