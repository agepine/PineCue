package cn.songge.prompt.probe

internal data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int) {
    fun fit(screenWidth: Int, screenHeight: Int, minWidth: Int, minHeight: Int): WindowBounds {
        val w = width.coerceIn(minWidth.coerceAtMost(screenWidth), screenWidth)
        val h = height.coerceIn(minHeight.coerceAtMost(screenHeight), screenHeight)
        return WindowBounds(x.coerceIn(0, screenWidth - w), y.coerceIn(0, screenHeight - h), w, h)
    }
}
