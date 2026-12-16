package tr.avukatasistan.yazim

import tr.avukatasistan.mask.Turkish

/**
 * Dilekçe ve diğer evrakta yazım hatası ve tapaj (daktilo hatası) denetimi. Tamamen telefonda, dil modeli olmadan:
 * sözlük denetimi (Zemberek, [ZemberekSozluk]) + kesin kurallar (yinelenen kelime, boşluk, noktalama, parantez/tırnak,
 * cümle başı büyük harf). Hiçbir düzeltme kendiliğinden uygulanmaz: avukat listeden seçer.
 */
data class YazimBulgusu(
    val tur: Tur,
    /** Metindeki konum (özgün metin üzerinde). */
    val baslangic: Int,
    val bitis: Int,
    val metin: String,
    /** Önerilen yazım; null ise yalnızca uyarı (kendiliğinden düzeltilemez). */
    val oneri: String?,
    val aciklama: String,
) {
    enum class Tur(val ad: String) {
        YAZIM("Yazım hatası"), TEKRAR("Yinelenen kelime"), BOSLUK("Boşluk"), NOKTALAMA("Noktalama"),
        PARANTEZ("Parantez / tırnak"), BUYUK_HARF("Büyük harf"),
    }
}

/** Sözlük arayüzü (testte sahte sözlük verilebilir). */
interface Sozluk {
    fun dogru(kelime: String): Boolean
    fun oneriler(kelime: String): List<String>
}

object YazimDenetimi {
    private val KELIME = Regex("[\\p{L}]+(?:['’][\\p{L}]+)?")
    private val TR = Turkish.LOCALE

    /** Sözlükte olmasa da hata sayılmayacak, hukuk metinlerinde sık kısaltma ve terimler. */
    val HUKUK_KELIMELERI = setOf(
        "hmk", "hukmk", "humk", "iik", "cmk", "cmuk", "tck", "tmk", "tbk", "ttk", "iyuk", "aym", "aihm", "aihs", "bam", "bim",
        "hgk", "cgk", "ibk", "iddk", "vddk", "kvkk", "sgk", "uyap", "tckn", "vkn", "iban", "mersis", "aaüt", "yd", "yürütmenin",
        "esas", "karar", "fıkra", "bent", "mükerrer", "muris", "muvazaa", "ecrimisil", "temerrüt", "tahliye", "ihtarname",
        "istinaf", "temyiz", "duruşmalı", "duruşmasız", "bilirkişi", "arabuluculuk", "arabulucu", "kesinleşme", "tefhim",
        "tebliğ", "tebellüğ", "müvekkil", "müvekkile", "müvekkilin", "müvekkilimiz", "müvekkilimizin", "vekaletname", "vekâletname",
        "mütalaa", "içtihat", "içtihadı", "emsal", "davalı", "davacı", "dahili", "feragat", "kabul", "ıslah", "replik", "düplik",
        "md", "m", "vb", "vs", "bkz", "s", "sy", "no", "av", "dr", "prof", "doç", "e", "k", "t", "tc", "a", "ş", "ltd", "şti",
    )

    /** Yinelenmesi doğal olan (ikilemeler) kelimeler. */
    private val IKILEMELER = setOf(
        "ayrı", "tek", "teker", "zaman", "kat", "ara", "yavaş", "sık", "bölük", "parça", "sıra", "yer", "kısım", "ikişer",
        "birer", "gün", "ay", "yıl", "kalem", "madde", "dosya", "konu", "taraf", "adım", "çeşit", "türlü", "renk", "sayfa",
    )

    /** Nokta ile biten ve ardından küçük harf gelebilen kısaltmalar. */
    private val KISALTMALAR = setOf(
        "md", "m", "vb", "vs", "bkz", "s", "sy", "no", "av", "dr", "prof", "doç", "e", "k", "t", "fık", "f", "b", "örn", "ör",
        "yy", "hz", "sn", "say", "tic", "san", "ltd", "şti", "a.ş", "cad", "sok", "mah", "apt", "kat", "d",
    )

