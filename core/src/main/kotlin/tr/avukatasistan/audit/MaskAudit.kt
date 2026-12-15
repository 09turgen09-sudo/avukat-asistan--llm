package tr.avukatasistan.audit

import tr.avukatasistan.mask.Turkish

/**
 * Maskeleme denetimi: maskeli metinde, önceden bilinen hassas değerlerden açıkta kalan var mı?
 *
 * Yalnızca UYDURMA test belgeleriyle kullanılır (testdata/sahte-belgeler). Beklenen değerler
 * `TUR<TAB>değer` satırlarından okunur; `KORU` türü maskelenMEMESİ gereken (anlam için açık kalması
 * gereken) ifadelerdir: mahkeme adı, tutar, kanun maddesi gibi.
 *
 * Kontrol kuralları:
 *  - Numara türleri (TCKN, IBAN, telefon, VKN, kart, diğer numara): yalnızca rakamlar karşılaştırılır
 *    (boşluk/nokta/parantez farkı sızıntıyı gizlemesin). Telefonda son 10 hane aranır.
 *  - Kişi adı parçaları: kelime başında geçiyorsa sızıntıdır (Türkçe ekler: "Yılmaz'ın", "YILMAZ'A").
 *  - Diğerleri: büyük/küçük harf ve boşluk duyarsız arama.
 *  - [fuzzy] açıksa (OCR'lı belgeler için) 5+ harfli ad parçalarında bir harf farkı da sızıntı sayılır.
 */
class MaskAudit(private val fuzzy: Boolean = false) {

    data class Expected(val type: String, val value: String)

    data class Item(val expected: Expected, val leaked: Boolean)

    data class Report(val items: List<Item>, val keep: List<Item>) {
        val sensitive get() = items.size
        val leaks get() = items.filter { it.leaked }
        val recall get() = if (items.isEmpty()) 1.0 else 1.0 - leaks.size.toDouble() / items.size
        /** Açık kalması gerekirken maskelenen ifadeler. */
        val overMasked get() = keep.filter { it.leaked }

        fun byType(): Map<String, Pair<Int, Int>> =
            items.groupBy { it.expected.type }.mapValues { (_, v) -> v.count { !it.leaked } to v.size }

        /** Gerçek değer göstermeden kısa özet (değerler ilk/son harfle kısaltılır). */
        fun summary(): String = buildString {
            append("hassas ${sensitive}, kaçan ${leaks.size}, yakalama %%%.1f".format(recall * 100))
            if (keep.isNotEmpty()) append("; korunması gereken ${keep.size}, gereksiz maskelenen ${overMasked.size}")
        }

        fun details(showValues: Boolean): String = buildString {
            byType().toSortedMap().forEach { (t, p) -> append("  %-12s %d/%d\n".format(t, p.first, p.second)) }
            leaks.forEach { append("  KAÇAN ${it.expected.type}: ${show(it.expected.value, showValues)}\n") }
            overMasked.forEach { append("  GEREKSİZ MASKE: ${it.expected.value}\n") }
        }

        private fun show(v: String, full: Boolean) = if (full) v else if (v.length <= 2) "**" else v.take(1) + "*".repeat(minOf(6, v.length - 2)) + v.last()
    }

    fun audit(maskedText: String, expected: List<Expected>): Report {
        val hay = norm(maskedText)
        val hayDigits = maskedText.replace(Regex("[\\s.()\\-/+]"), "")
        // Harf içeren numaralar (şasi no) ayraçsız hâliyle aranır.
        val words = if (fuzzy) Regex("\\p{L}+").findAll(hay).map { it.value }.toSet() else emptySet()
        val items = expected.filter { it.type != KORU }.map { e -> Item(e, leaked(e, hay, hayDigits, words)) }
        val keep = expected.filter { it.type == KORU }.map { e -> Item(e, !hay.contains(norm(e.value))) }
        return Report(items, keep)
    }

    private fun leaked(e: Expected, hay: String, hayDigits: String, words: Set<String>): Boolean {
        val v = e.value
        if (e.type in NUMERIC && v.substringAfter(':').none { it.isLetter() }) {
            var d = Turkish.digits(v)
            if (e.type == "TELEFON" && d.length > 10) d = d.takeLast(10)
            if (d.length >= 5) return hayDigits.contains(d)
        }
        val n = norm(v)
        if (e.type == "KISI" && !n.contains(' ')) {
            if (Regex("(?<![\\p{L}])" + Regex.escape(n)).containsMatchIn(hay)) return true
            return fuzzy && n.length >= 5 && words.any { w -> near(w, n) }
        }
        return hay.contains(n)
    }

    private fun norm(s: String) = Turkish.lower(s).replace(Regex("\\s+"), " ")

    /** Kelimenin başı (ekli hâller için üç farklı uzunlukta) hedefe en fazla bir harf uzak mı? */
    private fun near(w: String, n: String): Boolean =
        (n.length - 1..n.length + 1).any { len -> len <= w.length && lev1(w.take(len), n) }

    private fun lev1(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var diff = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++diff > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        return diff + (a.length - i) + (b.length - j) <= 1
    }

    companion object {
        const val KORU = "KORU"
        private val NUMERIC = setOf("TCKN", "IBAN", "TELEFON", "VKN", "KART", "NUMARA")

        fun parseExpected(tsv: String): List<Expected> = tsv.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { l -> l.split('\t', limit = 2).takeIf { it.size == 2 }?.let { Expected(it[0].trim(), it[1].trim()) } }
            .toList()
    }
}
