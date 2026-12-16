package tr.avukatasistan.seri

import tr.avukatasistan.mask.Checksums
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.Turkish

/**
 * Seri dava: aynı işleme karşı yalnızca davacıları farklı olan çok sayıda dava. Bir kez hazırlanmış (Claude'un
 * yazdığı) nihai cevap dilekçesi şablona çevrilir; her yeni dava dilekçesi önce örnek dilekçeyle kıyaslanır, sonra
 * yeni davacının bilgileri şablona konur. Dil modeli KULLANILMAZ: kıyaslama ve değiştirme kesin kurallarla yapılır.
 * Hiçbir şey cihazdan çıkmaz.
 */

/** Dava dilekçesinden çekilen ve cevap dilekçesinde değiştirilecek bilgiler. */
enum class Alan(val ad: String) {
    AD("Davacı adı soyadı"),
    TCKN("T.C. kimlik no"),
    ADRES("Davacı adresi"),
    VEKIL("Davacı vekili"),
    MAHKEME("Mahkeme"),
    ESAS("Esas no"),
}

object AlanCikarici {
    private val ETIKET = Regex("^\\s*([${Turkish.UPPER}a-zçğıöşü .'’]{2,40}?)\\s*[:：]\\s*(.*)$")

    private fun etiketTuru(etiket: String): String? {
        val e = Turkish.key(etiket).replace(".", "").replace(" ", "")
        return when {
            e.startsWith("davacıvekil") || e.startsWith("vekil") -> "VEKIL"
            e == "davacı" || e == "davacılar" || e == "müdahildavacı" -> "DAVACI"
            e.startsWith("davalı") -> "DAVALI"
            e.startsWith("adres") || e == "ikametgah" || e == "ikametgâh" -> "ADRES"
            e.startsWith("tckimlik") || e == "tckn" || e == "tcno" || e.startsWith("kimlikno") -> "TCKN"
            e.startsWith("konu") || e.startsWith("açıklama") || e.startsWith("dava değeri") || e.startsWith("davaedilenişlem")
                || e.startsWith("tebliğ") || e.startsWith("işlem") -> "DIGER"
            e.startsWith("esasno") || e.startsWith("dosyano") || e == "esas" -> "ESAS"
            else -> null
        }
    }

    private val MAKAM = Regex("(HAKİMLİĞİNE|HÂKİMLİĞİNE|BAŞKANLIĞINA|MAHKEMESİNE|BAŞKANLIĞI'NA|DAİRESİNE)\\s*$")
    private val ESAS_RE = Regex("((?:19|20)\\d{2})\\s*/\\s*(\\d{1,6})\\s*(?:E\\.|Esas|ESAS|E\\b)")

    fun cikar(metin: String): Map<Alan, String> {
        val satirlar = metin.replace("\r", "").lines()
        val out = LinkedHashMap<Alan, String>()

        // Mahkeme: ilk satırlardaki makam başlığı.
        satirlar.take(8).map { it.trim() }.firstOrNull { MAKAM.containsMatchIn(Turkish.lower(it).uppercase(Turkish.LOCALE)) }
            ?.let { out[Alan.MAHKEME] = it.replace(Regex("\\s+"), " ") }

        // Etiketli satırlar; davacı bloğu DAVACI satırından sonraki ilk VEKİL/DAVALI/DİĞER etiketine kadar sürer.
        var davaciBlok = false
        var sonEtiket: String? = null
        val adres = StringBuilder()
        for (ham in satirlar) {
            val m = ETIKET.matchEntire(ham)
            val tur = m?.let { etiketTuru(it.groupValues[1]) }
            if (tur != null) {
                val deger = m.groupValues[2].trim()
                sonEtiket = tur
                when (tur) {
                    "DAVACI" -> if (Alan.AD !in out) { out[Alan.AD] = ad(deger); davaciBlok = true; tckn(deger)?.let { out.putIfAbsent(Alan.TCKN, it) } }
                    "TCKN" -> if (davaciBlok) tckn(deger)?.let { out.putIfAbsent(Alan.TCKN, it) }
                    "ADRES" -> if (davaciBlok && adres.isEmpty()) adres.append(deger)
                    "VEKIL" -> { if (davaciBlok || Alan.VEKIL !in out) out.putIfAbsent(Alan.VEKIL, deger.substringBefore("(").substringBefore(",").trim()); davaciBlok = false }
                    "DAVALI", "DIGER" -> davaciBlok = false
                    "ESAS" -> ESAS_RE.find("$deger E.")?.let { out.putIfAbsent(Alan.ESAS, "${it.groupValues[1]}/${it.groupValues[2]}") }
                }
            } else if (davaciBlok && sonEtiket == "ADRES" && ham.isNotBlank() && adres.isNotEmpty() && !ham.contains(':')) {
                // Adresin ikinci satırı.
                adres.append(' ').append(ham.trim())
            } else if (davaciBlok && ham.isNotBlank()) {
                tckn(ham)?.let { out.putIfAbsent(Alan.TCKN, it) }
            }
        }
        if (adres.isNotBlank()) out[Alan.ADRES] = adres.toString().replace(Regex("\\s+"), " ").trim().trimEnd(',', '.')
        if (Alan.ESAS !in out) ESAS_RE.find(satirlar.take(12).joinToString("\n"))?.let { out[Alan.ESAS] = "${it.groupValues[1]}/${it.groupValues[2]}" }
        return out.filterValues { it.isNotBlank() }
    }

