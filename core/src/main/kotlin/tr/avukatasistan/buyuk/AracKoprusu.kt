package tr.avukatasistan.buyuk

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.net.Json
import tr.avukatasistan.net.McpBaglanti
import java.util.Locale

/** Büyük modelin araç olarak çağırabileceği bir MCP sunucusu (kullanıcının kendi sunucuları). */
class AracSunucusu(val ad: String, val baglanti: McpBaglanti, val izinli: Set<String>)

/**
 * Büyük modelin araç çağrılarını telefonda karşılar: modelin istediği aramayı kullanıcının kendi sunucusuna
 * (Kendi Yargı, Doktrin) iletir ve sonucu modele verir. Model sunuculara ve belgelere doğrudan erişemez.
 *
 * Kurallar:
 *  - Yalnızca izinli araçlar modele tanıtılır ve çağrılabilir.
 *  - Her argümandaki her metin gönderilmeden önce [OutboundGuard] ile denetlenir (kişisel veri ya da dosyanın
 *    kasasındaki bir değer varsa çağrı YAPILMAZ, modele "engellendi" denir).
 *  - [belgedeAra]: dosyanın yalnızca MASKELİ metninde arar (ağa çıkmaz).
 *  - Sonuçlar kısaltılır (maliyet).
 */
class AracKoprusu(
    private val sunucular: List<AracSunucusu>,
    private val vault: MaskingVault?,
    private val maskeliBelge: String = "",
    private val guard: OutboundGuard = OutboundGuard(),
    private val sonucSiniri: Int = SONUC_SINIRI,
) {
    private val yonlendirme = HashMap<String, AracSunucusu>()

    /** OpenAI biçiminde araç tanımları. Sunucuya ulaşılamazsa o sunucu atlanır ve [ulasilamayan]'a yazılır. */
    val ulasilamayan = ArrayList<String>()

    fun tanimlar(): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        for (s in sunucular) {
            val liste = runCatching { s.baglanti.araclar() }.getOrElse { ulasilamayan += "${s.ad} (${it.message?.take(80)})"; continue }
            for (t in liste) {
                val ad = t["name"]?.toString() ?: continue
                if (ad !in s.izinli || ad in yonlendirme || ad == BELGEDE_ARA) continue
                yonlendirme[ad] = s
                out += arac(ad, "[${s.ad}] " + t["description"]?.toString().orEmpty().replace(Regex("\\s+"), " ").take(700), t["inputSchema"] as? Map<*, *>)
            }
        }
        if (maskeliBelge.isNotBlank()) out += arac(
            BELGEDE_ARA,
            "Avukatın dosyasının (maskeli) metninde arar ve ilgili paragrafları döndürür. Özette olmayan bir olguyu, tarihi ya da talebi doğrulamak için kullan.",
            mapOf("type" to "object", "properties" to mapOf("ifade" to mapOf("type" to "string", "description" to "Aranacak kelimeler")), "required" to listOf("ifade")),
        )
        return out
    }

    /** Aracı çalıştırır; hata ve engelleme de modele okunur metin olarak döner (döngü kırılmaz). */
    fun calistir(c: AracCagrisi): String {
        val args = runCatching { Json.parse(c.argumanlar) as? Map<*, *> }.getOrNull() ?: return "HATA: argümanlar JSON nesnesi değil."
        if (c.ad == BELGEDE_ARA) return belgedeAra(args["ifade"]?.toString().orEmpty())
        val s = yonlendirme[c.ad] ?: return "HATA: bilinmeyen araç ${c.ad}."
        // Sunucunun verdiği belge kimlikleri uzun sayıdır ve kişisel veri sayılabilir; yalnızca kasa ile denetlenir.
        val (kimlikler, digerleri) = alanlar(args).partition { (anahtar, deger) -> KIMLIK_ANAHTARI.matches(anahtar) && KIMLIK_DEGERI.matches(deger) }
        val sizinti = digerleri.flatMap { guard.check(operatorsuz(it.second), vault) } +
            kimlikler.flatMap { k -> vault?.originals().orEmpty().filter { it.length >= 3 && k.second.contains(it) }.map { OutboundGuard.Leak("kasadaki değer", "…") } }
        if (sizinti.isNotEmpty()) {
            return "ENGELLENDİ: sorguda kişisel veri ya da dosyaya özgü bilgi olabilir (${sizinti.map { it.reason }.distinct().joinToString()}). " +
                "Sorgudan etiketleri, isimleri ve numaraları çıkarıp yalnızca hukuki kavramlarla yeniden dene."
        }
        @Suppress("UNCHECKED_CAST")
        val sonuc = runCatching { s.baglanti.cagir(c.ad, args as Map<String, Any?>) }.getOrElse { return "HATA: ${it.message?.take(300)}" }
        // Kanun maddesi kısaltılınca hüküm kayboluyor (telefon testi: 1475 m.14 faiz fıkrası görülemedi); madde metni daha uzun tutulur.
        return kisalt(sonuc, if (c.ad == "mevzuat_madde_getir") MADDE_SINIRI else sonucSiniri)
    }

    internal fun belgedeAra(ifade: String): String {
        if (maskeliBelge.isBlank()) return "Dosya açık değil."
        val kokler = ifade.lowercase(TR).split(Regex("[^\\p{L}\\d]+")).filter { it.length >= 3 }.map { it.take(5) }.distinct()
        if (kokler.isEmpty()) return "Aranacak kelime yok."
        val paragraflar = maskeliBelge.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
            .flatMap { p -> if (p.length <= 1500) listOf(p) else p.chunked(1200) }
        val puanli = paragraflar.withIndex().map { (i, p) -> Triple(i, p, kokler.count { it in p.lowercase(TR) }) }.filter { it.third > 0 }
        if (puanli.isEmpty()) return "Dosyada \"$ifade\" ile ilgili bir yer bulunamadı."
        return puanli.sortedByDescending { it.third }.take(4).sortedBy { it.first }
            .joinToString("\n---\n") { "(paragraf ${it.first + 1}) ${it.second}" }.let { kisalt(it, 6000) }
    }

    private fun kisalt(s: String, sinir: Int = sonucSiniri) = if (s.length <= sinir) s else s.take(sinir) + "\n[… sonuç kısaltıldı; daha dar bir sorgu ya da bölüm iste]"

    companion object {
        const val BELGEDE_ARA = "belgede_ara"
        const val SONUC_SINIRI = 4_500
        const val MADDE_SINIRI = 9_000
        private val TR = Locale.forLanguageTag("tr")

        /** Kendi Yargı'dan modele açılan araçlar (her biri ek maliyet; kullanıcının alanları: bankacılık, ceza, idare, ticaret). */
        val KENDI_YARGI_ARACLARI = setOf(
            "semantik_karar_ara", "karar_ara", "karar_getir", "karar_dogrula", "alinti_dogrula",
            "mevzuat_ara", "mevzuat_madde_getir", "mevzuat_semantik_ara", "madde_tarihcesi", "kanun_gerekce_ara",
            "aym_karar_ara", "aym_semantik_ara", "aym_karar_getir",
            "emsal_karar_ara", "emsal_semantik_ara", "emsal_karar_getir",
            "uyusmazlik_karar_ara", "uyusmazlik_karar_getir",
            "bddk_karar_ara", "bddk_semantik_ara", "bddk_karar_getir",
            "spk_bulten_ara", "spk_idari_yaptirim_ara", "spk_mevzuat_ara",
            "rekabet_karar_ara", "rekabet_semantik_ara", "rekabet_karar_getir",
            "kik_karar_ara", "kik_semantik_ara", "kik_karar_getir",
            "gib_ozelge_ara", "gib_semantik_ara", "gib_ozelge_getir",
        )
        val DOKTRIN_ARACLARI = setOf("doktrin_ara", "doktrin_parca_getir", "doktrin_kitaplar")

        private fun arac(ad: String, aciklama: String, sema: Map<*, *>?): Map<String, Any?> = mapOf(
            "type" to "function",
            "function" to mapOf(
                "name" to ad,
                "description" to aciklama,
                "parameters" to (sema ?: mapOf("type" to "object", "properties" to emptyMap<String, Any>())),
            ),
        )

        private val KIMLIK_ANAHTARI = Regex("(?i)(id|.*_id|.*Id|madde_?id|document_?id)")
        private val KIMLIK_DEGERI = Regex("[A-Za-z0-9_-]{1,64}")

        /** (anahtar, metin) çiftleri; iç içe yapılarda en yakın anahtar kullanılır. */
        internal fun alanlar(v: Any?, anahtar: String = ""): List<Pair<String, String>> = when (v) {
            is String -> listOf(anahtar to v)
            is Number -> listOf(anahtar to v.toString())
            is Map<*, *> -> v.entries.flatMap { (k, d) -> alanlar(d, k.toString()) }
            is List<*> -> v.flatMap { alanlar(it, anahtar) }
            else -> emptyList()
        }

        /** Argümanlardaki bütün metinler (iç içe listeler ve nesneler dahil). */
        internal fun metinler(v: Any?): List<String> = when (v) {
            is String -> listOf(v)
            is Map<*, *> -> v.values.flatMap { metinler(it) }
            is List<*> -> v.flatMap { metinler(it) }
            else -> emptyList()
        }

        internal fun operatorsuz(q: String) = q.replace(Regex("\\b(AND|OR|NOT)\\b"), " ")
    }
}
