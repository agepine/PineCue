package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class FreshSpeechTest {
    private val old = "我们今天要介绍"
    private val next = "如何拍好口播视频"

    @Test fun revisionsPreserveAllEightNewCharacters() {
        val f = FreshSpeech()
        f.query(0, 100, old, Focus(old.length,false), old)
        for (revision in listOf("我们今天介绍","我们今天要来介绍","咱们今天要介绍",
            "我们今天要来给你介绍","我们今天要介绍")) {
            val q = f.query(0,1100,revision+next,Focus(old.length,true),old)
            assertEquals(next,q.heard)
            assertTrue(q.stillValid(revision+next))
            assertFalse(q.stillValid(revision+next.dropLast(1)+"吧"))
        }
    }

    @Test fun revisionAloneDoesNotRepeatConfirmedWords() {
        val f = FreshSpeech()
        f.tail(1,old,false)
        assertEquals("",f.tail(1,"我们今天要来介绍",true))
        assertEquals("",f.tail(1,"我们今天",true))
        assertEquals(next,f.tail(1,"我们今天介绍"+next,true))
        assertEquals(old+next,f.tail(2,old+next,true))
    }

    @Test fun majorRewriteIsHeldUntilReliableEvidence() {
        val f = FreshSpeech()
        f.tail(0,old,false)
        assertEquals("",f.tail(0,"窗边有一束鲜花"+next,true))
        f.tail(0,"新的起点",false)
        assertEquals(next,f.tail(0,"新的起点"+next,true))
    }

    @Test fun stableLongPrefixAndUtteranceLimit() {
        val f = FreshSpeech()
        val prefix = "稳定的文字".repeat(80)
        f.tail(1,prefix+old,false)
        val revised = prefix+"我们今天介绍"
        assertEquals(next,f.tail(1,revised+next,true))
        assertEquals(next.repeat(6).takeLast(36),f.tail(1,revised+next.repeat(6),true))
    }
}
