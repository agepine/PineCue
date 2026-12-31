package cn.songge.prompt.probe

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class LanguageTest {
    @Test fun englishRecognitionPreservesScriptOffsets() {
        val first = "Take a deep breath and speak at your own pace"
        val second = "Now let us finish with a simple example"
        val script = "$first.\n$second."
        val follow = Follow(script)
        assertEquals(first.length, follow.accept(0, 2000, first.uppercase(), true).offset)
        assertEquals(script.length - 1, follow.accept(1, 4100, second.lowercase(), true).offset)
    }

    @Test fun bothLanguagesProvideTheSameMessagesAndArguments() {
        fun messages(folder: String): Map<String, Set<String>> {
            val file = File("src/main/res/$folder/strings.xml")
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = root.documentElement.childNodes
            val args = Regex("""%\d+\$(?:\.\d+)?[sdf]""")
            return buildMap {
                for (i in 0 until nodes.length) {
                    val item = nodes.item(i)
                    val name = item.attributes?.getNamedItem("name")?.nodeValue ?: continue
                    assertTrue(name, item.textContent.isNotBlank())
                    put(item.nodeName + "/" + name, args.findAll(item.textContent).map { it.value }.toSet())
                }
            }
        }
        val source = messages("values")
        assertTrue(source.getValue("string/progress").size == 2)
        assertEquals(source, messages("values-en"))
    }
}
