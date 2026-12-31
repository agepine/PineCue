package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class ReadingModeTest {
    @Test fun homeHasThreeDistinctReadingModes() {
        val modes = Mode.entries.filter { it.reading }
        assertEquals(listOf(Mode.READ, Mode.FLOAT, Mode.LIVE), modes)
        assertEquals(3, modes.map { it.title }.distinct().size)
        assertTrue(modes.all { it.mic })
    }

    @Test fun onlyExplicitAccessibilityOverlayRequiresTheService() {
        assertFalse(Mode.READ.window)
        assertFalse(Mode.READ.accessible)
        assertTrue(Mode.FLOAT.window)
        assertFalse(Mode.FLOAT.accessible)
        assertTrue(Mode.LIVE.window)
        assertTrue(Mode.LIVE.accessible)
    }
}
