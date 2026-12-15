package tr.avukatasistan.mask

import tr.avukatasistan.mask.Turkish.UPPER

/**
 * Adres dedektörü.
 *  - Etiketli: "Adres: ...", "İkametgah: ...", "Tebligat adresi: ..." → satırın geri kalanı (+ devam satırları).
 *  - Etiketsiz: aynı satırda birbirine yakın adres parçaları (Mahallesi, Cad., Sok., No:, Daire:, İlçe/İL)
 *    tek bir adres olarak birleştirilir. En az bir "güçlü" parça (mahalle/cadde/sokak/bulvar/site/apartman/köy) gerekir.
 */
class AddressDetector : Detector {
    private val labeled = Regex(
        "(?iu)(?<![\\p{L}])(?:adres(?:i)?|ikamet(?:gah|gâh)?(?:\\s+adresi)?|yerleşim\\s+yeri(?:\\s+adresi)?|tebligat\\s+adresi|iş\\s+adresi|ev\\s+adresi|açık\\s+adres)\\s*[:：]\\s*([^\\n]+)",
    )

    // Sayıyla başlayan kelime yalnızca nokta/tire ile bitmiyorsa: "4." gibi paragraf numaraları adrese katılmaz.
    private val word = "(?:[${UPPER}][\\p{L}0-9.'-]*|\\d+(?![\\d.)-])[\\p{L}0-9'-]*)"
    private val strongSuffix =
        "(?:Mahallesi|MAHALLESİ|Mahalle|Mah\\.|MAH\\.|Mh\\.|MH\\.|Caddesi|CADDESİ|Cadde|CADDE|Cad\\.|CAD\\.|Cd\\.|CD\\.|Sokağı|SOKAĞI|Sokak|SOKAK|Sok\\.|SOK\\.|Sk\\.|SK\\.|" +
            "Bulvarı|BULVARI|Blv\\.|BLV\\.|Bulv\\.|Apartmanı|APARTMANI|Apt\\.|APT\\.|Sitesi|SİTESİ|Köyü|KÖYÜ|Mevkii|MEVKİİ|Plaza|PLAZA|Blok|BLOK|Bl\\.)"
    // Kelimeler arasında yalnızca aynı satırdaki boşluk: başka satırdaki numaralar (baro sicil no vb.) adrese karışmaz.
    private val strong = Regex("(?:$word[ \\t]+){0,4}$strongSuffix(?![\\p{L}])")
    private val weakParts = listOf(
        Regex("(?iu)(?<![\\p{L}])(?:kapı\\s+)?no\\s*[:.]?\\s*\\d+[a-zA-Z]?(?:\\s*/\\s*\\d+[a-zA-Z]?)?"),
        Regex("(?iu)(?<![\\p{L}])(?:kat|k)\\s*[:.]\\s*-?\\d+"),
        Regex("(?iu)(?<![\\p{L}])(?:daire|d)\\s*[:.]\\s*\\d+"),
        Regex("[$UPPER][\\p{L}]+\\s*[/-]\\s*[$UPPER][\\p{L}]+"),          // Kadıköy/İSTANBUL
        Regex("(?<![\\d])\\d{5}(?![\\d])"),                                // posta kodu
        Regex("(?<![\\d])\\d+[./]?\\s*(?:Sokak|Sok\\.|Sk\\.|Cadde|Cad\\.)"),// 1453. Sokak
    )

    override fun detect(text: String): List<Detection> {
        val out = mutableListOf<Detection>()

        for (m in labeled.findAll(text)) {
            val g = m.groups[1] ?: continue
            var end = g.range.last + 1
            // Devam satırları: sonraki satır adres parçası içeriyor ve etiket değilse ekle.
            while (true) {
                if (end >= text.length || text[end] != '\n') break
                val nextEnd = text.indexOf('\n', end + 1).let { if (it < 0) text.length else it }
                val next = text.substring(end + 1, nextEnd)
                val looksLikeAddress = next.isNotBlank() && !next.contains(':') &&
                    (strong.containsMatchIn(next) || weakParts[3].containsMatchIn(next)) && next.length < 120
                if (!looksLikeAddress) break
                end = nextEnd
            }
            val raw = text.substring(g.range.first, end)
            val s = g.range.first + (raw.length - raw.trimStart().length)
            val e = g.range.first + raw.trimEnd().length
            if (e > s) out += Detection(s, e, EntityType.ADRES, text.substring(s, e), "adres-etiket", Priority.ADRES)
        }

        // Etiketsiz adresler: parçaları topla, yakın olanları birleştir.
        data class Part(val start: Int, val end: Int, val strong: Boolean)
        val parts = mutableListOf<Part>()
        strong.findAll(text).forEach { parts += Part(it.range.first, it.range.last + 1, true) }
        weakParts.forEach { re -> re.findAll(text).forEach { parts += Part(it.range.first, it.range.last + 1, false) } }
        parts.sortBy { it.start }

        var i = 0
        while (i < parts.size) {
            var s = parts[i].start
            var e = parts[i].end
            var hasStrong = parts[i].strong
            var j = i + 1
            while (j < parts.size) {
                val p = parts[j]
                val gapStart = minOf(e, p.start)
                val gap = if (p.start > e) text.substring(gapStart, p.start) else ""
                if (p.start <= e || (gap.length <= 25 && '\n' !in gap && !Regex("[.!?]\\s+[$UPPER]").containsMatchIn(gap))) {
                    e = maxOf(e, p.end)
                    s = minOf(s, p.start)
                    hasStrong = hasStrong || p.strong
                    j++
                } else break
            }
            if (hasStrong) {
                // Sondaki virgül/nokta boşluklarını at.
                while (e > s && text[e - 1] in " ,;") e--
                out += Detection(s, e, EntityType.ADRES, text.substring(s, e), "adres", Priority.ADRES)
            }
            i = j
        }
        return out
    }
}
