package cn.songge.prompt.probe

import android.app.Instrumentation
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams

/** Exercise real Android line metrics without a microphone or a user's drafts. */
internal fun Instrumentation.checkReader() {
    fun onUi(action: () -> Unit) {
        var error: Throwable? = null
        runOnMainSync { error = runCatching(action).exceptionOrNull() }
        error?.let { throw it }
    }
    val savedScript = Probe.script
    val savedFocus = Probe.focus
    val savedSeek = Probe.seek
    try {
        for (floating in listOf(false, true)) {
            lateinit var view: Reader
            fun resize(h: Int) {
                fun exact(pixels: Int) = View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY)
                val w = targetContext.resources.displayMetrics.widthPixels
                view.measure(exact(w), exact(h))
                view.layout(0, 0, w, h)
                view.refresh(true)
            }
            fun move(line: Int, jump: Boolean = true) {
                Probe.focus = Focus(view.layout.getLineStart(line), held = false, jump = jump)
                view.refresh()
            }
            fun touch(action: Int, y: Float) {
                val event = MotionEvent.obtain(10, 10, action, 25f, y, 0)
                try { view.onTouchEvent(event) } finally { event.recycle() }
            }
            fun expect(top: Int) {
                val expected = view.layout.getLineTop(top)
                check(view.scrollY == expected) {
                    "floating=$floating, expected top=$top at $expected, actual=${view.scrollY}"
                }
            }
            onUi {
                Probe.script = (1..12).joinToString("\n") { "第${it}行" }
                Probe.focus = Focus(0, true)
                view = Reader(targetContext, floating)
                view.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                resize(1400)
                check(view.layout.lineCount == 12)
                resize(view.layout.getLineTop(5))
                expect(0)
                move(1, false)
                expect(0)
                move(2, false)
                expect(0)
                move(3, false)
            }
            SystemClock.sleep(400) // Wait for the normal line transition on the main thread.
            onUi {
                expect(1)
                move(6)
                expect(4)
                val lines = view.layout
                Probe.seek = { offset, kind ->
                    check(kind == SeekKind.TAP)
                    Probe.focus = Focus(offset, held = true, jump = true)
                }
                val y = (lines.getLineTop(5) + lines.getLineBottom(5)) / 2f - view.scrollY
                touch(MotionEvent.ACTION_DOWN, y)
                touch(MotionEvent.ACTION_UP, y)
                check(Probe.focus.offset == lines.getLineStart(5))
                expect(3)
                resize(lines.getLineTop(7) - lines.getLineTop(4))
                expect(4)
                resize(lines.getLineTop(7) - lines.getLineTop(5))
                expect(5)
                resize(lines.getLineTop(5))
                expect(3)
                move(0)
                expect(0)

                // No explicit breaks. A two-row drag back should keep the new page on release.
                Probe.script = "这是一段连续的口播测试稿".repeat(100)
                view = Reader(targetContext, floating)
                view.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                resize(1400)
                resize(view.layout.getLineTop(5))
                move(6)
                expect(4)
                Probe.seek = { offset, kind ->
                    check(kind == SeekKind.DRAG)
                    Probe.focus = Focus(offset, held = true, jump = true)
                }
                val end = 5f + view.scrollY - view.layout.getLineTop(2)
                touch(MotionEvent.ACTION_DOWN, 5f)
                touch(MotionEvent.ACTION_MOVE, end)
                expect(2)
                touch(MotionEvent.ACTION_UP, end)
                check(Probe.focus.offset == view.layout.getLineStart(4))
                expect(2)
            }
        }
    } finally {
        onUi {
            Probe.script = savedScript
            Probe.focus = savedFocus
            Probe.seek = savedSeek
        }
    }
}
