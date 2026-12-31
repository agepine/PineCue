package cn.songge.prompt.probe

import android.content.Context
import java.util.UUID

/** Existing 0.2 installs keep their original "body" key, including an intentionally empty draft. */
internal class Drafts(private val context: Context) {
    private val prefs = context.getSharedPreferences("draft", Context.MODE_PRIVATE)
    private val legacy = "body"

    init {
        if (!prefs.getBoolean("sample:voice-follow", false)) {
            val edit = prefs.edit()
            val first = !prefs.contains("selected") && !prefs.contains(legacy)
            val current = prefs.getString("selected", legacy) ?: legacy
            val unchanged = current == legacy && body(legacy) == ORIGINAL_SAMPLE &&
                name(legacy).isBlank() && !prefs.getBoolean("trash:$legacy", false)
            // Add the new example once. Keep existing texts, history and resume offsets intact.
            val id = if (first) legacy else "doc:" + UUID.randomUUID()
            val sample = context.resources.openRawResource(R.raw.voice_follow_sample)
                .bufferedReader().use { it.readText().trimEnd() }
            edit.putString(id, sample)
                .putString("title:$id", "青松提词 · 三分钟跟读体验")
                .putLong("modified:$id", System.currentTimeMillis())
                .putString("selected", if (first || unchanged) id else current)
                .putBoolean("sample:voice-follow", true)
                .apply()
        }
    }

    val selected: String get() = prefs.getString("selected", legacy)!!
    fun body(id: String = selected) = prefs.getString(id, "").orEmpty()
    fun name(id: String = selected) = prefs.getString("title:$id", "").orEmpty()
    fun title(id: String = selected): String = name(id).ifBlank {
        body(id).trimStart().substringBefore('\n').trimEnd().take(36).ifBlank { context.getString(R.string.untitled) }
    }

    private var editSession = ""
    private var snapshotTime = 0L
    fun beginEdit() { editSession = "" }
    fun modified(id: String) = prefs.getLong("modified:$id",0L)
    fun pinned(id: String) = prefs.getBoolean("pin:$id",false)
    fun pin(id: String) = prefs.edit().putBoolean("pin:$id",!pinned(id)).apply()
    fun position(id: String = selected) = prefs.getInt("at:$id",0).coerceIn(0,body(id).length)
    fun remember(id: String, text: String, position: Int) {
        if (!prefs.contains(id) || text != body(id)) return
        val last = text.indexOfLast { it.isLetterOrDigit() } + 1
        prefs.edit().putInt("at:$id",if (position in 1 until last) position else 0).apply()
    }

    fun ids(trash: Boolean = false) = prefs.all.keys.filter {
        (it == legacy || it.startsWith("doc:")) && prefs.getBoolean("trash:$it",false) == trash
    }.sortedWith(compareByDescending<String> { pinned(it) }.thenByDescending { prefs.getLong("modified:$it",0) })

    fun history(id: String) = (0..4).mapNotNull {
        val saved = prefs.getString("rev:$id:$it",null) ?: return@mapNotNull null
        prefs.getLong("time:$id:$it",0L) to saved
    }

    fun save(id: String, text: String) {
        val old = body(id)
        if (!prefs.contains(id) || text == old) return
        val now = System.currentTimeMillis()
        val edit = prefs.edit()
        if (old.isBlank()) {
            // Start the edit session with the first input, before a partial word can become a revision.
            editSession = id
            snapshotTime = now
        } else if (editSession != id || now - snapshotTime > 300000 ||
                text.isBlank() || kotlin.math.abs(text.length-old.length) > 40) {
            val past = history(id)
            if (past.firstOrNull()?.second != old) {
                (listOf(now to old) + past).take(5).forEachIndexed { i, (date, value) ->
                    edit.putString("rev:$id:$i",value).putLong("time:$id:$i",date)
                }
            }
            editSession = id
            snapshotTime = now
        }
        edit.putString(id,text).remove("at:$id").putLong("modified:$id", now).apply()
    }

    fun copies() = ids().map { Copy(name(it),body(it),pinned(it),position(it)) }

    fun restore(copies: List<Copy>): Int {
        val existing = this.copies().map { it.name to it.body }.toHashSet()
        val edit = prefs.edit()
        var count = 0
        for (item in copies) {
            if (!existing.add(item.name to item.body)) continue
            val id = "doc:" + UUID.randomUUID()
            edit.putString(id,item.body).putString("title:$id",item.name)
                .putBoolean("pin:$id",item.pin).putInt("at:$id",item.offset)
                .putLong("modified:$id",System.currentTimeMillis()-count)
            count++
        }
        edit.apply()
        return count
    }

    fun recover(id: String) {
        if (prefs.contains(id)) prefs.edit().remove("trash:$id").putString("selected",id).apply()
    }

    fun purge(id: String) {
        if (!prefs.getBoolean("trash:$id",false) || id == selected) return
        val edit = prefs.edit().remove(id)
        listOf("title","pin","at","modified","trash").forEach { edit.remove("$it:$id") }
        for (n in 0..4) edit.remove("rev:$id:$n").remove("time:$id:$n")
        edit.apply()
    }

    fun create() {
        val id = "doc:" + UUID.randomUUID()
        prefs.edit().putString(id, "").putLong("modified:$id", System.currentTimeMillis())
            .putString("selected", id).apply()
    }

    fun select(id: String) {
        if (prefs.contains(id)) prefs.edit().putString("selected", id).apply()
    }

    fun rename(id: String, name: String) {
        if (prefs.contains(id)) prefs.edit().putString("title:$id", name.trim()).apply()
    }

    fun delete(id: String) {
        val edit = prefs.edit().putBoolean("trash:$id",true)
        if (selected == id) {
            val next = ids().firstOrNull { it != id } ?: ("doc:" + UUID.randomUUID()).also {
                edit.putString(it, "").putLong("modified:$it", System.currentTimeMillis())
            }
            edit.putString("selected", next)
        }
        edit.apply()
    }
}

private const val ORIGINAL_SAMPLE = """今天我们来聊聊，怎样把一条口播录得更自然。
先把稿子放在镜头旁边，试着用自己的语速往下读。
我们看一个例子，剪辑软件可以自动删掉停顿。
如果临时想起了别的事情，可以停下来多说几句。
等你回到原稿，文字就会继续往前走。
我们看一个例子，提词器可以跟着语速滚动。
最后，记得回听一下录好的声音。"""
