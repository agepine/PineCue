package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FollowTest {
    private val first = "今天我们讨论怎样录视频。"
    private val repeated = "我们看一个例子"
    private val near = "剪辑软件可以自动删掉停顿"
    private val far = "提词器可以跟着语速滚动"
    private val script = first + repeated + "，" + near + "。\n换个角度再想一想，先看镜头的位置。\n" +
        repeated + "，" + far + "。"

    @Test fun holdAndResume() {
        for (target in listOf(near, far, "")) {
            val f = Follow(script)
            val end = f.accept(0, 1000, first, true).offset
            assertEquals(first.length - 1, end)
            val off = "刚才我突然想起家里养的小猫"
            for (i in 1..off.length + repeated.length) {
                val pos = f.accept(1, 1000L + 200*i, (off + repeated).take(i))
                assertEquals("ambiguous at $i", end, pos.offset)
            }
            if (target.isEmpty()) continue
            for (i in 1..target.length) {
                val pos = f.accept(1, 6000L + 200*i, off + repeated + target.take(i))
                assertTrue(pos.offset == end || pos.offset >= script.indexOf(target))
            }
            assertEquals(script.indexOf(target) + target.length, f.focus.offset)
        }
    }

    @Test fun middleAndReread() {
        val f = Follow(script)
        assertTrue(f.accept(0, 1000, far, true).jump)
        assertEquals(script.length-1, f.focus.offset)
        f.accept(1, 2000, "插一句题外话", true)
        assertEquals(script.length-1, f.accept(2, 2100, repeated).offset)
        assertTrue(f.accept(2, 3000, repeated + near).jump)
        assertEquals(script.indexOf(near) + near.length, f.focus.offset)
    }

    @Test fun revisionsAndSeeks() {
        val f = Follow(script)
        val one = f.accept(0, 200, "今天我们")
        assertEquals(one, f.accept(0, 400, "今天我们"))
        assertEquals(one.offset, f.accept(0, 500, "今天我").offset)
        assertEquals(one.offset, f.accept(0, 600, "今天我们").offset)
        f.accept(0, 700, first, true)
        f.accept(1, 800, "嗯")
        assertEquals(first.length-1, f.accept(0, 900, far).offset)
        assertEquals(first.length-1, f.accept(1, 750, far).offset)
        f.seek(script.indexOf(far))
        assertEquals(script.indexOf(far)+3, f.accept(0, 250, "提瓷器").offset)
    }

    @Test fun alternateReadings() {
        val script = "今年的比例是30%，用 AI 工具做个检查。"
        val f = Follow(script)
        assertEquals(script.indexOf('，'), f.accept(0, 800, "今年的比例是百分之三十").offset)
        assertEquals(script.length-1, f.accept(0, 1000, "今年的比例是百分之三十用ai工具作个检查").offset)
        val g = Follow("2026年，我们的新产品正式上线。")
        assertEquals(5, g.accept(0, 200, "二零二六年").offset)
    }

    @Test fun singleHotwordCannotJump() {
        val f = Follow(script + "使用ChatGPT生成文稿")
        assertEquals(0, f.accept(0, 500, "chatgpt").offset)
        assertEquals(0, f.accept(0, 700, far.take(5)).offset)
        assertEquals(0, f.accept(0, 1000, far.take(5)).offset)
        assertTrue(f.accept(0, 1200, far.take(6)).jump)
    }

    @Test fun skipsAndFiller() {
        val f = Follow(script)
        f.accept(0, 200, "今天我们嗯讨论")
        assertEquals(first.length - 1, f.accept(0, 600, "今天我们嗯讨论怎么录视频").offset)
    }

    @Test fun reverseAmbiguity() {
        val reverse = script.replace(near, "TEMP").replace(far, near).replace("TEMP", far)
        for (target in listOf(near, far)) {
            val f = Follow(reverse)
            val anchor = f.accept(0, 300, first, true).offset
            f.accept(1, 800, "刚想起一些无关的内容", true)
            assertEquals(anchor, f.accept(2, 1100, repeated).offset)
            assertEquals(reverse.indexOf(target) + target.length,
                f.accept(2, 1500, repeated + target).offset)
        }
    }

    @Test fun punctuationAndHomophones() {
        val f = Follow("说说，口播！\n提词器怎么用？")
        f.accept(0, 400, "说说口波", true)
        assertEquals("说说，口播！\n提词器".length, f.accept(1, 700, "题瓷器").offset)
        assertEquals("说说，口播！\n提词器怎么用".length, f.accept(1, 1000, "题瓷器怎么用").offset)
    }

    @Test fun repeatedTokenAndLateFinal() {
        val f = Follow(script)
        f.accept(0, 500, "今天我们讨论怎样")
        val pos = f.accept(0, 650, "今天我们讨论怎样", true)
        assertEquals(pos, f.accept(0, 800, far, true))
        assertEquals(pos.offset, f.accept(1, 900, "").offset)
    }

    @Test fun localReplay() {
        val path = System.getenv("PROMPT_REPLAY_DIR")
        org.junit.Assume.assumeNotNull(path)
        val dir = File(path!!)
        require(dir.isDirectory && dir.listFiles()!!.any { it.extension == "tsv" })
        for (file in dir.listFiles()!!.filter { it.extension == "tsv" }) {
            val script = File(dir, file.name.substringBefore('-') + ".txt").readText().trim()
            fun replay(): List<String> {
                val f = Follow(script)
                return file.readLines().map {
                    val (ms, elapsed, segment, final, text) = it.split('\t', limit=5)
                    val pos = f.accept(segment.toInt(), ms.toLong(), text, final == "1")
                    listOf(ms, elapsed, pos.offset, pos.held, pos.jump).joinToString("\t")
                }
            }
            val trace = replay()
            assertEquals(trace, replay())
            File(dir, file.nameWithoutExtension + ".trace").writeText(trace.joinToString("\n"))
        }
    }
}
