package tr.avukatasistan.workflow

import tr.avukatasistan.net.IctihatKaynagi

/**
 * Kaynaklı cevabı okunur hâle getirir (telefonda, ağsız).
 *
 * 12 soruluk telefon testinde (2026-12-17) küçük model aynı cümleleri "Sonuç", "Şartlar ve süreler" ve "Dayanak"
 * bölümlerinde iki üç kez yazdı, bazen bölümü boş bıraktı ve Dayanak satırlarını açıklamalarla şişirdi. Burada:
 *  - modelin yazdığı Dayanak bölümü atılır, yerine cevapta gerçekten anılan kaynakların künyeleri listelenir;
 *  - aynı cümle (atıf parantezleri dışında) ikinci kez geçerse atılır;
 *  - içi boş kalan bölüm başlıkları silinir.
 */
object CevapDuzeni {
    private val BASLIK = Regex("^\\s*[*#]*\\s*(Sonuç|Şartlar ve süreler|Dayanak(?:lar)?)\\s*[*]*\\s*:?\\s*[*]*\\s*(.*)$", RegexOption.IGNORE_CASE)

    fun duzenle(metin: String, kaynaklar: List<IctihatKaynagi>): String {
        if (kaynaklar.isEmpty() || metin.isBlank()) return metin
        // 1) Bölümlere ayır; Dayanak bölümleri atılır.
        data class Bolum(val baslik: String?, val satirlar: MutableList<String>)
        val bolumler = mutableListOf(Bolum(null, mutableListOf()))
        for (satir in metin.lines()) {
            val m = BASLIK.find(satir)
            if (m != null) {
                val ad = m.groupValues[1].replaceFirstChar { it.uppercase() }
                bolumler += Bolum(if (ad.startsWith("Dayanak", true)) "Dayanak" else normalBaslik(ad), mutableListOf())
                m.groupValues[2].takeIf { it.isNotBlank() }?.let { bolumler.last().satirlar += it }
            } else bolumler.last().satirlar += satir
        }
        // 2) Cümle tekrarlarını at (tüm cevap boyunca).
        val gorulen = HashSet<String>()
        val cikti = StringBuilder()
        for (b in bolumler) {
            if (b.baslik == "Dayanak") continue
            val tutulan = b.satirlar.map { satir ->
                val cumleler = cumlelereBol(satir)
                cumleler.filter { c ->
                    val k = anahtar(c)
                    k.length < 25 || gorulen.add(k)
                }.joinToString(" ").trimEnd()
            }
            val dolu = tutulan.any { it.isNotBlank() && !it.trim().matches(Regex("[*\\-•]+")) }
            if (!dolu) continue
            if (cikti.isNotEmpty()) cikti.append("\n\n")
            b.baslik?.let { cikti.append(it).append(":\n") }
            cikti.append(tutulan.filterNot { it.trim().matches(Regex("[*\\-•]+")) }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim())
        }
        // 3) Dayanak: cevapta anılan kaynaklar (hiçbiri anılmadıysa hepsi).
        val govde = cikti.toString()
        val anilan = kaynaklar.filter { anildi(it, govde) }.ifEmpty { kaynaklar }
        return (govde + "\n\nDayanak:\n" + anilan.joinToString("\n") { "• " + it.kunye }).trim()
    }

    private fun normalBaslik(ad: String) = when {
        ad.startsWith("Sonuç", true) -> "Sonuç"
        else -> "Şartlar ve süreler"
    }

    /** Atıf parantezleri dışındaki metin; harf ve rakamlar, küçük harf. */
    internal fun anahtar(c: String): String {
        var derinlik = 0
        val sb = StringBuilder()
        for (ch in c) {
            when {
                ch == '(' -> derinlik++
                ch == ')' -> if (derinlik > 0) derinlik--
                derinlik == 0 && ch.isLetterOrDigit() -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().take(90)
    }

    /**
     * Cümle sonu: parantez dışında, rakamdan sonra gelmeyen nokta ("md. 24", "E. 2026", "9. Hukuk" bölünmez),
     * ardından boşluk ve büyük harf ya da madde işareti.
     */
    internal fun cumlelereBol(s: String): List<String> {
        val out = mutableListOf<String>()
        var derinlik = 0
        var bas = 0
        for (i in s.indices) {
            val ch = s[i]
            if (ch == '(') derinlik++ else if (ch == ')' && derinlik > 0) derinlik--
            if ((ch == '.' || ch == '?' || ch == '!') && derinlik == 0 && i + 2 < s.length && s[i + 1] == ' ') {
                val onceki = if (i > 0) s[i - 1] else ' '
                val sonraki = s[i + 2]
                val kisaltma = Regex("(?:^|\\s)(md|m|E|K|T|vd|bkz|No|s|S)$").containsMatchIn(s.substring(maxOf(0, i - 4), i))
                if (!onceki.isDigit() && !kisaltma && (sonraki.isUpperCase() || sonraki == '*' || sonraki == '•')) {
                    out += s.substring(bas, i + 1).trim(); bas = i + 2
                }
            }
        }
        if (bas < s.length) out += s.substring(bas).trim()
        return out.filter { it.isNotEmpty() }
    }

    private fun anildi(k: IctihatKaynagi, govde: String): Boolean {
        if (govde.contains(k.kunye)) return true
        return when (k.tur) {
            IctihatKaynagi.Tur.NOT -> govde.contains("Uygulama notu", true) || govde.contains("UYGULAMA NOTU")
            IctihatKaynagi.Tur.MEVZUAT -> {
                val m = Regex("^(\\d+) sayılı .* madde (.+)$").find(k.kunye) ?: return false
                val (kn, mn) = m.destructured
                val esas = mn.substringBefore('/').trim()
                govde.contains("$kn sayılı") && Regex("(madde|md\\.|m\\.)\\s*${Regex.escape(esas)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(govde)
            }
            IctihatKaynagi.Tur.KARAR -> {
                val esas = Regex("E\\. (\\d{4}/\\d+)").find(k.kunye)?.groupValues?.get(1) ?: return false
                govde.contains(esas)
            }
        }
    }
}
