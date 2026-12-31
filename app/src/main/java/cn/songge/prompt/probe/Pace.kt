package cn.songge.prompt.probe

/** Measured in normalized units per second. No extrapolated word is ever committed. */
internal class Pace {
    private var last = -1L
    private var speed = 0f

    fun reset() {
        last = -1L
        speed = 0f
    }

    fun observe(time: Long, units: Int, jump: Boolean): Float {
        val elapsed = time - last
        if (jump || units !in 1..5 || last < 0 || elapsed !in 120..1400) {
            speed = 0f
        } else {
            val measured = (1000f * units / elapsed).coerceIn(1.5f, 10f)
            speed = if (speed == 0f) measured else speed * .7f + measured * .3f
        }
        last = time
        return speed
    }

    companion object {
        fun duration(speed: Float) = if (speed <= 0f) 210L else
            (340 - speed * 21).toLong().coerceIn(140L, 290L)

        // Predict at most 300 ms ahead near a line ending. Keep the active line visible.
        fun lead(speed: Float, remaining: Int): Float =
            if (speed <= 0f || remaining !in 1..4) 0f
            else ((speed * .3f + 1 - remaining) * .12f).coerceIn(0f, .32f)
    }
}
