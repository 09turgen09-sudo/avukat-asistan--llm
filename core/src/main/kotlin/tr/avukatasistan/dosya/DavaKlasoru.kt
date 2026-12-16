package tr.avukatasistan.dosya

import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.mask.Turkish
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Dava klasörü: bir davanın bütün dilekçeleri sırasıyla (kimden geldiği ve türüyle). Telefonda şifreli saklanır.
 * Karşı tarafın yeni dilekçesindeki yalnızca YENİ kısımlar kesin kurallarla bulunur ([YeniIddia]); anlam
 * karşılaştırması (cevapsız iddia, çelişki) maskeli devir notuyla Claude'a bırakılır ([KlasorDevirNotu]).
 */
enum class Taraf(val ad: String) { KARSI("Karşı taraf"), BIZ("Biz") }

enum class BelgeTuru(val ad: String) {
    DAVA("Dava dilekçesi"), CEVAP("Cevap dilekçesi"), REPLIK("Cevaba cevap (replik)"), DUPLIK("İkinci cevap (düplik)"),
    BEYAN("Beyan dilekçesi"), ISTINAF("İstinaf dilekçesi"), ISTINAFA_CEVAP("İstinafa cevap"), TEMYIZ("Temyiz dilekçesi"),
    TEMYIZE_CEVAP("Temyize cevap"), BILIRKISI("Bilirkişi raporu"), KARAR("Karar"), MUTALAA("Mütalaa"), DIGER("Diğer evrak"),
}

data class KlasorBelgesi(
    val id: String,
    val ad: String,
    val taraf: Taraf,
    val tur: BelgeTuru,
    val eklenme: Long,
    val metin: String,
)

data class DavaKlasoru(
    val id: String,
    val ad: String,
    val olusturma: Long,
    val belgeler: List<KlasorBelgesi> = emptyList(),
) {
    companion object {
        private const val SURUM = 1

        fun yaz(liste: List<DavaKlasoru>): ByteArray {
            val bos = ByteArrayOutputStream()
            DataOutputStream(bos).use { o ->
                o.writeInt(SURUM); o.writeInt(liste.size)
                liste.forEach { k ->
                    o.str(k.id); o.str(k.ad); o.writeLong(k.olusturma); o.writeInt(k.belgeler.size)
                    k.belgeler.forEach { b -> o.str(b.id); o.str(b.ad); o.str(b.taraf.name); o.str(b.tur.name); o.writeLong(b.eklenme); o.str(b.metin) }
                }
            }
            return bos.toByteArray()
        }

        fun oku(b: ByteArray): List<DavaKlasoru> = DataInputStream(ByteArrayInputStream(b)).use { i ->
            require(i.readInt() == SURUM) { "Bilinmeyen klasör kaydı sürümü" }
            List(i.readInt()) {
                val id = i.str(); val ad = i.str(); val t = i.readLong()
                val belgeler = List(i.readInt()) {
                    KlasorBelgesi(i.str(), i.str(), Taraf.valueOf(i.str()), BelgeTuru.valueOf(i.str()), i.readLong(), i.str())
                }
                DavaKlasoru(id, ad, t, belgeler)
            }
        }

        private fun DataOutputStream.str(s: String) { val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b) }
        private fun DataInputStream.str(): String = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)
    }
}

/** Metni cümlelere böler (satır kırılmalarından bağımsız). */
internal object Cumleler {
    private val MADDE = Regex("^\\s*(\\d{1,3}|[a-zA-Z])[.)]\\s")

