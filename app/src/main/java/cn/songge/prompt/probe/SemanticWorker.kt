package cn.songge.prompt.probe

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.res.Resources
import android.os.Process
import android.os.SystemClock
import java.nio.LongBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** One low priority thread owns the BGE session. At most one pending query. */
internal class SemanticWorker(private val res: Resources, private val script: String,
    private val trace: ReadingTrace) {
    private class Task(val query: Query?, val epoch: Long)
    private val queue = ArrayBlockingQueue<Task>(1)
    private data class Reply(val epoch: Long, val match: Match?)
    private val answer = AtomicReference<Reply?>()
    @Volatile private var epoch = 0L
    @Volatile private var stopped = false
    @Volatile var status = res.getString(R.string.initializing)
        private set
    @Volatile var calls = 0
        private set
    @Volatile var candidates = 0
        private set

    private val worker = thread(name = "semantic-index") {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try {
            val parts = passages(script)
            if (parts.isEmpty() || parts.size > 800) {
                status = res.getString(R.string.fallback_length)
                return@thread
            }
            val tokenizer = res.assets.open("semantic/vocab.txt").bufferedReader().useLines { lines ->
                WordPiece(lines.withIndex().associate { it.value to it.index })
            }
            val env = OrtEnvironment.getEnvironment()
            if (stopped) return@thread
            // Uncompressed asset. Map the APK slice instead of copying 90 MiB onto the Java heap.
            val model = res.assets.openFd("semantic/semantic.onnx").use { fd ->
                fd.createInputStream().use { stream ->
                    stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
                }
            }
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(1)
                options.setInterOpNumThreads(1)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")
                env.createSession(model, options).use { session ->
                    fun embed(text: String): FloatArray {
                        val ids = tokenizer.encode(text)
                        fun tensor(x: LongArray) = OnnxTensor.createTensor(env, LongBuffer.wrap(x),
                            longArrayOf(1, x.size.toLong()))
                        tensor(ids).use { input ->
                            tensor(LongArray(ids.size) { 1L }).use { mask ->
                                tensor(LongArray(ids.size)).use { type ->
                                    session.run(mapOf("input_ids" to input, "attention_mask" to mask,
                                        "token_type_ids" to type)).use { result ->
                                        val output = result[0] as OnnxTensor
                                        require(output.info.shape.contentEquals(longArrayOf(1, 512)))
                                        val v = FloatArray(512)
                                        output.floatBuffer.get(v)
                                        return unitVector(v)
                                    }
                                }
                            }
                        }
                    }
                    val vectors = parts.map {
                        if (stopped) return@thread
                        embed(it.words)
                    }
                    val index = SemanticIndex(parts, vectors)
                    status = res.getString(R.string.enhanced)
                    var slow = 0
                    while (!stopped) {
                        val task = queue.take()
                        val q = task.query ?: break
                        if (epoch != task.epoch) continue
                        val start = SystemClock.elapsedRealtime()
                        val result = index.resolve(q, ::embed) ?: continue
                        val elapsed = SystemClock.elapsedRealtime() - start
                        calls++
                        if (elapsed > 250) slow++ else slow = 0
                        val found = result.copy(elapsedMs = elapsed)
                        val reject = when {
                            stopped || task.epoch != epoch -> Verdict.STALE
                            elapsed > 500 || slow >= 3 -> Verdict.LATE
                            else -> found.rejection
                        }
                        if (reject != null) trace.semantic(found, reject)
                        else {
                            candidates++
                            answer.getAndSet(Reply(task.epoch, found))?.match?.let { trace.semantic(it, Verdict.STALE) }
                        }
                        if (slow >= 3) { status = res.getString(R.string.slow); break }
                    }
                }
            }
        } catch (_: Exception) {
            status = res.getString(R.string.fallback)
        } catch (_: LinkageError) {
            status = res.getString(R.string.lib_fallback)
        }
    }

    fun submit(q: Query) {
        if (stopped || !worker.isAlive) return
        queue.clear()
        queue.offer(Task(q, epoch))
    }

    fun take(): Match? = answer.getAndSet(null)?.takeIf { it.epoch == epoch }?.match
    fun clear() {
        epoch++
        queue.clear()
        answer.getAndSet(null)?.match?.let { trace.semantic(it, Verdict.STALE) }
    }
    fun close() {
        stopped = true
        clear()
        queue.offer(Task(null, epoch))
    }
}
