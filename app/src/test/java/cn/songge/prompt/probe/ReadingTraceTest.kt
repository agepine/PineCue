package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class ReadingTraceTest {
    private val script = "我以前最怕的，是讲到一半突然想到一个好例子。"
    private val spoken = "我最怕说到一半脑子里突然冒出一个好例子"
    private val passage = passages(script).single()
    private val query = Query(1,1000,spoken,0)
    private val result = Match(query,passage,0,.889f,.123f)

    @Test fun noDetailsWithoutOptIn() {
        val trace = ReadingTrace(false,false,script) { 1000 }
        trace.text(0,5,spoken,12,5,88)
        trace.manual(SeekKind.DRAG,5,0)
        trace.semantic(result,Verdict.WAIT)
        trace.semantic(result,Verdict.ACCEPT,12)
        assertEquals("",trace.details())
        assertEquals("定位次数  文字 1 · 语义 1 · 手动 1",trace.summary())
    }

    @Test fun boundedTimelineAndReason() {
        val trace = ReadingTrace(true,true,script) { 1200 }
        repeat(501) { trace.text(1,2,"hello",12,5,55) }
        trace.manual(SeekKind.TAP,2,10)
        trace.semantic(result,Verdict.WAIT)
        assertTrue(trace.details().contains("3 older events omitted"))
        assertTrue(trace.details().contains("Tap  2 → 10"))
        assertTrue(trace.details().contains("Waiting for confirmation"))
        assertTrue(trace.details().contains("0.889"))
        assertTrue(trace.details().contains(spoken))
    }

    @Test fun strongParaphraseAdvancesBeforeNextVerbatimSentence() {
        val g = Fusion()
        assertEquals(script.indexOf("例子")+2, g.consider(result, Focus(0,true),1,1200,spoken+"讲吧"))
        assertEquals(Verdict.ACCEPT,g.verdict)
    }

    @Test fun twoLocalMatchesAdvancePastPunctuationToEvidenceWithinSentence() {
        val g = Fusion()
        val p = passage.copy(start=3,end=passage.end+3)
        val a = "我最怕说到一半脑子"
        val b = a+"里突然"
        val one = Match(Query(0,1000,a,0),p,3,.786f,.232f)
        val two = Match(Query(0,1700,b,0),p,3,.817f,.26f)
        assertNull(g.consider(one,Focus(0,true),0,1100,a))
        assertEquals(3 + script.indexOf("突然") + 2,g.consider(two,Focus(0,true),0,1800,b))
    }

    @Test fun remoteAndAmbiguousCannotUseSingleMatch() {
        val remote = result.copy(passage=passage.copy(start=120,end=120+passage.end))
        for (m in listOf(remote,result.copy(gap=.07f),result.copy(score=.7f),
            result.copy(rejection=Verdict.REPEAT))) {
            assertNull(Fusion().consider(m,Focus(0,true),1,1100,spoken))
        }
    }

    @Test fun rejectRevisionsAndAllowOnlyShortAppendsAtOriginalPosition() {
        val prefix = "很久以前"
        val q = query.copy(snapshotLength=prefix.length+spoken.length)
        assertTrue(q.stillValid(prefix+spoken+"接着说"))
        assertFalse(q.stillValid(prefix+spoken+"后面已经说了很多话"))
        assertFalse(q.stillValid(prefix+spoken.replace("冒出","改成")))
        assertFalse(q.stillValid(spoken))
    }
}