    fun denetle(metin: String, sozluk: Sozluk?, ozelKelimeler: Set<String> = emptySet()): List<YazimBulgusu> {
        val ozel = (ozelKelimeler.flatMap { it.split(Regex("\\s+")) } + HUKUK_KELIMELERI).map { Turkish.lower(it).trim('.', ',') }.toSet()
        val out = mutableListOf<YazimBulgusu>()
        if (sozluk != null) out += sozlukDenetimi(metin, sozluk, ozel)
        out += tekrarlar(metin)
        out += bosluklar(metin)
        out += noktalama(metin)
        out += parantezler(metin)
        out += buyukHarf(metin)
        // Aynı yere düşen bulgulardan ilki kalır (ör. hem yazım hem büyük harf).
        val secili = mutableListOf<YazimBulgusu>()
        for (b in out.sortedWith(compareBy({ it.baslangic }, { it.tur.ordinal }))) {
            if (secili.none { it.oneri != null && b.oneri != null && b.baslangic < it.bitis && it.baslangic < b.bitis }) secili += b
        }
        return secili
    }

    /** E-posta ve web adresleri ("…@gmail.com", "www.….gov.tr") kelime denetimine girmez. */
    private val ADRES = Regex("\\S*@[\\w.]+\\S*|https?://\\S+|www\\.\\S+|\\b[\\w.-]+\\.(?:com|net|org|gov|edu|av|bel|k12)(?:\\.tr)?\\b")

    private fun sapkasiz(s: String) = s.replace('â', 'a').replace('î', 'i').replace('û', 'u').replace('Â', 'A').replace('Î', 'İ').replace('Û', 'U')

    private fun sozlukDenetimi(metin: String, sozluk: Sozluk, ozel: Set<String>): List<YazimBulgusu> {
        val out = mutableListOf<YazimBulgusu>()
        val adresler = ADRES.findAll(metin).map { it.range }.toList()
        // Metinde bir yerde cümle içinde büyük harfle (ya da tamamı büyük) geçen kelime özel isimdir: her yerde atlanır
        // (ör. başlıkta "TAMERKAN", cümle başında "Tamerkan").
        val ozelIsimler = KELIME.findAll(metin).filter { m ->
            val k = m.value
            k.first().isUpperCase() && (k == k.uppercase(TR) || !cumleBasi(metin, m.range.first))
        }.map { Turkish.lower(it.value.split('\'', '’').first()) }.toSet()
        for (m in KELIME.findAll(metin)) {
            val k = m.value
            val kok = k.split('\'', '’').first()
            val kucuk = Turkish.lower(kok)
            if (k.length < 2 || kucuk in ozel || Turkish.lower(k) in ozel) continue
            if (adresler.any { m.range.first in it }) continue
            // "60'dir", "HMK'nın" gibi kesme işaretinden sonra gelen ek.
            if (m.range.first > 0 && metin[m.range.first - 1] in "'’") continue
            if (kucuk in ozelIsimler && !sozluk.dogru(k)) continue
            if (sapkasiz(k) != k && (sozluk.dogru(sapkasiz(k)) || sozluk.dogru(sapkasiz(kok)))) continue
            // Tamamı büyük harf kısa kelimeler kısaltmadır; büyük harfle başlayan cümle içi kelimeler özel isimdir:
            // sözlükte yoksa hata sayılmaz (isimleri "düzeltmek" en kötü hata olurdu).
            val buyukBaslar = k.first().isUpperCase()
            val tumuBuyuk = k == k.uppercase(TR)
            if (tumuBuyuk && k.length <= 5) continue
            if (sozluk.dogru(k) || (k != kok && sozluk.dogru(kok))) continue
            if (buyukBaslar && !cumleBasi(metin, m.range.first)) continue
            if (tumuBuyuk) continue
            val oneri = sozluk.oneriler(k).firstOrNull()?.let { uyarla(it, k) }?.takeIf { it != k }
            out += YazimBulgusu(YazimBulgusu.Tur.YAZIM, m.range.first, m.range.last + 1, k, oneri,
                if (oneri == null) "Sözlükte yok; kontrol edin" else "Sözlükte yok")
        }
        return out
    }

