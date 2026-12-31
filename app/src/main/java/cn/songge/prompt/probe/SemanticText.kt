package cn.songge.prompt.probe

import java.text.Normalizer
import kotlin.math.sqrt

internal data class Passage(val start: Int, val end: Int, val words: String)
internal data class Query(val segment: Int, val time: Long, val heard: String, val offset: Int,
                         val snapshotLength: Int = heard.length, val lead: String = "") {
    // ASR may append new words while inference is running. A revised tail is not evidence.
    fun stillValid(snapshot: String): Boolean = snapshot.length - snapshotLength in 0..6 &&
        snapshot.regionMatches(snapshotLength - heard.length, heard, 0, heard.length)
}
internal data class Match(val query: Query, val passage: Passage, val index: Int, val score: Float, val gap: Float,
    val rejection: Verdict? = null, val elapsedMs: Long = 0,
    val localSupport: Boolean = false)

internal fun compact(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()

internal fun passages(script: String): List<Passage> = buildList {
    var start = 0
    for ((index, c) in script.withIndex()) {
        val length = index - start + 1
        if (c !in "。！？，；!?;\n" && length < 54 && index < script.lastIndex) continue
        if (c == '，' && length < 30 && index < script.lastIndex) continue
        val piece = script.substring(start, index + 1)
        val first = piece.indexOfFirst { it.isLetterOrDigit() }
        val last = piece.indexOfLast { it.isLetterOrDigit() }
        if (first >= 0 && last - first >= 4)
            add(Passage(start + first, start + last + 1, piece.substring(first, last + 1)))
        start = index + 1
    }
}

internal class WordPiece(private val vocab: Map<String, Int>) {
    private val tokens = Regex("[a-z0-9]+|[\\p{L}\\p{N}]")
    fun encode(s: String): LongArray {
        val ids = mutableListOf(vocab.getValue("[CLS]"))
        val normalized = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
        for (token in tokens.findAll(normalized)) {
            val word = token.value
            var from = 0
            val parts = mutableListOf<Int>()
            while (from < word.length) {
                var end = word.length
                while (end > from) {
                    val part = (if (from > 0) "##" else "") + word.substring(from, end)
                    val id = vocab[part]
                    if (id != null) { parts.add(id); break }
                    end--
                }
                if (end == from) {
                    parts.clear()
                    parts.add(vocab.getValue("[UNK]"))
                    break
                }
                from = end
            }
            ids.addAll(parts)
            if (ids.size >= 63) break
        }
        return (ids.take(63) + vocab.getValue("[SEP]")).map { it.toLong() }.toLongArray()
    }
}

internal fun unitVector(v: FloatArray): FloatArray {
    val norm = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
    require(norm.isFinite() && norm > 0)
    for (i in v.indices) v[i] /= norm
    return v
}

internal class SemanticIndex(val parts: List<Passage>, private val vectors: List<FloatArray>) {
    private val cleaned = parts.map { compact(it.words) }

    // Compare a bounded local alternative with the full-script search. Never use
    // past words to support a remote jump, a repeated ending or a guessed offset.
    fun resolve(q: Query, embed: (String) -> FloatArray): Match? {
        val fresh = embed(q.heard)
        val global = evaluate(q, fresh) ?: return null
        if (global.rejection == Verdict.REPEAT) return global
        val nearby = parts.indices.filter { i ->
            val p = parts[i]
            q.offset in p.start - 4 until p.end
        }
        if (nearby.isEmpty()) return global
        if (global.rejection == null && (global.index in nearby || global.score >= .80f)) return global
        val tail = compact(q.heard)
        val ending = tail.takeLast(7)
        if (cleaned.count { ending in it } > 1) return global
        val recent = tail.takeLast(8).windowed(2).filterNot { it in filler }
        val supported = nearby.filter { i ->
            val p = parts[i]
            val pending = compact(p.words.drop((q.offset - p.start).coerceAtLeast(0)))
            recent.any { it in pending }
        }
        if (supported.isEmpty()) return global
        val contextual = if (q.lead.isEmpty()) global else
            evaluate(q, embed((q.lead + q.heard).takeLast(56))) ?: return global
        val i = contextual.index
        if (i !in supported || contextual.score < .74f || contextual.gap < .035f) return global
        val localScore = dot(vectors[i], fresh)
        if (localScore < .60f || global.score - localScore > .115f) return global
        // Repeated clauses remain ambiguous regardless of cursor proximity.
        if (cleaned.count { it == cleaned[i] } > 1) return global
        return contextual.copy(rejection = null, localSupport = true)
    }

    private fun dot(x: FloatArray, y: FloatArray): Float {
        var sum = 0f
        for (i in x.indices) sum += x[i] * y[i]
        return sum
    }

    fun find(query: Query, embedding: FloatArray): Match? =
        evaluate(query, embedding)?.takeIf { it.rejection == null }

    fun evaluate(query: Query, embedding: FloatArray): Match? {
        if (parts.isEmpty() || compact(query.heard).length < 8) return null
        var best = -1f
        var second = -1f
        var at = 0
        vectors.forEachIndexed { i, vec ->
            val dot = dot(vec, embedding)
            if (dot > best) {
                second = best
                best = dot
                at = i
            } else if (dot > second) second = dot
        }
        // A shared ending or identical script paragraphs must never break a tie.
        val tail = compact(query.heard).takeLast(7)
        val rejection = when {
            best < .68f -> Verdict.LOW
            best - second < .065f -> Verdict.TIE
            cleaned.count { tail in it } > 1 -> Verdict.REPEAT
            else -> null
        }
        return Match(query, parts[at], at, best, best - second, rejection)
    }
}

internal val filler = setOf("我们", "这个", "一个", "例子", "就是", "可以", "然后", "来看", "一下", "时候", "大家", "今天")
