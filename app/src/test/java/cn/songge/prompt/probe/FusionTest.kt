package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class FusionTest {
    private val p = Passage(90, 110, "我们看一个例子，提词器可以跟着语速滚动")
    private val f = Focus(8, true)
    private val start = "说话快慢决定了提词器"
    private fun match(t: Long, text: String, score: Float = .78f, gap: Float = .13f) =
        Match(Query(1,t,text,8), p, 5, score, gap)
    private fun offer(g: Fusion, t: Long, text: String) =
        g.consider(match(t,text), f, 1, t+100, text)

    @Test fun stableEvidenceLocatesOnlySentenceStart() {
        val g = Fusion()
        assertNull(offer(g,500,start))
        assertEquals(90,offer(g,1100,start+"滚屏的速度"))
        assertNull(offer(g,1700,start+"滚屏的速度非常快"))
    }

    @Test fun staleAndAmbiguousCannotJump() {
        val g = Fusion()
        val text = start+"滚屏"
        for (kind in 0..6) {
            g.clear()
            assertNull(offer(g,500,start))
            val m = match(1100,text)
            assertNull(when(kind) {
                0 -> g.consider(m,f,1,2000,text)
                1 -> g.consider(m,f,2,1200,text)
                2 -> g.consider(m,f.copy(offset=21),1,1200,text)
                3 -> g.consider(m.copy(gap=.02f),f,1,1200,text)
                4 -> g.consider(m,f.copy(held=false),1,1200,text)
                5 -> offer(g,1100,start)
                else -> offer(g,1100,"这是突然改口说的完全不同的提词器")
            })
        }
    }

    @Test fun fillerAloneIsInsufficient() {
        val g = Fusion()
        val filler = "今天我们可以先去小区"
        assertNull(offer(g,500,filler))
        assertNull(offer(g,1100,filler+"看几只小猫"))
    }

    @Test fun detourDoesNotReplayTheJustFinishedSentence() {
        val speech = FreshSpeech()
        val first = "今天我们来聊聊怎样把一条口播录得更自然"
        assertEquals("", speech.tail(0,first,false))
        assertEquals("说实话", speech.tail(0,first+"说实话",true))
        assertEquals("我上周去公园", speech.tail(0,first.replace("得","的")+"我上周去公园",true))
        assertEquals(start,speech.tail(1,start,true))
        val g = Fusion()
        for ((i,t) in listOf(first+"说实话", first+"说实话我上周").withIndex()) {
            val q = Query(0,1000L + 700*i,t,20)
            val m = Match(q,Passage(0,20,first),0,.93f,.28f)
            assertNull(g.consider(m,Focus(20,true),0,q.time,t))
        }
    }

    @Test fun resumeWordTrackingAfterJump() {
        val s = "前半段需要略过的原稿。后半段要说的是如何在黑夜拍摄。"
        val follow = Follow(s)
        val start = s.indexOf("后半段")
        follow.anchor(start)
        assertEquals(start,follow.focus.offset)
        assertEquals(start+3,follow.accept(1,1000,"后半段").offset)
    }
}
