package cn.songge.prompt.probe

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.AudioFormat
import android.media.MediaRecorder
import android.os.Handler
import kotlin.concurrent.thread
import kotlin.math.log10
import kotlin.math.roundToInt

internal data class Level(val db: Int?, val silenced: Boolean?, val input: String,
                          val inputType: Int?, val samples: Int)

internal class Monitor(
    private val res: android.content.res.Resources,
    private val main: Handler,
    private val report: (Level) -> Unit,
    private val fail: (String) -> Unit,
    private val pcm: ((ShortArray, Int) -> Unit)? = null
) {
    @Volatile private var running = true
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            // A route change isn't another 200 ms of recorded audio.
            if (running) send(null)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        val rate = 16000
        val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { res.getString(R.string.unsupported) }
        val input = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
            .setBufferSizeInBytes(maxOf(minimum * 2, rate))
            .build()
        recorder = input
        input.registerAudioRecordingCallback({ task -> main.post(task) }, callback)
        input.startRecording()
        check(input.recordingState == AudioRecord.RECORDSTATE_RECORDING) { res.getString(R.string.mic_failed) }
        worker = thread(name = "prompt-meter") {
            try {
                val block = ShortArray(rate / if (pcm != null) 10 else 5)
                while (running) {
                    val count = input.read(block, 0, block.size, AudioRecord.READ_BLOCKING)
                    if (!running) break
                    check(count > 0) { res.getString(R.string.read_failed, count) }
                    pcm?.invoke(block, count)
                    var energy = 0.0
                    for (i in 0 until count) {
                        val v = block[i] / 32768.0
                        energy += v * v
                    }
                    val db = if (energy == 0.0) -96 else (10 * log10(energy / count)).roundToInt()
                    main.post { if (running) send(db.coerceIn(-96, 0), count) }
                }
            } catch (e: RuntimeException) {
                main.post { if (running) fail(e.message ?: res.getString(R.string.interrupted)) }
            }
        }
    }

    private fun send(db: Int?, count: Int = 0) {
        val input = recorder ?: return
        val level = try {
            val config = input.activeRecordingConfiguration
            val device = input.routedDevice ?: config?.audioDevice
            Level(db, config?.isClientSilenced, describe(device), device?.type, count)
        } catch (_: IllegalStateException) {
            if (running) fail(res.getString(R.string.interrupted))
            return
        }
        report(level)
    }

    private fun describe(device: AudioDeviceInfo?): String {
        if (device == null) return res.getString(R.string.input_pending)
        val route = res.inputName(device.type)
        return "$route #${device.id}"
    }

    fun close() {
        running = false
        val input = recorder ?: return
        recorder = null
        try {
            // A dead recorder may reject cleanup calls independently.
            try { input.unregisterAudioRecordingCallback(callback) } catch (_: RuntimeException) {}
            try { input.stop() } catch (_: RuntimeException) {}
            try { worker?.join(300) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        } finally {
            try { input.release() } catch (_: RuntimeException) {}
        }
    }
}

internal fun android.content.res.Resources.inputName(type: Int) = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> getString(R.string.built_in)
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> getString(R.string.bluetooth)
    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> getString(R.string.usb)
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> getString(R.string.wired)
    else -> getString(R.string.device, type)
}
