package cn.songge.prompt.probe

import org.junit.Assert.*
import org.junit.Test

class SemanticTest {
    @Test fun offsetsAndTokenization() {
        val s = "第一段完整的话。\n  第二段有 AI 术语！"
        val parts = passages(s)
        assertEquals(2, parts.size)
        assertEquals("第二段有 AI 术语", s.substring(parts[1].start, parts[1].end))
        val wp = WordPiece(listOf("[CLS]", "[SEP]", "[UNK]", "我", "chat", "##gpt").withIndex()
            .associate { it.value to it.index })
        assertArrayEquals(longArrayOf(0,3,4,5,2,1), wp.encode("我，ChatGPT。好"))
    }
    @Test fun candidateNeedsMargin() {
        val p = passages("这段聊聊剪辑工具。这段讲讲智能录音。")
        val index = SemanticIndex(p, listOf(floatArrayOf(1f,0f), floatArrayOf(0f,1f)))
        val q = Query(1, 3000, "软件会把安静的地方删掉", 0)
        assertEquals(0, index.find(q, floatArrayOf(.85f,.32f))!!.index)
        assertNull(index.find(q, floatArrayOf(.7f,.69f)))
        assertNull(index.find(q.copy(heard="剪辑工具"), floatArrayOf(.9f,.1f)))
        assertNull(index.find(q, floatArrayOf(.35f,.5f)))
    }
    @Test fun repeatedFragmentCannotSelect() {
        val p = passages("我们再来看一个例子软件。我们再来看一个例子录音。")
        val index = SemanticIndex(p, listOf(floatArrayOf(1f,0f), floatArrayOf(0f,1f)))
        assertNull(index.find(Query(0, 0, "我们再来看一个例子", 0), floatArrayOf(.95f,.2f)))
    }
}
