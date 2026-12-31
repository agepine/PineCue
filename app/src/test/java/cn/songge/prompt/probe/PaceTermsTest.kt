package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class PaceTermsTest {
    @Test fun predictionIsBoundedAndResets() {
        val p = Pace()
        assertEquals(0f, p.observe(100,2,false))
        val slow = p.observe(800,2,false)
        val quick = p.observe(1100,3,false)
        assertTrue(quick > slow)
        assertTrue(Pace.duration(quick) < Pace.duration(slow))
        assertEquals(0f, Pace.lead(quick, 6))
        assertTrue(Pace.lead(quick, 1) in .01f.. .32f)
        assertEquals(0f, p.observe(4000,3,false))
        assertEquals(0f, p.observe(4500,30,true))
        p.reset()
        assertEquals(0f,p.observe(200,1,false))
    }

    @Test fun aliasesKeepOriginalOffsets() {
        for ((name, spoken) in listOf("ChatGPT" to "chat G P T", "Claude" to "克劳德",
            "Codex" to "扣得克斯", "Agent" to "智能体", "Token" to "托肯",
            "API" to "A P I", "30kg" to "三十公斤", "AI" to "人工智能")) {
            val script = "我们来讲讲$name，接下来还有更多内容。"
            val f = Follow(script)
            val result = f.accept(0,600,"我们来讲讲$spoken")
            assertEquals(name,script.indexOf('，'),result.offset)
        }
    }

    @Test fun customDictionaryIsLiteralAndScoped() {
        val config = "Kotlin=科特林,扣特林\n其他名称=其它别名"
        val s = "我们使用 Kotlin 写程序"
        assertEquals(s.indexOf(" 写"),Follow(s, custom=config).accept(0,700,"我们使用科特林").offset)
        assertNull(Terms("只有中文",config).lookup("科特林"))
        assertTrue(runCatching { Terms.definitions(".*=任意") }.isFailure)
        assertTrue(runCatching { Terms.definitions("没有等号") }.isFailure)
    }

    @Test fun singleAliasAndPauseDoNotAdvance() {
        val f = Follow("今天讲解人工智能的应用，然后提到 Claude 的读音。")
        assertEquals(0,f.accept(0,500,"克劳德").offset)
        val anchored = f.accept(1,1000,"今天讲解")
        assertEquals(anchored.offset,f.accept(1,1100,"今天讲解呃").offset)
        assertEquals(0f,f.focus.speed)
    }
}