    /**
     * Önce satırlar birimlere toplanır: başlık satırları (büyük harfli ya da noktalamasız kısa satır) ve madde başları
     * ayrı birim olur, PDF'in satır sonunda kırdığı cümleler birleştirilir. Sonra birimler cümlelere bölünür.
     * Madde numaraları ("2.") cümleden ayrılmaz.
     */
    fun bol(metin: String): List<String> {
        val birimler = mutableListOf<StringBuilder>()
        for (ham in metin.replace("\r", "").lines()) {
            val s = ham.trim()
            if (s.isEmpty()) { birimler += StringBuilder(); continue }
            val baslik = s == s.uppercase(Turkish.LOCALE) && s.any { it.isLetter() } && !s.contains(Regex("[a-zçğıöşü]"))
            val son = birimler.lastOrNull()
            val yeniBirim = son == null || son.isEmpty() || baslik || MADDE.containsMatchIn(s) || son.last() in ".!?:;" ||
                son.toString().let { it == it.uppercase(Turkish.LOCALE) && it.any { c -> c.isLetter() } }
            if (yeniBirim) birimler += StringBuilder(s) else son!!.append(' ').append(s)
        }
        return birimler.map { it.toString().replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }.flatMap { b ->
            val parcalar = b.split(Regex("(?<=[.!?;:])\\s+(?=[\\p{Lu}0-9\"“(])")).map { it.trim() }.filter { it.isNotEmpty() }
            // "2." gibi tek başına kalan madde numarasını sonraki cümleye ekle.
            val out = mutableListOf<String>()
            var bekleyen = ""
            for (p in parcalar) {
                if (Regex("^(\\d{1,3}|[a-zA-Z])[.)]$").matches(p)) { bekleyen += "$p "; continue }
                out += bekleyen + p; bekleyen = ""
            }
            if (bekleyen.isNotBlank()) out += bekleyen.trim()
            out
        }
    }

    private val DOLGU = setOf("ve", "ile", "bu", "bir", "da", "de", "ki", "için", "olarak", "olan", "ise", "veya", "gibi", "ancak", "çünkü", "göre")

    /** Karşılaştırma için kelime kökleri (ilk 5 harf, küçük harf, dolgu kelimeleri atılmış). */
    fun kokler(cumle: String): Set<String> =
        Turkish.lower(cumle).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 && it !in DOLGU }.map { it.take(5) }.toSet()

    fun benzerlik(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        // Dice katsayısı: iki cümlenin ortak kök oranı.
        return 2.0 * a.intersect(b).size / (a.size + b.size)
    }
}

/** Karşı tarafın yeni dilekçesinde önceki dilekçelerinde olmayan kısımlar. */
object YeniIddia {
    enum class Durum(val ad: String) { YENI("Yeni"), DEGISMIS("Değiştirilmiş"), ESKI("Daha önce söylenmiş") }

    data class Parca(val metin: String, val durum: Durum, val benzerOnceki: String?, val benzerlik: Double)

    /** Bu eşik ve üstü "daha önce söylenmiş", [DEGISMIS_ESIGI] ile bunun arası "değiştirilmiş" sayılır. */
    const val ESKI_ESIGI = 0.9
    const val DEGISMIS_ESIGI = 0.5

    fun bul(yeni: String, oncekiler: List<String>): List<Parca> {
        val onceki = oncekiler.flatMap { Cumleler.bol(it) }.map { it to Cumleler.kokler(it) }.filter { it.second.size >= 3 }
        val sonuc = Cumleler.bol(yeni).map { c ->
            val k = Cumleler.kokler(c)
            // Başlık (tamamı büyük harf: "CEVABA CEVAP DİLEKÇESİ"), tarih, imza gibi kısa satırlar iddia sayılmaz.
            if (k.size < 3 || !c.contains(Regex("[a-zçğıöşü]"))) return@map Parca(c, Durum.ESKI, null, 1.0)
            val enIyi = onceki.maxByOrNull { Cumleler.benzerlik(k, it.second) }
            val oran = enIyi?.let { Cumleler.benzerlik(k, it.second) } ?: 0.0
            when {
                oran >= ESKI_ESIGI -> Parca(c, Durum.ESKI, enIyi!!.first, oran)
                oran >= DEGISMIS_ESIGI -> Parca(c, Durum.DEGISMIS, enIyi!!.first, oran)
                else -> Parca(c, Durum.YENI, null, oran)
            }
        }
        // Art arda yeni cümleler tek parçada birleştirilir (okuması kolay olsun).
        val birlesik = mutableListOf<Parca>()
        for (p in sonuc) {
            val son = birlesik.lastOrNull()
            if (son != null && son.durum == Durum.YENI && p.durum == Durum.YENI) birlesik[birlesik.lastIndex] = son.copy(metin = son.metin + " " + p.metin)
            else birlesik += p
        }
        return birlesik
    }
}

