package cn.songge.prompt.probe

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SampleDraftTest {
    private val script = File("src/main/res/raw/voice_follow_sample.txt").readText().trimEnd()

    @Test fun bothExamplesWaitForDistinctWordsAfterAnAside() {
        val intro = "我想试试能不能让稿子跟着我走"
        val repeated = "我们看一个例子"
        val tracker = Follow(script)
        assertEquals(2, Regex(repeated).findAll(script).count())
        val first = tracker.accept(0, 5000, intro, true).offset
        assertEquals(script.indexOf("跟着我走") + 4, first)
        for (ending in listOf("提词器可以跟着语速滚动","悬浮窗可以放在镜头旁边")) {
            val test = Follow(script, first)
            test.accept(0, 6000, "对了我还想聊聊昨天吃的那碗面", true)
            assertEquals(first, test.accept(1,8000,repeated).offset)
            assertEquals(script.indexOf(ending) + ending.length,
                test.accept(1,10500,repeated + ending,true).offset)
        }
    }

    @Test fun sampleSupportsSequentialReadingThroughTheLastLine() {
        val tracker = Follow(script)
        assertTrue(script.length > 600)
        assertTrue(passages(script).size in 1..800)
        script.lineSequence().filter { it.isNotBlank() }.forEachIndexed { index, line ->
            val result = tracker.accept(index, (index + 1) * 10000L, line, true)
            assertEquals(line, script.indexOf(line) + line.indexOfLast { it.isLetterOrDigit() } + 1,
                result.offset)
        }
    }
}
