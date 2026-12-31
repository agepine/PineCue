package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class LocalContextTest {
    private val script = "悬浮窗可以放在镜头旁边。工具栏隐藏以后，窗口还是刚才的大小。"
    private val parts = passages(script)
    private val offset = script.indexOf("隐藏")
    private val first = "自动消失以后悬浮窗"
    private val next = "自动消失以后悬浮窗口依然"
    private val vectors = listOf(floatArrayOf(1f,0f),floatArrayOf(0f,1f))
    private val index = SemanticIndex(parts,vectors)
    private fun resolve(q: Query) = index.resolve(q) {
        if (it == q.heard) floatArrayOf(.70f,.64f) else floatArrayOf(.69f,.76f)
    }!!

    @Test fun knownWordsHelpRankingOnlyWhileHeldAndDoNotReplaceNewSpeech() {
        val f = FreshSpeech()
        val pos = Focus(offset,true)
        f.query(0,100,"当工具栏",pos.copy(held=false),script)
        val q = f.query(0,1100,"当工具栏$first",pos,script)
        assertEquals(first,q.heard)
        assertEquals("工具栏",q.lead)
        assertTrue(q.stillValid("当工具栏$first"))
        assertFalse(q.stillValid("当工具栏完全不一样的句子"))
        assertEquals("工具栏$first",f.query(1,4300,"读到下一句",pos,script).lead)
        assertEquals("",f.query(2,8700,"已经隔了很久",pos,script).lead)
        assertEquals("",f.query(3,8800,"已经换了位置",Focus(0,true),script).lead)
    }

    @Test fun twoObservationsAdvanceOnlyToSpokenWord() {
        val f = Fusion()
        val pos = Focus(offset,true)
        val q = Query(0,1000,first,offset,lead="工具栏")
        val a = resolve(q)
        assertTrue(a.localSupport)
        assertEquals(1,a.index)
        assertNull(f.consider(a,pos,0,1100,first))
        assertEquals(Verdict.WAIT,f.verdict)
        val b = resolve(Query(0,1600,next,offset,lead="工具栏"))
        assertEquals(script.indexOf("窗口")+2,f.consider(b,pos,0,1700,next))
    }

    @Test fun noExtraInferenceForClearRemoteEvidenceOrUnrelatedSpeech() {
        for ((text,scores) in listOf(first to floatArrayOf(.87f,.63f),
            "晚饭想吃些什么呢" to floatArrayOf(.62f,.58f))) {
            var count = 0
            val q = Query(0,1500,text,offset,lead="工具栏")
            val m = index.resolve(q) { count++; scores }!!
            assertFalse(m.localSupport)
            assertEquals(1,count)
            assertEquals(0,m.index)
        }
    }

    @Test fun sharedEndingsAndDuplicateClausesStayAmbiguous() {
        for (s in listOf("今天还是刚才的大小。明天还是刚才的大小。","工具栏隐藏以后，窗口还是刚才的大小。".repeat(2))) {
            val ix = SemanticIndex(passages(s),vectors)
            val q = Query(1,1200,if (s.startsWith("今天")) "大小还是刚才的大小" else first,
                passages(s).last().start,lead="工具栏")
            val m = ix.resolve(q) {
                if (it == q.heard) floatArrayOf(.70f,.64f) else floatArrayOf(.62f,.80f)
            }!!
            assertFalse(m.localSupport)
            assertNotNull(m.rejection)
        }
    }
}
