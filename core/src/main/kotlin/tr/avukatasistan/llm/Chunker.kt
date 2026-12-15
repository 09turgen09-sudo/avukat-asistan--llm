package tr.avukatasistan.llm

/**
 * Uzun metni modelin bağlam penceresine sığacak parçalara böler.
 * Gemma 4 E2B (.litertlm) dosyasında bağlam 4.096 token; istem + cevap payı için varsayılan 2.400 token.
 *
 * Token sayısı uygulamada gerçek tokenizer ile ([tokenCounter]) ölçülmelidir; varsayılan tahmin
 * Türkçe için temkinli (2,8 karakter ≈ 1 token).
 */
class TextChunker(
    private val maxTokens: Int = 2400,
    private val overlapChars: Int = 0,
    private val tokenCounter: (String) -> Int = { (it.length / 2.8).toInt() + 1 },
) {
    fun chunk(text: String): List<String> {
        if (tokenCounter(text) <= maxTokens) return listOf(text)
        val units = splitUnits(text)
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (u in units) {
            if (cur.isNotEmpty() && tokenCounter(cur.toString() + u) > maxTokens) {
                out += cur.toString()
                val tail = if (overlapChars > 0) cur.takeLast(overlapChars).toString() else ""
                cur.setLength(0)
                cur.append(tail)
            }
            if (tokenCounter(u) > maxTokens) {
                // Tek başına sığmayan birim: sert böl.
                if (cur.isNotEmpty()) { out += cur.toString(); cur.setLength(0) }
                out += hardSplit(u)
            } else {
                cur.append(u)
            }
        }
        if (cur.isNotBlank()) out += cur.toString()
        return out
    }

    /** Önce paragraflar, gerekirse cümleler. Ayırıcılar birimde kalır, böylece birleştirince metin aynen geri gelir. */
    private fun splitUnits(text: String): List<String> {
        val paras = Regex("(?<=\\n)").split(text).filter { it.isNotEmpty() }
        return paras.flatMap { p ->
            if (tokenCounter(p) <= maxTokens) listOf(p)
            else Regex("(?<=[.!?;:])\\s+").let { re ->
                val parts = mutableListOf<String>()
                var last = 0
                for (m in re.findAll(p)) { parts += p.substring(last, m.range.last + 1); last = m.range.last + 1 }
                parts += p.substring(last)
                parts.filter { it.isNotEmpty() }
            }
        }
    }

    private fun hardSplit(u: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        while (start < u.length) {
            var end = u.length
            while (end > start + 1 && tokenCounter(u.substring(start, end)) > maxTokens) end = start + (end - start) * 3 / 4
            // Kelime ortasında bölme.
            val space = u.lastIndexOf(' ', end - 1)
            if (end < u.length && space > start) end = space + 1
            out += u.substring(start, end)
            start = end
        }
        return out
    }
}
