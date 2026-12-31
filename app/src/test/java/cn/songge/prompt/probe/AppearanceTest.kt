package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.pow

class AppearanceTest {
    @Test fun themesCanFollowOrOverrideSystem() {
        for (system in listOf(false,true)) {
            assertEquals(system, resolvePalette(system,0,0).dark)
            assertFalse(resolvePalette(system,1,0).dark)
            assertTrue(resolvePalette(system,2,0).dark)
            assertTrue(resolvePalette(system,1,2).dark)
            assertFalse(resolvePalette(system,2,1).dark)
        }
    }

    @Test fun textContrastsWithBothBackgrounds() {
        fun luminance(hex: String): Double {
            val channels = hex.drop(1).chunked(2).map {
                val v = it.toInt(16) / 255.0
                if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return channels[0]*0.2126 + channels[1]*0.7152 + channels[2]*0.0722
        }
        fun check(fg: String, bg: String, minimum: Double = 4.5) {
            val a = luminance(fg)
            val b = luminance(bg)
            assertTrue("$fg on $bg",(maxOf(a,b)+0.05)/(minOf(a,b)+0.05) >= minimum)
        }
        for (dark in listOf(false,true)) {
            val c = Palette(dark)
            check(c.ink,c.canvas)
            check(c.body,c.sheet)
            check(c.muted,c.sheet)
            check(c.onMain,c.main)
            check(c.accent,c.pale)
            for (pair in highlights) check(if (dark) pair.first else pair.second,c.canvas)
        }
    }
}