    /** Önerinin harf büyüklüğünü özgün kelimeye uydurur. */
    private fun uyarla(oneri: String, ozgun: String): String = when {
        ozgun == ozgun.uppercase(TR) -> oneri.uppercase(TR)
        ozgun.first().isUpperCase() -> oneri.replaceFirstChar { it.titlecase(TR) }
        else -> oneri
    }

    private fun cumleBasi(metin: String, i: Int): Boolean {
        var j = i - 1
        while (j >= 0 && metin[j].isWhitespace() && metin[j] != '\n') j--
        if (j < 0 || metin[j] == '\n') return true
        if (metin[j] !in ".!?:") return false
        // "Av. Ali" gibi kısaltmadan sonra cümle başı sayılmaz.
        val once = Regex("[\\p{L}.]+$").find(metin.substring(maxOf(0, j - 8), j))?.value.orEmpty()
        return Turkish.lower(once).trimEnd('.') !in KISALTMALAR
    }

    private val TEKRAR = Regex("(?<![\\p{L}])([\\p{L}]+)([ \\t]+)\\1(?![\\p{L}])", RegexOption.IGNORE_CASE)

    private fun tekrarlar(metin: String): List<YazimBulgusu> = TEKRAR.findAll(metin).mapNotNull { m ->
        val k = Turkish.lower(m.groupValues[1])
        if (k in IKILEMELER || k.all { it.isDigit() }) return@mapNotNull null
        YazimBulgusu(YazimBulgusu.Tur.TEKRAR, m.range.first, m.range.last + 1, m.value, m.groupValues[1], "\"${m.groupValues[1]}\" iki kez yazılmış")
    }.toList()

    private fun bosluklar(metin: String): List<YazimBulgusu> {
        val out = mutableListOf<YazimBulgusu>()
        // Kelimeler arası çift boşluk. Başlık hizalaması ("DAVACI       :") ve satır başı girintisi bilerek bırakılır.
        Regex("(?<=[\\p{L}\\p{N},.;)])[ ]{2,}(?=[\\p{L}\\p{N}(])").findAll(metin).forEach { m ->
            val satirSonu = metin.indexOf('\n', m.range.last).let { if (it < 0) metin.length else it }
            val satirdaIkiNokta = metin.substring(m.range.last, satirSonu).trimStart().startsWith(":")
            if (!satirdaIkiNokta) out += YazimBulgusu(YazimBulgusu.Tur.BOSLUK, m.range.first, m.range.last + 1, m.value, " ", "Fazla boşluk")
        }
        return out
    }

    private fun noktalama(metin: String): List<YazimBulgusu> {
        val out = mutableListOf<YazimBulgusu>()
        // Noktalamadan önce boşluk: "davalı ," → "davalı,"
        Regex("(?<=[\\p{L}\\p{N})])[ \\t]+([,;!?])(?![,;!?])").findAll(metin).forEach { m ->
            out += YazimBulgusu(YazimBulgusu.Tur.NOKTALAMA, m.range.first, m.range.last + 1, m.value, m.groupValues[1], "Noktalamadan önce boşluk olmaz")
        }
        // Virgül / noktalı virgülden sonra boşluk yok: "davalı,şirket" (sayılardaki "1,5" hariç).
        Regex("([,;])(?=\\p{L})").findAll(metin).forEach { m ->
            out += YazimBulgusu(YazimBulgusu.Tur.NOKTALAMA, m.range.first, m.range.last + 1, m.value, m.value + " ", "Noktalamadan sonra boşluk olmalı")
        }
        // Noktadan sonra boşluksuz yeni cümle: "edilmiştir.Davalı" (T.C., A.Ş. gibi kısaltmalar hariç).
        Regex("(?<=[\\p{Ll}]{2})\\.(?=[\\p{Lu}][\\p{Ll}]{2})").findAll(metin).forEach { m ->
            out += YazimBulgusu(YazimBulgusu.Tur.NOKTALAMA, m.range.first, m.range.last + 1, ".", ". ", "Noktadan sonra boşluk olmalı")
        }
        // Yinelenen noktalama: ",," "..". (Üç nokta "..." dokunulmaz.)
        Regex("(?<![.])([,;])\\1+|(?<![.])\\.\\.(?![.])").findAll(metin).forEach { m ->
            out += YazimBulgusu(YazimBulgusu.Tur.NOKTALAMA, m.range.first, m.range.last + 1, m.value, m.value.first().toString(), "Noktalama iki kez yazılmış")
        }
        return out
    }