    /** "Ali VELİ (T.C. Kimlik No: …), 1984 doğumlu" → "Ali VELİ". */
    private fun ad(deger: String): String = deger
        .split('(', ',', ';').first()
        .replace(Regex("(?i)\\s+(T\\.?\\s*C\\.?|TCKN|TC Kimlik).*$"), "")
        .replace(Regex("\\d.*$"), "")
        .replace(Regex("\\s+"), " ").trim().trimEnd('-', '–', ':')

    private fun tckn(s: String): String? =
        Regex("(?<!\\d)\\d{11}(?!\\d)").findAll(s).map { it.value }.firstOrNull { Checksums.isValidTckn(it) }
}

/** İki dava dilekçesinin kıyas sonucu. */
data class Kiyas(
    val durum: Durum,
    /** 0..1: kişisel bilgiler etiketlendikten sonra metinlerin örtüşme oranı. */
    val benzerlik: Double,
    val farklar: List<Fark>,
) {
    enum class Durum(val ad: String) { AYNI("Aynı"), KUCUK_FARK("Küçük fark"), FARKLI("Farklı") }
}

/** Örnekte olup yenide olmayan ([ornek]) ve yenide olup örnekte olmayan ([yeni]) cümleler. */
data class Fark(val ornek: List<String>, val yeni: List<String>)

object Kiyaslayici {
    /** Bu oranın altındaki benzerlik "farklı dava" sayılır. */
    const val KUCUK_FARK_ESIGI = 0.90

    fun kiyasla(ornekMetin: String, ornekAlanlar: Map<Alan, String>, yeniMetin: String, yeniAlanlar: Map<Alan, String>): Kiyas {
        val a = cumleler(normallestir(ornekMetin, ornekAlanlar))
        val b = cumleler(normallestir(yeniMetin, yeniAlanlar))
        val farklar = fark(a, b)
        val ortak = lcs(a.map { it.second }, b.map { it.second }).sumOf { (i, _) -> a[i].second.length }
        val toplam = a.sumOf { it.second.length } + b.sumOf { it.second.length }
        val benzerlik = if (toplam == 0) 1.0 else 2.0 * ortak / toplam
        val durum = when {
            farklar.isEmpty() -> Kiyas.Durum.AYNI
            benzerlik >= KUCUK_FARK_ESIGI -> Kiyas.Durum.KUCUK_FARK
            else -> Kiyas.Durum.FARKLI
        }
        return Kiyas(durum, benzerlik, farklar)
    }

    /**
     * Kişisel bilgiler etiketlenir: bilinen alanlar ({AD}, {TCKN}…), geri kalan kişisel veriler türüyle ([KISI]).
     * Böylece yalnızca davacısı farklı iki dilekçe aynı metne dönüşür. Tek başına tarih satırı (dilekçe tarihi) da etiketlenir.
     */
    internal fun normallestir(metin: String, alanlar: Map<Alan, String>): String {
        var t = metin.replace("\r", "")
        // Uzun değerler önce (adres adı içerebilir).
        alanlar.entries.sortedByDescending { it.value.length }.forEach { (alan, deger) ->
            t = SablonMotoru.bul(t, deger).reversed().fold(StringBuilder(t)) { sb, r -> sb.replace(r.first, r.last + 1, "{${alan.name}}") }.toString()
        }
        t = MaskingEngine().mask(t).maskedText.replace(Regex("\\[([A-Z_]+?)_\\d+]"), "[$1]")
        t = t.replace(Regex("(?m)^\\s*(Tarih\\s*:?\\s*)?\\d{1,2}[./]\\d{1,2}[./]\\d{4}\\s*$"), "{TARIH}")
        return t
    }

    /** Satır kırılmalarından bağımsız karşılaştırma için cümlelere böler: (özgün cümle, karşılaştırma anahtarı). */
    internal fun cumleler(metin: String): List<Pair<String, String>> =
        metin.replace(Regex("\\s+"), " ").trim()
            .split(Regex("(?<=[.!?;:])\\s+(?=[\\p{Lu}0-9{\\[\"“(])"))
            .map { it.trim() }.filter { it.isNotEmpty() }
            .map { it to Turkish.lower(it).replace(Regex("[^\\p{L}\\p{N}{}\\[\\]_ ]"), "").replace(Regex("\\s+"), " ").trim() }
            .filter { it.second.isNotEmpty() }

