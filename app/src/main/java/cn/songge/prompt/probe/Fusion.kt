package cn.songge.prompt.probe

import kotlin.math.abs

/** Ignore words already used to advance the text cursor, even after a partial revision. */
internal class FreshSpeech {
    private var segment = -1
    private var confirmed = ""
    private var lastTime = -1L
    private var lastOffset = -1
    private var preceding = ""
    private var unfinished = ""

    // Use only what the recognizer actually heard. Confirmed words can identify
    // the clause, but they can never count as fresh evidence for a jump.
    fun query(id: Int, now: Long, text: String, pos: Focus, script: String): Query {
        if (id != segment) {
            val adjacent = id == segment + 1 && lastOffset == pos.offset && now - lastTime in 0..4000
            preceding = if (adjacent) (preceding + unfinished).takeLast(24) else ""
        }
        val fresh = tail(id, text, pos.held)
        if (!pos.held) {
            val spoken = compact(text.takeLast(12))
            val end = pos.offset.coerceIn(0, script.length)
            val left = script.substring((end - 12).coerceAtLeast(0), end)
                .takeLastWhile { it !in "。！？!?；;\n" }
            preceding = compact(left).commonSuffixWith(spoken).takeLast(8)
                .takeIf { it.length >= 2 }.orEmpty()
        } else if (lastOffset != pos.offset || now - lastTime > 4000) {
            preceding = ""
        }
        unfinished = fresh
        lastTime = now
        lastOffset = pos.offset
        return Query(id, now, fresh, pos.offset, text.length, preceding)
    }
    fun tail(id: Int, text: String, held: Boolean): String {
        if (segment != id) {
            confirmed = ""
            segment = id
        }
        if (!held) confirmed = text
        val start = confirmedBoundary(confirmed, text) ?: return ""
        return text.drop(start).trim().takeLast(36)
    }

    // Streaming ASR can insert or remove words before the confirmed boundary.
    // Align only the revised suffix, never search the new speech for a distant repeat.
    private fun confirmedBoundary(old: String, text: String): Int? {
        if (text.startsWith(old)) return old.length
        if (old.startsWith(text)) return text.length
        val prefix = old.commonPrefixWith(text).length
        val rows = old.length - prefix
        if (rows > 64) return null
        val limit = minOf(6, (old.length + 2) / 3)
        val cols = minOf(text.length - prefix, rows + limit)
        if (cols < rows - limit) return null
        // The final row holds the edit distance to each possible revised end.
        val cost = IntArray(cols + 1) { it }
        for (i in 1..rows) {
            var diagonal = cost[0]
            cost[0] = i
            for (j in 1..cols) {
                val replace = if (old[prefix+i-1] == text[prefix+j-1]) 0 else 1
                val above = cost[j]
                cost[j] = minOf(above + 1, cost[j-1] + 1, diagonal + replace)
                diagonal = above
            }
        }
        val best = cost.min()
        if (best > limit) return null
        // An insertion before a stable ending may otherwise look like cheaper
        // substitutions followed by a replay of the already confirmed word.
        val end = cost.indices.filter { cost[it] <= minOf(best + 1, limit) }
            .minWith(compareByDescending<Int> {
                old.length >= 2 && text.regionMatches(prefix + it - 2, old, old.length - 2, 2)
            }.thenBy { cost[it] }.thenBy { abs(it - rows) })
        return prefix + end
    }
}

/** A semantic match can locate a clause. It cannot certify every word in that clause. */
internal class Fusion {
    private var candidate: Match? = null
    private var lastMove = -2000L

    var verdict = Verdict.WAIT
        private set
    private fun reject(reason: Verdict): Int? {
        verdict = reason
        return null
    }
    fun clear() { candidate = null }

    fun consider(m: Match, current: Focus, segment: Int, now: Long, snapshot: String): Int? {
        val q = m.query
        val previous = candidate
        candidate = null
        if (!current.held || q.segment != segment || current.offset != q.offset ||
            !q.stillValid(snapshot)) return reject(Verdict.STALE)
        if (now - q.time !in 0..750) return reject(Verdict.LATE)
        m.rejection?.let { return reject(it) }
        if (m.score < .68f || (m.gap < .065f && !m.localSupport)) return reject(Verdict.TIE)
        val spoken = compact(q.heard)
        if (spoken.length < 8) return reject(Verdict.SAME)
        val passage = m.passage
        if (current.offset in passage.end..passage.end + 12) return reject(Verdict.PAST)
        val distance = passage.start - current.offset
        val inside = current.offset in passage.start until passage.end
        val near = inside || distance in 1..4
        if (now - lastMove < (if (near) 850 else 1500)) return reject(Verdict.COOL)
        candidate = m

        // A distinct match near the reader may advance to a verified phrase, never
        // past it. Use original offsets, not indices in punctuation-stripped text.
        val raw = passage.words.lowercase()
        val shared = spoken.windowed(2).filter { it !in filler && raw.contains(it) }
        val anchor = shared.asReversed().firstNotNullOfOrNull { pair ->
            val i = raw.indexOf(pair)
            val end = passage.start + i + pair.length
            if (pair !in spoken.takeLast(8) || i != raw.lastIndexOf(pair) ||
                end <= current.offset || end > passage.end) return@firstNotNullOfOrNull null
            // Complete a contiguous phrase (e.g. 好例子) even when its last pair is filler.
            val suffix = spoken.substringAfterLast(pair)
            end + raw.drop(i + 2).commonPrefixWith(suffix).length
        }
        val strongLocal = near && !m.localSupport && spoken.length >= 11 && m.score >= .84f && m.gap >= .115f &&
            anchor != null && anchor - current.offset <= spoken.length + 3 &&
            shared.distinct().size >= 2
        if (!strongLocal) {
            if (previous == null || previous.index != m.index || previous.query.segment != segment ||
                previous.query.offset != q.offset || q.time - previous.query.time !in 350..2200)
                return reject(Verdict.WAIT)
            val earlier = compact(previous.query.heard)
            if (spoken.length < 11 || spoken == earlier ||
                (2..minOf(10, spoken.length - 6)).none { earlier.endsWith(spoken.dropLast(it)) })
                return reject(Verdict.SAME)
            val remote = abs(distance) > 45 || distance < -8
            if (remote && !inside && (m.score < .705f || m.gap < .075f)) return reject(Verdict.FAR)
            if (shared.isEmpty() && (m.score < .82f || previous.score < .8f || m.gap < .12f))
                return reject(Verdict.WEAK)
        }
        // Two consistent observations can move beyond intervening punctuation.
        // Never jump to the end of a distant sentence just because its meaning fits.
        val target = when {
            inside -> anchor ?: return reject(Verdict.NO_POINT)
            near && anchor != null && anchor - passage.start <= spoken.length + 3 &&
                shared.distinct().size >= 2 && m.score >= .77f && m.gap >= .09f -> anchor
            else -> passage.start
        }
        verdict = Verdict.ACCEPT
        lastMove = now
        candidate = null
        return target
    }

}
