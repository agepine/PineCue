package cn.songge.prompt.probe

import android.content.res.Resources
import android.os.Handler
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

/** All JNI calls, including release and resets, belong to a single worker. */
internal class Speech(
    private val res: Resources,
    private val script: String,
    initialPosition: Int,
    private val main: Handler,
    private val trace: ReadingTrace,
    private val enhanced: Boolean,
    private val custom: String,
    private val ready: () -> Unit,
    private val update: (Focus, String) -> Unit,
    private val fail: (String) -> Unit
) {
    private class Generation(val offset: Int)
    private class Block(val generation: Generation, val samples: FloatArray,
                        val received: Long = SystemClock.elapsedRealtime())
    @Volatile private var audioSamples = 0L
    @Volatile private var workNanos = 0L
    @Volatile private var maxWaitMs = 0L
    val stats: String get() = if (audioSamples == 0L) res.getString(R.string.no_blocks) else
        res.getString(R.string.stats,
            workNanos * 16000.0 / 1e9 / audioSamples, maxWaitMs)

    @Volatile private var assists = 0
    @Volatile private var semantics: SemanticWorker? = null
    val semanticStats: String get() = semantics?.let {
        "\n" + res.getString(R.string.semantic_stats, it.status, it.calls, it.candidates, assists)
    }.orEmpty()
    @Volatile var hint = ""
        private set
    private val input = ArrayBlockingQueue<Block>(8)
    @Volatile private var generation = Generation(initialPosition)
    @Volatile private var closed = false
    @Volatile private var waiting = false

    fun start() = thread(name = "offline-transducer") {
        try {
            val config = OnlineRecognizerConfig(
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "asr/encoder-epoch-99-avg-1.int8.onnx",
                        decoder = "asr/decoder-epoch-99-avg-1.onnx",
                        joiner = "asr/joiner-epoch-99-avg-1.int8.onnx"
                    ),
                    tokens = "asr/tokens.txt", numThreads = 2, provider = "cpu", debug = false
                ),
                enableEndpoint = true,
                endpointConfig = EndpointConfig(
                    EndpointRule(false, 2.4f, 0f), EndpointRule(true, 0.8f, 0f),
                    EndpointRule(false, 0f, 20f)
                ),
                decodingMethod = "greedy_search"
            )
            val engine = OnlineRecognizer(res.assets, config)
            try {
                val follow = Follow(script, custom = custom)
                val semantic = if (enhanced && !closed) SemanticWorker(res, script, trace) else null
                semantics = semantic
                main.post { if (!closed) ready() }
                while (!closed) {
                    val current = generation
                    semantic?.clear()
                    hint = ""
                    val fusion = Fusion()
                    val fresh = FreshSpeech()
                    var queried = -1000L
                    var reliable = 0L
                    follow.seek(current.offset)
                    val stream = engine.createStream()
                    try {
                        var segment = 0
                        var count = 0L
                        var previous = ""
                        while (!closed && current === generation) {
                            val block = input.take()
                            if (block.samples.isEmpty() || block.generation !== current) continue
                            val start = System.nanoTime()
                            maxWaitMs = maxOf(maxWaitMs, SystemClock.elapsedRealtime() - block.received)
                            count += block.samples.size
                            stream.acceptWaveform(block.samples, 16000)
                            while (!closed && engine.isReady(stream)) engine.decode(stream)
                            if (closed) break
                            val text = engine.getResult(stream).text.trim()
                            val boundary = engine.isEndpoint(stream)
                            if (text != previous || boundary) {
                                val before = follow.focus.offset
                                val tick = System.nanoTime()
                                val pos = follow.accept(segment, count / 16, text, boundary)
                                val micros = (System.nanoTime() - tick) / 1000
                                val score = follow.matchScore
                                val gap = follow.matchGap
                                if (semantic != null && text != previous) {
                                    val now = count / 16
                                    val query = fresh.query(segment, now, text, pos, script)
                                    hint = semantic.status
                                    if (!pos.held) {
                                        fusion.clear()
                                        reliable = now
                                        semantic.clear()
                                    } else if (now - reliable >= 350 && now - queried >= 350 &&
                                        input.size < 3 && compact(query.heard).length >= 8) {
                                        queried = now
                                        semantic.submit(query)
                                    }
                                }
                                if (text != previous) main.post {
                                    if (!closed && current === generation && !waiting) {
                                        trace.text(before, pos.offset, text, score, gap, micros)
                                        update(pos, text.takeLast(26))
                                    }
                                }
                                previous = text
                            }
                            val match = semantic?.take()
                            if (match != null) {
                                val at = fusion.consider(match, follow.focus, segment, count / 16, text)
                                if (at != null) {
                                    follow.anchor(at)
                                    fresh.query(segment, count / 16, text, follow.focus, script)
                                    reliable = count / 16
                                    semantic.clear()
                                }
                                val verdict = fusion.verdict
                                val live = verdict != Verdict.STALE && verdict != Verdict.LATE
                                if (live) hint = if (at == null) res.getString(R.string.candidate, match.index + 1)
                                    else res.getString(R.string.rejoined)
                                val focus = follow.focus
                                main.post {
                                    if (!closed && current === generation && !waiting) {
                                        if (at != null) assists++
                                        trace.semantic(match, verdict, at)
                                        if (live) update(focus, text.takeLast(26))
                                    }
                                }
                            }
                            if (boundary) {
                                engine.reset(stream)
                                segment++
                                previous = ""
                            }
                            workNanos += System.nanoTime() - start
                            audioSamples += block.samples.size
                        }
                    } finally { stream.release() }
                }
            } finally { semantics?.close(); engine.release() }
        } catch (e: Exception) {
            main.post { if (!closed) fail(res.getString(R.string.asr_failed, e.javaClass.simpleName)) }
        } catch (_: LinkageError) {
            main.post { if (!closed) fail(res.getString(R.string.lib_error)) }
        }
    }

    // AudioRecord never waits for inference. On overflow discard the entire
    // backlog, replace the decoder state and resume at the last displayed word.
    fun offer(samples: ShortArray, size: Int) {
        val at = generation
        if (closed || waiting) return
        val packet = Block(at, FloatArray(size) { samples[it] / 32768f })
        if (!input.offer(packet) && generation === at) {
            waiting = true
            if (generation !== at) { waiting = false; return }
            main.post {
                if (!closed && generation === at) {
                    Probe.gaps++
                    reset(Probe.focus.offset)
                    update(Focus(Probe.focus.offset, true), "")
                }
            }
        }
    }

    fun reset(offset: Int) {
        val next = Generation(offset)
        input.clear()
        generation = next
        input.offer(Block(next, FloatArray(0)))
        waiting = false
    }

    fun close() {
        closed = true
        reset(0)
    }
}
