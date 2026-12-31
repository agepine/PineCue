package cn.songge.prompt.probe

import android.content.Context
import android.content.pm.ActivityInfo

internal enum class ReadingDisplay(val key: String, val title: Int, val icon: Int, val note: Int,
                                   val labels: List<Int>) {
    ROTATION("readerRotation", R.string.reader_orientation, R.drawable.ui_rotate, R.string.rotate_note,
        listOf(R.string.rotate_auto, R.string.rotate_system, R.string.rotate_portrait, R.string.rotate_landscape)),
    MIRROR("readerMirror", R.string.reader_mirror, R.drawable.ui_mirror, R.string.mirror_note,
        listOf(R.string.mirror_none, R.string.mirror_x, R.string.mirror_y));

    fun value(context: Context) = validIndex(context.readingPrefs.getInt(key,0))
    fun validIndex(saved: Int) = saved.takeIf { it in labels.indices } ?: 0
}

internal fun readerRotation(option: Int) = when (option) {
    0 -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
    2 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    3 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

internal enum class ScriptMirror(val x: Float, val y: Float) {
    NORMAL(1f,1f), HORIZONTAL(-1f,1f), VERTICAL(1f,-1f)
}
