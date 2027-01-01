package cn.songge.prompt.probe

/** Use actual wrapped line boundaries, including font padding and variable line heights. */
internal object ReadingViewport {
    // Android Layout also accepts lineCount as the bottom of the last line.
    inline fun firstLine(active: Int, count: Int, height: Int, top: (Int) -> Int): Int {
        val bottom = top(minOf(active + 2, count))
        var first = active
        while (first > 0 && active - first < 2 && bottom - top(first - 1) <= height) first--
        return first
    }

    // Dragging moves the page. Select the row that keeps that page in place on release.
    inline fun dragFocus(first: Int, count: Int, height: Int, top: (Int) -> Int): Int {
        if (first == 0) return 0
        var active = first
        while (active < minOf(first + 2, count - 1) &&
            firstLine(active + 1, count, height, top) <= first) active++
        return active
    }
}