/** İki dilekçemizin karşılaştırması: eklenen, çıkarılan ve değişen cümleler (değişende kelime farkı). */
object DilekceKiyas {
    enum class Tur { AYNI, EKLENDI, CIKARILDI, DEGISTI }
    enum class KelimeTur { AYNI, EKLENDI, CIKARILDI }
    data class Kelime(val tur: KelimeTur, val metin: String)
    data class Blok(val tur: Tur, val eski: String?, val yeni: String?, val kelimeler: List<Kelime> = emptyList())

    fun kiyasla(eski: String, yeni: String): List<Blok> {
        val a = Cumleler.bol(eski); val b = Cumleler.bol(yeni)
        val norm = { s: String -> Turkish.lower(s).replace(Regex("\\s+"), " ").trim() }
        val es = lcs(a.map(norm), b.map(norm))
        val out = mutableListOf<Blok>()
        var i = 0; var j = 0
        for ((ei, ej) in es + (a.size to b.size)) {
            val sil = a.subList(i, ei).toMutableList(); val ekle = b.subList(j, ej).toMutableList()
            // Benzer silinen/eklenen çiftleri "değişti" olarak eşle.
            for (e in ekle.toList()) {
                val k = Cumleler.kokler(e)
                val es2 = sil.maxByOrNull { Cumleler.benzerlik(k, Cumleler.kokler(it)) }
                if (es2 != null && Cumleler.benzerlik(k, Cumleler.kokler(es2)) >= 0.5) {
                    out += Blok(Tur.DEGISTI, es2, e, kelimeFarki(es2, e)); sil.remove(es2); ekle.remove(e)
                }
            }
            sil.forEach { out += Blok(Tur.CIKARILDI, it, null) }
            ekle.forEach { out += Blok(Tur.EKLENDI, null, it) }
            if (ei < a.size) out += Blok(Tur.AYNI, a[ei], b[ej])
            i = ei + 1; j = ej + 1
        }
        return out
    }

    fun kelimeFarki(eski: String, yeni: String): List<Kelime> {
        val a = eski.split(Regex("\\s+")); val b = yeni.split(Regex("\\s+"))
        val es = lcs(a.map { Turkish.lower(it) }, b.map { Turkish.lower(it) })
        val out = mutableListOf<Kelime>()
        var i = 0; var j = 0
        for ((ei, ej) in es + (a.size to b.size)) {
            a.subList(i, ei).forEach { out += Kelime(KelimeTur.CIKARILDI, it) }
            b.subList(j, ej).forEach { out += Kelime(KelimeTur.EKLENDI, it) }
            if (ej < b.size) out += Kelime(KelimeTur.AYNI, b[ej])
            i = ei + 1; j = ej + 1
        }
        return out
    }

    internal fun lcs(a: List<String>, b: List<String>): List<Pair<Int, Int>> {
        val n = a.size; val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (x in n - 1 downTo 0) for (y in m - 1 downTo 0) dp[x][y] = if (a[x] == b[y]) dp[x + 1][y + 1] + 1 else maxOf(dp[x + 1][y], dp[x][y + 1])
        val out = mutableListOf<Pair<Int, Int>>()
        var x = 0; var y = 0
        while (x < n && y < m) when {
            a[x] == b[y] -> { out += x to y; x++; y++ }
            dp[x + 1][y] >= dp[x][y + 1] -> x++
            else -> y++
        }
        return out
    }
}

