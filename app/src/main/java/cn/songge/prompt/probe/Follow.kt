package cn.songge.prompt.probe


/** Position is an exclusive UTF-16 offset into the unmodified manuscript. */
internal data class Focus(val offset: Int, val held: Boolean, val jump: Boolean = false, val speed: Float = 0f)

private const val digits = "零一二三四五六七八九"

private fun number(raw: String, year: Boolean): String {
    val percent = raw.last() in "%％"
    val value = if (percent) raw.dropLast(1) else raw
    val integer = value.substringBefore('.')
    fun spelled(s: String) = s.map { digits[it - '0'] }.joinToString("")
    val whole = if (year || integer.startsWith('0') || integer.length > 4) spelled(integer)
    else buildString {
        var zero = false
        for ((i, c) in integer.withIndex()) {
            if (c == '0') { zero = true; continue }
            if (zero) append('零')
            zero = false
            val pos = integer.lastIndex - i
            if (!(i == 0 && pos == 1 && c == '1')) append(digits[c - '0'])
            if (pos > 0) append("十百千"[pos - 1])
        }
    }
    return (if (percent) "百分之" else "") + whole +
        if ('.' in value) "点" + spelled(value.substringAfter('.')) else ""
}

private fun Terms.normalize(text: String, ends: MutableList<Int>? = null): List<String> = buildList {
    for (m in matches(text)) {
        val end = m.range.last + 1
        val word = m.value.lowercase()
        val mapped = lookup(word)
        if (mapped != null) {
            add(mapped)
            ends?.add(end)
        } else if (word[0] in '0'..'9') {
            for (c in number(word, text.getOrNull(end) == '年')) {
                add(c.toString())
                ends?.add(end)
            }
        } else {
            // A whole Latin word gives only one vote, even for a long product name.
            add(word)
            ends?.add(end)
        }
    }
}

private val sound = listOf("的得地", "他她它", "再在", "做作", "是事式试市", "也野", "那哪",
    "已以", "和合", "录路陆", "词瓷辞", "题提", "播波", "向像象", "响想", "零〇", "好号")
    .flatMapIndexed { i, group -> group.map { it.toString() to i } }.toMap()

private fun key(word: String): Any = sound[word] ?: word
private fun weight(a: String, b: String) = when {
    a == b -> 3
    key(a) == key(b) -> 2
    else -> -4
}

internal class Follow(private val script: String, start: Int = 0, custom: String = "") {
    private val terms = Terms(script, custom)
    private val pace = Pace()
    private val ends = mutableListOf<Int>()
    private val words = terms.normalize(script, ends)
    private val locations = words.indices.groupBy { key(words[it]) }
    private var cursor = 0
    private var lastSegment = -1
    private var lastTime = -1L
    private var lastText = ""
    private var lastFinal = false
    private var prefix = emptyList<String>()
    private var previous = emptyList<String>()
    private var tentative: Int? = null
    var matchScore = 0
        private set
    var matchGap = 0
        private set
    var focus = Focus(0, true)
        private set

    init { seek(start) }

    fun seek(offset: Int) {
        pace.reset()
        val target = offset.coerceIn(0, script.length)
        cursor = ends.indexOfFirst { it > target }.let { if (it < 0) ends.size else it }
        focus = Focus(target, true)
        lastSegment = -1
        lastTime = -1L
        lastText = ""
        lastFinal = false
        previous = emptyList()
        prefix = emptyList()
        tentative = null
    }

    fun anchor(offset: Int): Focus {
        pace.reset()
        cursor = ends.indexOfFirst { it > offset }.let { if (it < 0) ends.size else it }
        tentative = null
        prefix = emptyList()
        focus = Focus(offset, false, true)
        return focus
    }

    // A hypothesis replaces this segment's tail. Only a new segment inherits the prefix.
    fun accept(segment: Int, audioMs: Long, text: String, final: Boolean = false): Focus {
        if (segment < lastSegment || audioMs < lastTime ||
            (segment == lastSegment && lastFinal)) return focus
        if (segment != lastSegment) {
            prefix = if (lastFinal) previous.takeLast(12) else emptyList()
            lastSegment = segment
            lastText = ""
        }
        lastFinal = final
        val fresh = audioMs > lastTime
        lastTime = audioMs
        if (text == lastText) return focus
        lastText = text
        val local = terms.normalize(text)
        val hypothesis = (prefix + local).takeLast(20)
        if (hypothesis == previous) return focus
        val more = fresh && previous.isNotEmpty() && hypothesis.size >= previous.size &&
            (hypothesis.take(previous.size) == previous ||
                (hypothesis.size == 20 && (1..5).any { previous.takeLast(20-it) == hypothesis.dropLast(it) }))
        previous = hypothesis
        val old = tentative
        tentative = null
        focus = Focus(focus.offset, true)
        if (hypothesis.isEmpty()) return focus

        var best = 0
        var second = 0
        var end = 0
        for (i in locations[key(hypothesis.last())].orEmpty()) {
            val score = score(hypothesis, i)
            if (score > best) {
                second = best
                best = score
                end = i + 1
            } else second = maxOf(second, score)
        }
        // After a break, a repeated introduction must not inherit a preference
        // for the nearest paragraph from a sentence spoken before the break.
        if (prefix.isNotEmpty() && local.size in 2..12 &&
            locations[key(local.last())].orEmpty().count { at ->
                at + 1 >= local.size && local.indices.all { j ->
                    key(local[j]) == key(words[at + 1 - local.size + j])
                }
            } > 1) return focus
        val delta = end - cursor
        val nearby = delta in 1..8
        val unique = best - second
        if (delta == 0 || unique < 2) return focus
        if (nearby) {
            val threshold = if (delta <= 3) 6 else 10
            if (best < threshold || best < delta * 2) return focus
        } else {
            // A tentative jump needs independent new audio. A long unique phrase
            // may arrive as one snapshot when starting in the middle of a script.
            if (best < 13 || unique < 4) return focus
            val supported = more && old != null && end - old in 1..5
            if (!supported && (best < 21 || unique < 7)) {
                tentative = end
                return focus
            }
            if (delta in -4..-1) return focus
        }
        matchScore = best
        matchGap = unique
        cursor = end
        focus = Focus(ends[end - 1], false, !nearby, pace.observe(audioMs, delta, !nearby))
        return focus
    }

    private val a = IntArray(24)
    private val b = IntArray(24)

    // Reversed, suffix-anchored alignment. A strong match in the past cannot
    // rescue an unrelated spoken tail. Insertions and omissions both cost 4.
    private fun score(heard: List<String>, last: Int): Int {
        val n = minOf(last + 1, heard.size + 2)
        var row = a
        var next = b
        for (j in 0..n) row[j] = -4 * j
        var best = 0
        for (i in 1..minOf(heard.size, n + 2)) {
            next[0] = -4 * i
            var top = -100
            val token = heard[heard.size - i]
            for (j in 1..n) {
                val sub = row[j-1] + weight(token, words[last+1-j])
                next[j] = maxOf(sub, row[j]-4, next[j-1]-4)
                top = maxOf(top, next[j])
            }
            if ((i == 3 && top < 2) || (i == 5 && top < 5)) break
            best = maxOf(best, top)
            val tmp = row
            row = next
            next = tmp
        }
        return best
    }
}
