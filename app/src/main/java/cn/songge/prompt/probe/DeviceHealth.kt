package cn.songge.prompt.probe

internal enum class CheckResult { SOUND, QUIET, SHORT, MUTED, WINDOW, ERROR }

internal const val QUICK_TEST_MS = 6000L

/** Meter data only. Android can report silencing even between two audio blocks. */
internal class DeviceHealth {
    var inputType = -1
        private set
    private var silenced = false
    private var samples = 0L
    private var audible = 0L

    fun observe(level: Level) {
        level.inputType?.let { inputType = it }
        if (level.silenced == true) silenced = true
        val db = level.db ?: return
        samples += level.samples
        if (level.silenced != true && db >= -60) audible += level.samples
    }

    fun result(mic: Boolean, failed: Boolean): CheckResult = when {
        failed -> CheckResult.ERROR
        !mic -> CheckResult.WINDOW
        silenced -> CheckResult.MUTED
        samples < 16 * 800 -> CheckResult.SHORT
        audible >= 16 * 400 -> CheckResult.SOUND
        else -> CheckResult.QUIET
    }
}
