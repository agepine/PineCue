package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class AudioRecoveryTest {
    @Test fun finiteRetriesRequireRealSamples() {
        val r = AudioRecovery()
        for (ms in listOf(500L,1000L,2000L)) {
            assertEquals(ms,r.interrupted(true))
            r.startingRetry()
            assertFalse(r.received(0))
            assertTrue(r.waiting)
        }
        assertNull(r.interrupted(true))
        assertFalse(r.waiting)
        assertTrue(r.exhausted)
        assertFalse(r.received(1600))
        assertEquals(3,r.retries)
        assertEquals(0,r.recoveries)
    }

    @Test fun intermittentFailuresCannotLoopForever() {
        val r = AudioRecovery()
        repeat(3) {
            assertNotNull(r.interrupted(true))
            r.startingRetry()
            assertTrue(r.received(1600))
            assertFalse(r.received(1600))
        }
        assertNull(r.interrupted(true))
        assertEquals(3,r.recoveries)
        r.cancel()
        assertFalse(r.exhausted)
        assertEquals(500L,r.interrupted(true))
    }

    @Test fun stableCaptureRestoresBudget() {
        val r = AudioRecovery()
        r.interrupted(true)
        r.startingRetry()
        repeat(50) { r.received(1600) }
        assertEquals(0,r.attempt)
        assertEquals(500L,r.interrupted(true))
        assertEquals(1,r.recoveries)
    }

    @Test fun permissionLossAndCancellationStopRetrying() {
        val r = AudioRecovery()
        assertNull(r.interrupted(false))
        assertFalse(r.waiting)
        assertTrue(r.exhausted)
        r.cancel()
        r.interrupted(true)
        r.cancel()
        assertFalse(r.waiting)
        assertFalse(r.received(1600))
        assertEquals(0,r.recoveries)
    }
}
