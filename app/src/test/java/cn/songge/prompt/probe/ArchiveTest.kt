package cn.songge.prompt.probe

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class ArchiveTest {
    private val items = listOf(Copy("第一篇", "开场\n".repeat(9999),true,10),
        Copy("空稿","",false,0), Copy("回顾", "AI 术语 🎤",false,3))
    private fun bytes() = ByteArrayOutputStream().apply { Archive.write(this,items) }.toByteArray()

    @Test fun roundTripLongDrafts() {
        assertEquals(items,Archive.read(bytes().inputStream()))
    }
    @Test fun rejectInvalidOrTruncatedFiles() {
        val data = bytes()
        for (invalid in listOf(data.copyOf(42), data+1.toByte(), byteArrayOf(2,3),
            data.clone().apply { this[301] = 0 })) {
            assertTrue(runCatching { Archive.read(invalid.inputStream()) }.isFailure)
        }
    }
    @Test fun fitsAnotherScreen() {
        val box = WindowBounds(500,950,750,700).fit(600,480,320,250)
        assertEquals(WindowBounds(0,0,600,480),box)
        assertEquals(WindowBounds(0,20,320,250),
            WindowBounds(-10,20,30,20).fit(500,300,320,250))
    }
}
