package cn.songge.prompt.probe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Only the main thread publishes session state. No Activity remains attached after onStop.
internal object Probe {
    // Set by the Activity even when service startup is still queued.
    var readerVisible = false
    var readerResumed = false
    var deferredCapture: (() -> Unit)? = null
    var audioReady = false
    var startedAt = 0L
    var script = ""
    var focus = Focus(0, true)
    var recent = ""
    var reading = false
    var paused = false
    var gaps = 0
    var pause: (() -> Unit)? = null
    var seek: ((Int, SeekKind) -> Unit)? = null
    var running = false
    var quickTest = false
    var showCheck = false
    var status = ""
    var finished = false
    var observer: (() -> Unit)? = null
    var enableOverlay: ((Mode) -> Unit)? = null
    var windowVisibility: ((Boolean) -> Unit)? = null
    var onAccessLost: (() -> Unit)? = null
}

class MicService : Service() {
    private val ui by lazy { localized() }
    private var activeId: String? = null
    private var overlay: PromptWindow? = null
    private var audio: Monitor? = null
    private var speech: Speech? = null
    private var trace: ReadingTrace? = null
    private var loaded = false
    private var lastWord = 0
    @Volatile private var muted = false
    private val handler = Handler(Looper.getMainLooper())
    private var started = 0L
    private lateinit var mode: Mode
    private var lastRoute = ""
    private var mutedAt: Long? = null
    private var mutedDuration = 0L
    private var windows = 0
    private var peak = -96
    private val health = DeviceHealth()
    private val recovery = AudioRecovery()
    private var stopping = false
    private val reconnect = Runnable {
        if (recovery.waiting) startAudio()
    }
    private var lastBlock = 0L
    private val stalled = object : Runnable {
        override fun run() {
            if (audio == null || !mayCapture()) return
            // A policy mute is not a hardware disconnect. Keep the current input
            // and let Android signal when the client can receive audio again.
            val remaining = if (muted) 3500L else 3500L - (SystemClock.elapsedRealtime() - lastBlock)
            if (remaining > 0) handler.postDelayed(this, remaining)
            else audioInterrupted(ui.getString(R.string.interrupted))
        }
    }
    private var fault = ""
    private val changes = ArrayDeque<String>()

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopping = true
            stopSelf()
            return START_NOT_STICKY
        }
        if (Probe.running) return START_NOT_STICKY
        mode = Mode.entries.firstOrNull { it.name == intent?.action } ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        started = SystemClock.elapsedRealtime()
        Probe.startedAt = started
        Probe.audioReady = false
        Probe.running = true
        Probe.reading = mode.reading
        Probe.quickTest = mode == Mode.MIC
        Probe.showCheck = false
        Probe.finished = false
        Probe.focus = Focus(0, true)
        Probe.recent = ""
        Probe.paused = mode == Mode.READ && !Probe.readerVisible
        Probe.gaps = 0
        if (mode.reading) {
            val drafts = Drafts(this)
            activeId = drafts.selected
            Probe.script = drafts.body()
            if (intent?.getBooleanExtra("resume", false) == true) {
                Probe.focus = Focus(drafts.position(), true, true)
            }
            lastWord = Probe.script.indexOfLast { it.isLetterOrDigit() } + 1
            Probe.pause = ::togglePause
            trace = ReadingTrace(readingPrefs.getBoolean("traceEnabled", false), english(), Probe.script) {
                SystemClock.elapsedRealtime() - started
            }
            Probe.seek = { offset, kind ->
                val from = Probe.focus.offset
                seek(offset)
                trace?.manual(kind, from, Probe.focus.offset)
            }
        }
        try {
            if (mode.mic) startMicrophoneNotification()
            if (mode.window) attachOverlay(mode)
            if (mode.reading) Probe.enableOverlay = ::attachOverlay
            if (mode.reading) {
                check(Probe.script.isNotBlank()) { ui.getString(R.string.enter_draft) }
                renderReading()
                speech = Speech(ui.resources, Probe.script, Probe.focus.offset, handler, checkNotNull(trace),
                    getSharedPreferences("reading", MODE_PRIVATE).getBoolean("semantic", false),
                    getSharedPreferences("reading", MODE_PRIVATE).getString("terms", "").orEmpty(), {
                    loaded = true
                    if (!Probe.paused) startAudio() else renderReading()
                }, { focus, text ->
                    if (!Probe.paused && !muted && !recovery.waiting) {
                        Probe.focus = focus
                        Probe.recent = text
                        renderReading()
                    }
                }, ::fail).also { it.start() }
            } else {
                publish(if (mode.mic) ui.getString(R.string.waiting) else ui.getString(R.string.display_only))
                if (mode.mic) startAudio()
                if (mode == Mode.MIC) handler.postDelayed({ stopSelf() }, QUICK_TEST_MS)
            }
        } catch (e: RuntimeException) {
            fail(ui.getString(R.string.failed, e.message ?: e.javaClass.simpleName))
        }
        return START_NOT_STICKY
    }

    private fun attachOverlay(requested: Mode) {
        val accessible = requested.accessible
        val old = overlay
        if (old != null && requested == mode) return
        val host = if (accessible) PromptAccessibility.connected
            ?: error(ui.getString(R.string.reconnect)) else this
        val window = PromptWindow(host,accessible) { stopping = true; stopSelf() }
        window.show()
        old?.close()
        overlay = window
        Probe.onAccessLost = if (accessible) ({ fail(ui.getString(R.string.access_lost)) }) else null
        if (mode.reading) {
            val changed = mode != requested
            mode = requested
            Probe.windowVisibility = window::display
            window.update(Probe.status, muted)
            if (changed) startMicrophoneNotification()
        }
    }

    private fun mayCapture() = !stopping && Probe.running && !Probe.paused &&
        (mode != Mode.READ || Probe.readerVisible)

    private fun releaseAudio() {
        Probe.deferredCapture = null
        handler.removeCallbacks(stalled)
        handler.removeCallbacks(reconnect)
        audio?.close()
        audio = null
        muted = false
        mutedAt?.let { mutedDuration += SystemClock.elapsedRealtime() - started - it }
        mutedAt = null
    }

    private fun audioInterrupted(reason: String, retryable: Boolean = true) {
        if (!mode.reading) return fail(reason)
        releaseAudio()
        if (!mayCapture()) return
        val permitted = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val delay = recovery.interrupted(retryable && permitted)
        if (delay == null) {
            Probe.paused = true
            fault = reason
        } else {
            handler.postDelayed(reconnect, delay)
        }
        // Flush queued speech from the old recorder and keep the confirmed position.
        seek(Probe.focus.offset)
    }

    private fun startAudio() {
        if (!mayCapture() || audio != null) return
        // Home starts with onPause, before the screen disappears. Defer any
        // new open across that transition. onStop cancels it unless rotating.
        if (mode == Mode.READ && !Probe.readerResumed) {
            Probe.deferredCapture = ::startAudio
            return
        }
        recovery.startingRetry()
        try {
            val sink: ((ShortArray, Int) -> Unit)? = speech?.let { engine ->
                { samples, size -> if (!muted) engine.offer(samples, size) }
            }
            audio = Monitor(ui.resources, handler, ::sample, { audioInterrupted(it) }, sink)
            audio?.start()
            if (mode.reading) {
                lastBlock = SystemClock.elapsedRealtime()
                handler.postDelayed(stalled, 3500)
                renderReading()
            }
        } catch (e: RuntimeException) {
            audioInterrupted(ui.getString(R.string.mic_failed) + " · " + e.javaClass.simpleName, e !is SecurityException)
        }
    }

    private fun seek(offset: Int) {
        Probe.focus = Focus(offset.coerceIn(0, Probe.script.length), true, true)
        Probe.recent = ""
        speech?.reset(Probe.focus.offset)
        renderReading()
    }

    private fun togglePause() {
        Probe.paused = !Probe.paused
        recovery.cancel()
        if (Probe.paused) releaseAudio()
        seek(Probe.focus.offset)
        if (!Probe.paused && loaded) startAudio()
    }

    private fun renderReading() {
        Probe.audioReady = loaded && audio != null && !muted && !Probe.paused && !recovery.waiting
        Probe.finished = Probe.focus.offset >= lastWord
        val state = when {
            recovery.exhausted -> ui.getString(R.string.mic_retry_failed)
            recovery.waiting -> ui.getString(R.string.mic_retry, recovery.attempt)
            Probe.paused -> ui.getString(R.string.paused)
            !loaded -> ui.getString(R.string.loading)
            muted -> ui.getString(R.string.muted_camera)
            Probe.finished -> ui.getString(R.string.done)
            Probe.recent.isEmpty() -> ui.getString(R.string.ready)
            Probe.focus.held -> ui.getString(R.string.holding)
            else -> ui.getString(R.string.following)
        }
        val hint = speech?.hint.orEmpty()
        publish(if (!Probe.paused && !muted && hint.isNotBlank() && Probe.focus.held && Probe.recent.isNotBlank())
            hint else state)
    }

    private fun startMicrophoneNotification() {
        val id = "microphone"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(id, ui.getString(R.string.mic_test), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, MicService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, id)
            .setSmallIcon(R.drawable.ic_probe)
            .setContentTitle(if (mode.reading) ui.getString(R.string.app_name) else ui.getString(R.string.testing))
            .setContentText(ui.getString(mode.title))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, ui.getString(R.string.end), stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(7, notification)
        }
    }

    private fun sample(frame: Level) {
        if (!Probe.running || stopping) return
        if (mode.reading && frame.samples > 0) {
            lastBlock = SystemClock.elapsedRealtime()
            if (recovery.received(frame.samples)) renderReading()
            if (fault.isNotEmpty()) fault = ""
        }
        val elapsed = SystemClock.elapsedRealtime() - started
        health.observe(frame)
        val state = when (frame.silenced) {
            true -> ui.getString(R.string.muted)
            false -> ui.getString(R.string.capturing)
            null -> ui.getString(R.string.unknown)
        }
        if (frame.silenced == true && mutedAt == null) mutedAt = elapsed
        if (frame.silenced != true) {
            mutedAt?.let { mutedDuration += elapsed - it }
            mutedAt = null
        }
        val route = "$state · ${frame.input}"
        if (lastRoute != route) {
            if (changes.size == 20) changes.removeFirst()
            changes.addLast("${elapsed}ms  $route")
            lastRoute = route
        }
        if (frame.db != null) {
            peak = maxOf(peak, frame.db)
            windows++
        }
        if (mode.reading) {
            val blocked = frame.silenced == true
            if (muted != blocked) {
                if (!blocked) lastBlock = SystemClock.elapsedRealtime()
                muted = blocked
                seek(Probe.focus.offset)
            }
            return
        }
        if (mode == Mode.MIC) {
            val remaining = ((QUICK_TEST_MS - elapsed + 999) / 1000).coerceAtLeast(0)
            val hint = when (health.result(true, false)) {
                CheckResult.MUTED -> R.string.muted
                CheckResult.SOUND -> R.string.check_sound
                else -> R.string.check_speak
            }
            publish(ui.getString(R.string.check_countdown, ui.getString(hint), remaining))
            return
        }
        val level = when {
            frame.silenced == true -> ui.getString(R.string.no_signal)
            frame.db == null -> ui.getString(R.string.updating)
            frame.db <= -96 -> ui.getString(R.string.no_signal)
            else -> "${frame.db} dBFS"
        }
        val reading = "${elapsed / 1000}s  ·  $level\n$route"
        publish(reading)
    }

    private fun publish(reading: String) {
        Probe.status = if (mode.reading || mode == Mode.MIC) reading else "${ui.getString(mode.title)}\n$reading"
        overlay?.update(reading, muted)
        Probe.observer?.invoke()
    }

    private fun fail(message: String) {
        stopping = true
        fault = message
        stopSelf()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.reflow()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (::mode.isInitialized && mode == Mode.READ) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopping = true
        if (loaded) activeId?.let { id ->
            Drafts(this).remember(id, Probe.script, Probe.focus.offset)
        }
        Probe.enableOverlay = null
        Probe.windowVisibility = null
        Probe.onAccessLost = null
        releaseAudio()
        speech?.close()
        Probe.pause = null
        Probe.seek = null
        handler.removeCallbacksAndMessages(null)
        overlay?.close()
        if (Probe.running) {
            val elapsed = SystemClock.elapsedRealtime() - started
            val summary = buildString {
                append(SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date()))
                append("  ·  " + ui.getString(mode.title) + "  ·  " + ui.getString(R.string.elapsed, elapsed / 1000))
                if (mode.mic) {
                    append("\n" + ui.getString(R.string.frames, windows, mutedDuration))
                    append("\n").append(if (peak <= -96) ui.getString(R.string.no_peak) else ui.getString(R.string.peak, peak))
                    changes.forEach { append("\n$it") }
                }
                if (mode.reading) append("\n" + ui.getString(R.string.gaps, Probe.gaps) + "\n" + speech?.stats.orEmpty() + speech?.semanticStats.orEmpty())
                if (recovery.retries > 0) append("\n" + ui.getString(R.string.mic_retry_stats, recovery.retries, recovery.recoveries))
                trace?.let { append("\n" + it.summary()) }
                if (fault.isNotEmpty()) append("\n$fault")
            }
            val result = health.result(mode.mic, fault.isNotEmpty())
            val checkedAt = System.currentTimeMillis()
            fun report(name: String) = getSharedPreferences(name, MODE_PRIVATE).edit()
                .putString("result", result.name)
                .putString("mode", mode.name)
                .putInt("inputType", health.inputType)
                .putBoolean("attached", overlay != null)
                .putLong("duration", elapsed / 1000)
                .putLong("checkedAt", checkedAt)
            report("results").putString("last", summary).apply()
            trace?.let {
                report("follow_report").putString("summary", summary).putString("events", it.details()).apply()
            }
            Probe.running = false
            Probe.quickTest = false
            Probe.showCheck = !mode.reading
            Probe.status = if (mode.reading) fault.ifEmpty { ui.getString(R.string.ended) } else ""
            Probe.reading = false
            Probe.recent = ""
            Probe.script = ""
            Probe.observer?.invoke()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