/**
 * Claude'a verilecek maskeli not: karşı tarafın yeni dilekçesindeki yeni ve değiştirilmiş kısımlar + bizim önceki
 * dilekçelerimiz + karşı tarafın önceki dilekçeleri (çelişki için). Bütün belgeler klasörün tek kasasıyla
 * maskelenir; not sızıntı denetiminden geçmezse gönderilemez.
 */
object KlasorDevirNotu {
    data class Not(val metin: String, val gonderilebilir: Boolean, val sizintilar: List<String>)

    fun yaz(klasor: DavaKlasoru, yeniBelge: KlasorBelgesi, parcalar: List<YeniIddia.Parca>, kasa: MaskingVault, engine: MaskingEngine = MaskingEngine()): Not {
        fun m(s: String) = engine.mask(s, kasa).maskedText
        val oncekiler = klasor.belgeler.filter { it.eklenme < yeniBelge.eklenme && it.id != yeniBelge.id }
        val sb = StringBuilder()
        sb.appendLine("# Dava dosyası: yeni gelen ${yeniBelge.tur.ad.lowercase(Turkish.LOCALE)} için inceleme")
        sb.appendLine()
        sb.appendLine("Kişisel veriler [KISI_1] gibi etiketlerle gizlenmiştir; etiketleri aynen kullan, yeni etiket uydurma.")
        sb.appendLine()
        sb.appendLine("## Görev")
        sb.appendLine("1. Aşağıdaki YENİ ve DEĞİŞTİRİLMİŞ kısımlardaki her iddia için, BİZİM ÖNCEKİ DİLEKÇELERİMİZDE cevabı var mı? Varsa hangi dilekçe ve paragrafta olduğunu yaz.")
        sb.appendLine("2. Karşı tarafın yeni beyanlarının ÖNCEKİ BEYANLARIYLA çelişen yerlerini göster.")
        sb.appendLine("3. Yalnızca cevaplanmamış yeni iddialara karşı cevap taslağı yaz; daha önce cevapladıklarımızı tekrar etme, gerekirse önceki cevabımıza atıf yap.")
        sb.appendLine("4. Gerekirse kendi_yargi araçlarıyla güncel içtihat ve mevzuat ekle; künyeleri doğrula.")
        sb.appendLine()
        val yeniler = parcalar.filter { it.durum != YeniIddia.Durum.ESKI }
        sb.appendLine("## YENİ VE DEĞİŞTİRİLMİŞ KISIMLAR (${yeniBelge.tur.ad})")
        if (yeniler.isEmpty()) sb.appendLine("(Yeni ya da değiştirilmiş kısım bulunamadı.)")
        yeniler.forEachIndexed { i, p ->
            sb.appendLine()
            sb.appendLine("[Y${i + 1}] ${p.durum.ad.uppercase(Turkish.LOCALE)}: ${m(p.metin)}")
            if (p.durum == YeniIddia.Durum.DEGISMIS && p.benzerOnceki != null) sb.appendLine("   (Önceki hâli: ${m(p.benzerOnceki)})")
        }
        sb.appendLine()
        sb.appendLine("## BİZİM ÖNCEKİ DİLEKÇELERİMİZ")
        oncekiler.filter { it.taraf == Taraf.BIZ }.ifEmpty { null }?.forEach { b ->
            sb.appendLine(); sb.appendLine("### ${b.tur.ad}"); sb.appendLine(m(b.metin))
        } ?: sb.appendLine("(Yok)")
        sb.appendLine()
        sb.appendLine("## KARŞI TARAFIN ÖNCEKİ DİLEKÇELERİ (çelişki kontrolü için)")
        oncekiler.filter { it.taraf == Taraf.KARSI }.ifEmpty { null }?.forEach { b ->
            sb.appendLine(); sb.appendLine("### ${b.tur.ad}"); sb.appendLine(m(b.metin))
        } ?: sb.appendLine("(Yok)")
        val metin = sb.toString().trim()
        val sizinti = OutboundGuard().check(metin, kasa).map { "${it.reason}: ${it.sample}" }
        return Not(metin, sizinti.isEmpty(), sizinti)
    }
}
