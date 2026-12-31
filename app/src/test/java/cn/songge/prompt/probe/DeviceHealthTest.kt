package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class DeviceHealthTest {
    @Test fun silenceAndAudioSpikesAreNotSystemMute() {
        val h = DeviceHealth()
        repeat(6) { h.observe(Level(-96,null,"Unknown",null,1600)) }
        assertEquals(CheckResult.SHORT,h.result(true,false))
        h.observe(Level(-20,false,"USB #5",22,3200))
        assertEquals(CheckResult.QUIET,h.result(true,false))
        h.observe(Level(-25,null,"USB #5",22,3200))
        assertEquals(CheckResult.SOUND,h.result(true,false))
        assertEquals(22,h.inputType)
    }

    @Test fun transientSilencingIsRememberedEvenAfterRecovery() {
        val h = DeviceHealth()
        h.observe(Level(null,true,"Unknown",null,1600))
        repeat(8) { h.observe(Level(-35,false,"Mic #3",15,1600)) }
        assertEquals(CheckResult.MUTED,h.result(true,false))
        assertEquals(CheckResult.ERROR,h.result(true,true))
    }

    @Test fun routeChangesAreNotSamplesAndWindowOnlyDoesNotClaimAudio() {
        val h = DeviceHealth()
        repeat(20) { h.observe(Level(null,false,"Headset #2",3,0)) }
        assertEquals(CheckResult.SHORT,h.result(true,false))
        assertEquals(CheckResult.WINDOW,h.result(false,false))
        assertEquals(CheckResult.ERROR,h.result(false,true))
    }
}