    /** Paragraf içinde kapanmamış parantez ya da tırnak (yalnızca uyarı). */
    private fun parantezler(metin: String): List<YazimBulgusu> {
        val out = mutableListOf<YazimBulgusu>()
        var bas = 0
        for (p in metin.split(Regex("\n\\s*\n"))) {
            val acik = p.count { it == '(' }; val kapali = p.count { it == ')' }
            val duz = p.count { it == '"' }; val ac = p.count { it == '“' }; val kap = p.count { it == '”' }
            val sorun = when {
                acik != kapali -> "Açılan ($acik) ve kapanan ($kapali) parantez sayısı farklı"
                duz % 2 != 0 -> "Tırnak işareti kapanmamış"
                ac != kap -> "Açılan ve kapanan tırnak sayısı farklı"
                else -> null
            }
            if (sorun != null) {
                val ozet = p.trim().take(60).replace(Regex("\\s+"), " ") + if (p.trim().length > 60) "…" else ""
                out += YazimBulgusu(YazimBulgusu.Tur.PARANTEZ, bas, bas + p.length, ozet, null, sorun)
            }
            bas += p.length + (metin.substring(bas + p.length).let { r -> Regex("^\n\\s*\n").find(r)?.value?.length ?: 0 })
        }
        return out
    }

    /** Cümle başında küçük harf: "…edilmiştir. davalı" → "Davalı" (kısaltmalardan sonra değil). */
    private fun buyukHarf(metin: String): List<YazimBulgusu> = Regex("(?<=[.!?])[ ]+([a-zçğıöşü][\\p{L}]*)").findAll(metin).mapNotNull { m ->
        val noktaYeri = m.range.first - 1
        val once = Regex("[\\p{L}.]+$").find(metin.substring(maxOf(0, noktaYeri - 8), noktaYeri))?.value.orEmpty()
        // Satır başındaki madde numarası ("2. davacı") cümle başı sayılır.
        val satirBasi = metin.lastIndexOf('\n', noktaYeri).let { it + 1 }
        val maddeNo = Regex("^\\s*\\d{1,3}$").matches(metin.substring(satirBasi, noktaYeri))
        // "T.C. kimlik", "A.Ş. tarafından" gibi noktalı kısaltmalardan sonra da küçük harf doğaldır.
        if (!maddeNo && (Turkish.lower(once).trimEnd('.') in KISALTMALAR || once.length <= 1 || '.' in once || metin.getOrNull(noktaYeri - 1) == '.')) return@mapNotNull null
        val k = m.groupValues[1]
        val bas = m.groups[1]!!.range.first
        YazimBulgusu(YazimBulgusu.Tur.BUYUK_HARF, bas, bas + k.length, k, k.replaceFirstChar { it.titlecase(TR) }, "Cümle büyük harfle başlar")
    }.toList()

    /** Seçilen düzeltmeleri uygular (sondan başa; çakışanlar atlanır). */
    fun uygula(metin: String, secilenler: List<YazimBulgusu>): String {
        val sb = StringBuilder(metin)
        var sinir = Int.MAX_VALUE
        for (b in secilenler.filter { it.oneri != null }.sortedByDescending { it.baslangic }) {
            if (b.bitis > sinir) continue
            if (metin.substring(b.baslangic, b.bitis) != b.metin) continue
            sb.replace(b.baslangic, b.bitis, b.oneri!!)
            sinir = b.baslangic
        }
        return sb.toString()
    }
}
