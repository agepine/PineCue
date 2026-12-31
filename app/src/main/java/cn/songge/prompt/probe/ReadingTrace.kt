package cn.songge.prompt.probe

import java.util.Locale

internal enum class SeekKind(val zh: String, val en: String) {
    TAP("点按", "Tap"), DRAG("拖动", "Drag"), RESTART("从头开始", "Restart")
}

internal enum class Verdict(val zh: String, val en: String) {
    LOW("相似度不足", "Low similarity"),
    TIE("候选太接近", "Close alternatives"),
    REPEAT("重复片段", "Repeated phrase"),
    STALE("识别内容或位置已变化", "Speech or position changed"),
    LATE("结果过期", "Too late"),
    WAIT("等待下一次确认", "Waiting for confirmation"),
    COOL("刚刚定位过", "Recent correction"),
    SAME("没有新增证据", "No new evidence"),
    FAR("跨段证据不足", "Insufficient evidence for a jump"),
    WEAK("共同词不足", "Insufficient shared words"),
    PAST("刚读完这句", "Already read"),
    NO_POINT("句内位置不确定", "Uncertain position within sentence"),
    ACCEPT("已定位", "Applied")
}

// Session counters are always available. Keep excerpts only with explicit opt-in.
// Positions are UTF-16 offsets in the draft, just like resume and manual seek.
internal class ReadingTrace(
    private val enabled: Boolean, private val en: Boolean, private val script: String,
    private val clock: () -> Long
) {
    private val events = ArrayDeque<String>()
    private var omitted = 0
    private var textMoves = 0
    private var semanticMoves = 0
    private var manualMoves = 0
    private fun label(zh: String, english: String) = if (en) english else zh
    private fun excerpt(s: String) = s.replace('\n', ' ').trim()

    @Synchronized private fun append(line: String, textMove: Boolean = false) {
        if (events.size >= 500) { events.removeFirst(); omitted++ }
        val ms = clock()
        val kind = if (textMove) "T" else "E"
        events.addLast("$kind|${ms / 1000}.${(ms % 1000).toString().padStart(3,'0')}s  $line")
    }

    fun manual(kind: SeekKind, from: Int, to: Int) {
        manualMoves++
        if (enabled) append("${label(kind.zh,kind.en)}  $from → $to  ${context(to)}")
    }

    private fun context(at: Int): String {
        val begin = (at - 9).coerceAtLeast(0)
        return excerpt(script.substring(begin,at)) + "▏" +
            excerpt(script.substring(at,minOf(at + 14,script.length)))
    }

    fun text(from: Int, to: Int, heard: String, score: Int, gap: Int, micros: Long) {
        if (from == to) return
        textMoves++
        if (!enabled) return
        append("${label("文字","Text")}  $from → $to   $micros μs\n" +
            "${label("匹配分","Score")} $score · ${label("领先","Gap")} $gap   “${excerpt(heard.takeLast(26))}”\n${context(to)}", textMove = true)
    }

    fun semantic(m: Match, verdict: Verdict, to: Int? = null) {
        if (to != null) semanticMoves++
        if (!enabled) return
        val q = m.query
        val scores = String.format(Locale.ROOT,"%.3f · %s %.3f",m.score,label("领先","Gap"),m.gap)
        val note = if (m.localSupport) label(" · 邻近句确认"," · Nearby context") else ""
        append("${label("语义","Semantic")}  ${q.offset} → ${to ?: q.offset}   ${m.elapsedMs} ms · " +
            "${label(verdict.zh,verdict.en)}$note\n${label("相似度","Similarity")} $scores\n" +
            "“${excerpt(q.heard)}”\n#${m.index+1} [${m.passage.start}–${m.passage.end}] ${excerpt(m.passage.words)}")
    }

    fun summary() = label("定位次数  文字 $textMoves · 语义 $semanticMoves · 手动 $manualMoves",
        "Positions  Text $textMoves · Semantic $semanticMoves · Manual $manualMoves")

    @Synchronized fun details(): String {
        if (!enabled) return ""
        val note = if (omitted == 0) "" else label("较早的 $omitted 条已省略\n","$omitted older events omitted\n")
        return (if (note.isEmpty()) "" else "E|$note\n") + events.asReversed().joinToString("\n\n")
    }
}
