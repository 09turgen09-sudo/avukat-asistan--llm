package tr.avukatasistan.net

/** Bağımlılıksız küçük JSON okuyucu/yazıcı (yalnızca MCP istemcisi için). */
internal object Json {
    fun write(v: Any?): String = StringBuilder().also { write(v, it) }.toString()

    private fun write(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is String -> str(v, sb)
            is Boolean, is Int, is Long -> sb.append(v.toString())
            is Number -> sb.append(v.toDouble().let { if (it == Math.floor(it) && !it.isInfinite()) it.toLong().toString() else it.toString() })
            is Map<*, *> -> {
                sb.append('{')
                v.entries.forEachIndexed { i, (k, x) -> if (i > 0) sb.append(','); str(k.toString(), sb); sb.append(':'); write(x, sb) }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                v.forEachIndexed { i, x -> if (i > 0) sb.append(','); write(x, sb) }
                sb.append(']')
            }
            else -> str(v.toString(), sb)
        }
    }

    private fun str(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
        }
        sb.append('"')
    }

    fun parse(s: String): Any? = Parser(s).run { val v = value(); ws(); if (i != s.length) err("fazla karakter"); v }

    private class Parser(val s: String) {
        var i = 0
        var depth = 0
        fun err(m: String): Nothing = throw IllegalArgumentException("Geçersiz JSON ($m, konum $i)")
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            if (i >= s.length) err("beklenmeyen son")
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> string()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }
        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) err("beklenmeyen değer"); i += w.length; return v }
        fun obj(): Map<String, Any?> {
            if (++depth > 64) err("çok derin")
            i++; val m = LinkedHashMap<String, Any?>(); ws()
            if (s.getOrNull(i) == '}') { i++; depth--; return m }
            while (true) {
                ws(); if (s.getOrNull(i) != '"') err("anahtar bekleniyor")
                val k = string(); ws(); if (s.getOrNull(i) != ':') err(": bekleniyor"); i++
                m[k] = value(); ws()
                when (s.getOrNull(i)) { ',' -> i++; '}' -> { i++; depth--; return m }; else -> err(", ya da } bekleniyor") }
            }
        }
        fun arr(): List<Any?> {
            if (++depth > 64) err("çok derin")
            i++; val l = ArrayList<Any?>(); ws()
            if (s.getOrNull(i) == ']') { i++; depth--; return l }
            while (true) {
                l += value(); ws()
                when (s.getOrNull(i)) { ',' -> i++; ']' -> { i++; depth--; return l }; else -> err(", ya da ] bekleniyor") }
            }
        }
        fun string(): String {
            i++; val sb = StringBuilder()
            while (true) {
                if (i >= s.length) err("bitmemiş metin")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        when (val e = s.getOrNull(i++) ?: err("kaçış")) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'u' -> { if (i + 4 > s.length) err("kaçış"); sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun num(): Number {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(st, i)
            if (t.isEmpty()) err("değer bekleniyor")
            return t.toLongOrNull() ?: t.toDoubleOrNull() ?: err("sayı")
        }
    }
}
