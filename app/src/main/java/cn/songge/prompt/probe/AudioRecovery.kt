package cn.songge.prompt.probe

/** Main-thread state for one reading session. A successful open alone is not recovery. */
internal class AudioRecovery {
    private val delays = longArrayOf(500, 1000, 2000)
    private var stableSamples = 0L
    var attempt = 0
        private set
    var waiting = false
        private set
    var exhausted = false
        private set
    var retries = 0
        private set
    var recoveries = 0
        private set

    fun interrupted(canRetry: Boolean): Long? {
        stableSamples = 0
        val delay = if (canRetry) delays.getOrNull(attempt) else null
        waiting = delay != null
        exhausted = !waiting
        if (waiting) attempt++
        return delay
    }

    fun startingRetry() {
        if (waiting) retries++
    }

    // Count real 16 kHz input blocks, including quiet audio, never route notifications.
    fun received(count: Int): Boolean {
        if (count <= 0 || exhausted) return false
        val recovered = waiting
        if (recovered) {
            waiting = false
            recoveries++
        }
        stableSamples += count
        if (stableSamples >= 5 * 16000) attempt = 0
        return recovered
    }

    fun cancel() {
        attempt = 0
        stableSamples = 0
        waiting = false
        exhausted = false
    }
}
