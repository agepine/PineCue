package cn.songge.prompt.probe

import android.content.pm.ActivityInfo
import org.junit.Assert.*
import org.junit.Test

class ReadingDisplayTest {
    @Test fun fullScreenCanFollowSensorOrRespectSystemLock() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, readerRotation(0))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, readerRotation(1))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, readerRotation(2))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, readerRotation(3))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, readerRotation(55))
    }

    @Test fun retiredHalfTurnFallsBackToNormalWithoutChangingOrientationOptions() {
        assertEquals(listOf(0,1,2,0), (0..3).map(ReadingDisplay.MIRROR::validIndex))
        assertEquals(3,ReadingDisplay.ROTATION.validIndex(3))
    }

    @Test fun transformsKeepBothAxesIndependent() {
        assertEquals(listOf(1f to 1f,-1f to 1f,1f to -1f),
            ScriptMirror.entries.map { it.x to it.y })
        assertEquals(ScriptMirror.entries.size,ReadingDisplay.MIRROR.labels.size)
    }
}