    private fun fark(a: List<Pair<String, String>>, b: List<Pair<String, String>>): List<Fark> {
        val eslesen = lcs(a.map { it.second }, b.map { it.second })
        val out = mutableListOf<Fark>()
        var i = 0; var j = 0
        for ((ei, ej) in eslesen + (a.size to b.size)) {
            val sol = a.subList(i, ei).map { it.first }
            val sag = b.subList(j, ej).map { it.first }
            if (sol.isNotEmpty() || sag.isNotEmpty()) out += Fark(sol, sag)
            i = ei + 1; j = ej + 1
        }
        return out
    }

    /** En uzun ortak alt dizi: eşleşen (i, j) çiftleri. */
    private fun lcs(a: List<String>, b: List<String>): List<Pair<Int, Int>> {
        val n = a.size; val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val out = mutableListOf<Pair<Int, Int>>()
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { out += i to j; i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        return out
    }
}

/**
 * Cevap dilekçesini şablona çevirir ve doldurur. Şablonda yer tutucu "⟦AD⟧" (olduğu gibi) ya da "⟦AD:B⟧"
 * (BÜYÜK HARFLE yazılmış geçiş) biçimindedir; bu karakterler dilekçe metninde geçmez.
 */
object SablonMotoru {
    data class Sablon(val metin: String, val bulunan: Map<Alan, Int>)

    /** [deger]'in metindeki geçişleri: büyük/küçük harf ve boşluk/satır sonu farkı gözetilmez (Türkçe kurallarıyla). */
    fun bul(metin: String, deger: String): List<IntRange> {
        val kelimeler = deger.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (kelimeler.isEmpty() || deger.trim().length < 3) return emptyList()
        val desen = Regex(kelimeler.joinToString("\\s+") { Regex.escape(Turkish.lower(it)) })
        val kucuk = Turkish.lower(metin)
        if (kucuk.length != metin.length) return emptyList() // Türkçe küçük harf uzunluğu değiştirmez; değiştiyse eşleme güvensiz
        return desen.findAll(kucuk).map { it.range }.toList()
    }

    fun olustur(cevap: String, ornekAlanlar: Map<Alan, String>): Sablon {
        val bulunan = LinkedHashMap<Alan, Int>()
        var t = cevap
        ornekAlanlar.entries.sortedByDescending { it.value.length }.forEach { (alan, deger) ->
            val yerler = bul(t, deger)
            bulunan[alan] = yerler.size
            val sb = StringBuilder(t)
            yerler.reversed().forEach { r ->
                val ozgun = t.substring(r.first, r.last + 1)
                val buyuk = ozgun == ozgun.uppercase(Turkish.LOCALE) && ozgun != Turkish.lower(ozgun)
                sb.replace(r.first, r.last + 1, if (buyuk) "⟦${alan.name}:B⟧" else "⟦${alan.name}⟧")
            }
            t = sb.toString()
        }
        return Sablon(t, bulunan)
    }

    private val YER = Regex("⟦([A-Z]+)(:B)?⟧")

    /** Şablonda kullanılan alanlar. */
    fun alanlar(sablon: String): Set<Alan> = YER.findAll(sablon).mapNotNull { m -> Alan.entries.firstOrNull { it.name == m.groupValues[1] } }.toSet()

    data class Doldurma(val metin: String, val eksik: List<Alan>, val eskiKalanlar: List<String>)

    /**
     * Şablonu yeni davacının bilgileriyle doldurur. [ornekAlanlar] verilirse, örnek davacının bilgilerinden metinde
     * kalan olup olmadığı denetlenir (ör. yalnızca soyadıyla geçen yerler): kalanlar [Doldurma.eskiKalanlar]'da döner.
     */
    fun doldur(sablon: String, yeni: Map<Alan, String>, ornekAlanlar: Map<Alan, String> = emptyMap()): Doldurma {
        val eksik = alanlar(sablon).filter { yeni[it].isNullOrBlank() }
        val metin = YER.replace(sablon) { m ->
            val alan = Alan.entries.first { it.name == m.groupValues[1] }
            val deger = yeni[alan]?.trim().orEmpty()
            when {
                deger.isEmpty() -> m.value
                m.groupValues[2] == ":B" -> deger.uppercase(Turkish.LOCALE)
                else -> deger
            }
        }
        val yeniDegerler = yeni.values.joinToString(" ") { Turkish.lower(it) }
        val kalanlar = ornekAlanlar.flatMap { (alan, deger) ->
            val parcalar = if (alan == Alan.AD) deger.split(Regex("\\s+")).filter { it.length >= 3 } else listOf(deger)
            parcalar.filter { p -> bul(metin, p).isNotEmpty() && Turkish.lower(p) !in yeniDegerler }
        }.distinct()
        return Doldurma(metin, eksik, kalanlar)
    }
}
