package cn.songge.prompt.probe

import android.app.Activity
import android.app.Instrumentation
import android.os.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Run on a test emulator. Optional, local PCM fixture never enters either APK. */
class ModelSmoke : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            checkReader()
            result.putString("reader", "full screen and overlay OK")
            val res = targetContext.resources
            val line = "我们现在测试离线提词器的语音跟读功能"
            val script = "$line。明天的天气很适合在户外拍照。"
            val trace = ReadingTrace(false, false, script, SystemClock::elapsedRealtime)
            val started = SystemClock.elapsedRealtime()
            val worker = SemanticWorker(res, script, trace)
            try {
                worker.submit(Query(0, 1200, line, 0))
                var hit: Match? = null
                while (hit == null && SystemClock.elapsedRealtime() - started < 20000) {
                    SystemClock.sleep(25)
                    hit = worker.take()
                }
                check(hit != null && hit.index == 0 && hit.score > 0.999f) { worker.status }
                result.putString("semantic", "top=0 score=${hit.score} queryMs=${hit.elapsedMs}")
            } finally {
                worker.close()
            }
            val folder = targetContext.cacheDir
            val pcm = File(folder, "check-16k.pcm")
            val text = File(folder, "check-script.txt")
            val replay = pcm.exists() && text.exists()
            val sample = if (replay) text.readText() else script
            val loaded = CountDownLatch(1)
            val failed = AtomicBoolean()
            val position = AtomicInteger()
            val speech = Speech(res, sample, 0, Handler(Looper.getMainLooper()),
                ReadingTrace(false, false, sample, SystemClock::elapsedRealtime), false, "",
                { loaded.countDown() }, { focus, _ -> position.set(focus.offset) },
                { failed.set(true); loaded.countDown() })
            val running = speech.start()
            try {
                check(loaded.await(30, TimeUnit.SECONDS) && !failed.get())
                if (replay) {
                    val input = ByteBuffer.wrap(pcm.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val block = ShortArray(1600)
                    while (input.hasRemaining()) {
                        val count = minOf(input.remaining(), block.size)
                        input.get(block, 0, count)
                        speech.offer(block, count)
                        SystemClock.sleep(100)
                    }
                    SystemClock.sleep(500)
                    check(position.get() > sample.length * 0.7 && !failed.get()) { "offset=${position.get()}" }
                    result.putString("replay", "${position.get()}/${sample.length}")
                }
                result.putString("asr", "ready")
            } finally {
                speech.close()
                running.join(5000)
            }
            finish(Activity.RESULT_OK, result)
        } catch (t: Throwable) {
            result.putString("failure", t.toString())
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}
