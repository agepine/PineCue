package cn.songge.prompt.probe

/** Compile once per manuscript. No user input is interpreted as a pattern. */
internal class Terms(script: String, custom: String = "") {
    private val aliases = mutableMapOf<String, String>()
    private val token: Regex

    init {
        val groups = definitions(builtin) + definitions(custom)
        val compactScript = key(script)
        val forms = linkedSetOf<String>()
        for ((name, alternatives) in groups) {
            // Activate a pronunciation only for a term actually in this manuscript.
            if (key(name) !in compactScript) continue
            for (form in alternatives + name) {
                val id = key(form)
                aliases[id] = key(name)
                forms.add(id)
            }
        }
        val patterns = forms.sortedByDescending { it.length }.map { form ->
            if (form.all { it in 'a'..'z' || it.isDigit() }) {
                form.map { Regex.escape(it.toString()) }.joinToString("[ \\t]*") + "(?![a-zA-Z])"
            } else Regex.escape(form)
        }
        token = Regex((patterns + ordinary).joinToString("|"), RegexOption.IGNORE_CASE)
    }

    fun matches(text: String) = token.findAll(text)
    fun lookup(text: String) = aliases[key(text)]

    class Invalid(val line: Int?) : IllegalArgumentException()

    companion object {
        private const val ordinary = "[A-Za-z]+|[0-9]+(?:[.][0-9]+)?[%％]?|[\\p{L}\\p{N}]"
        private const val builtin = """ChatGPT=恰特吉皮提,恰特GPT,查特GPT,恰特基皮提
Codex=扣得克斯,扣德克斯,科德克斯,考得克斯
Claude=克劳德,克洛德
Agent=智能体,诶劲特
Token=托肯,令牌
Gemini=杰米尼,杰米奈
AI=人工智能,诶爱
Skill=斯基尔
API=诶皮爱
GPT=吉皮提,基皮提
kg=千克,公斤
km=公里,千米
cm=厘米
mm=毫米
GB=吉字节
Hz=赫兹"""
        private fun key(s: String) = s.lowercase().filterNot { it.isWhitespace() }
        fun definitions(text: String): List<Pair<String, List<String>>> {
            val rows = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (rows.size > 80) throw Invalid(null)
            return rows.mapIndexed { i, row ->
                val name = row.substringBefore('=').trim()
                val names = row.substringAfter('=', "").split(',', '，').map { it.trim() }
                if (names.size > 8 || !(names + name).all { part ->
                    part.length in 1..32 && part.any(Char::isLetter) &&
                        part.all { it.isLetterOrDigit() || it == ' ' }
                }) throw Invalid(i + 1)
                name to names
            }
        }
    }
}
