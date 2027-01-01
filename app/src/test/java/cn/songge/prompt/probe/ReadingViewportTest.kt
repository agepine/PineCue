package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class ReadingViewportTest {
    private fun first(active: Int, height: Int, count: Int = 10) =
        ReadingViewport.firstLine(active, count, height) { it * 40 }

    @Test fun openingMovesThroughRowsBeforeScrollStarts() {
        assertEquals(listOf(0, 0, 0, 1, 2, 3), (0..5).map { first(it, 160) })
        assertEquals(listOf(0, 0, 1, 2, 3, 4), (0..5).map { first(it, 120) })
        assertEquals(0, first(0, 400, 1))
    }

    @Test fun smallWindowsKeepTheCurrentAndNextLinesVisible() {
        assertEquals(6, first(6, 80))
        assertEquals(6, first(6, 119))
        assertEquals(5, first(6, 120))
        assertEquals(5, first(6, 159))
        assertEquals(4, first(6, 160))
        assertEquals(4, first(6, 800))
        assertEquals(6, first(6, 25))
    }

    @Test fun lastLineCanUseUnusedPreviewSpaceForContext() {
        assertEquals(8, first(9, 80))
        assertEquals(7, first(9, 120))
        assertEquals(7, first(9, 400))
    }

    @Test fun realLineBoundariesIncludePaddingAndMixedFonts() {
        val tops = intArrayOf(0, 46, 85, 137, 181, 219, 260)
        assertEquals(0, ReadingViewport.firstLine(2, 6, 181, tops::get))
        assertEquals(1, ReadingViewport.firstLine(2, 6, 180, tops::get))
        assertEquals(2, ReadingViewport.firstLine(2, 6, 134, tops::get))
        assertEquals(1, ReadingViewport.firstLine(3, 6, 173, tops::get))
        assertEquals(2, ReadingViewport.firstLine(3, 6, 172, tops::get))
    }

    @Test fun draggingAndReadingUseTheSameAnchorInBothDirections() {
        for (height in listOf(40, 80, 119, 120, 155, 160, 480)) {
            for (visible in 0..first(9, height)) {
                val active = ReadingViewport.dragFocus(visible, 10, height) { it * 40 }
                assertEquals(visible, first(active, height))
                if (visible == 0) assertEquals(0, active)
            }
        }
        assertEquals(5, ReadingViewport.dragFocus(3, 10, 160) { it * 40 })
        assertEquals(4, ReadingViewport.dragFocus(3, 10, 120) { it * 40 })
    }
}
