package tr.avukatasistan.handoff

import tr.avukatasistan.mask.EntityType
import tr.avukatasistan.mask.MaskingConfig
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.workflow.PlaceholderCheck
import tr.avukatasistan.workflow.Prompts

/** Avukatın uygulamada seçtikleri. [muvekkil] ve [karsiTaraf] kasadaki yer tutuculardır ("[KISI_1]"). */
data class DevirGirdisi(
    val urun: HukukiUrun,
    val muvekkil: String? = null,
    val sifat: Sifat? = null,
    val karsiTaraf: List<String> = emptyList(),
    /** Avukatın serbest notu (gerçek isim içerebilir; yazıcı aynı kasayla maskeler). */
    val avukatNotu: String = "",
)

/** Hazır devir notu. [sizintilar] boş değilse not cihazdan ÇIKMAMALIDIR (arayüz kopyalamayı kapatır). */
data class DevirNotu(val metin: String, val sizintilar: List<String>, val uyarilar: List<String>) {
    val gonderilebilir: Boolean get() = sizintilar.isEmpty()
}

/**
 * Claude için devir notu yazar: üst bilgi kurallarla ([KuralCikarim]), hukuki bölümler telefondaki modelle
 * ([tr.avukatasistan.workflow.SummaryStyle.DEVIR]) üretilir; araştırma önerileri ikisinden türetilir.
 *
 * Biçim sürümü [SURUM]; Claude becerileri bu başlıklara göre yazılmıştır. Başlık değişirse sürümü artırın
 * ve becerileri güncelleyin.
 */
object DevirNotuYazici {
    const val SURUM = "v1"
    const val BASLIK = "=== CLAUDE DEVİR NOTU $SURUM ==="

    fun yaz(maskedDoc: String, modelGovdesi: String, girdi: DevirGirdisi, vault: MaskingVault, maskCounts: Map<EntityType, Int> = emptyMap()): DevirNotu {
        val bilgi = KuralCikarim.cikar(maskedDoc)
        val govde = bolumler(modelGovdesi)
        val not = maskeleNot(girdi.avukatNotu, vault)
        val kavramlar = govde["ANAHTAR KAVRAMLAR"].orEmpty().lines().flatMap { it.removePrefix("-").split(',', ';') }
            .map { it.trim().trim('.', '"', '“', '”') }.filter { it.length in 3..60 && !it.contains('[') && it.lowercase() != "belgede yok" }
            .distinct().take(6)

        val sb = StringBuilder()
        sb.appendLine(BASLIK)
        sb.appendLine("CLAUDE İÇİN: Bu not avukatın telefonunda KVKK maskelemesinden geçti. [KISI_1] gibi etiketleri aynen kullan; gerçek değeri tahmin etme ya da sorma (avukat cevabını telefonda geri açacak). \"${girdi.urun.skill}\" becerisini uygula. Notta telefonun önerdiği sorgular ve bulduğu kararlar yalnızca başlangıçtır: araştırmayı Kendi Yargı araçlarıyla her durumda kendin, bağımsız olarak yap.")
        sb.appendLine()
        val ana = girdi.urun.anaUrun?.takeIf { it.ad != girdi.urun.ad }
        sb.appendLine("İSTENEN ÜRÜN: ${girdi.urun.ad}${ana?.let { " → ${it.ad}" }.orEmpty()} (${girdi.urun.kol.ad}) · beceri: ${girdi.urun.skill}")
        girdi.muvekkil?.let { sb.appendLine("TEMSİL EDİLEN: $it${girdi.sifat?.let { s -> " (${s.ad})" }.orEmpty()}") }
        if (girdi.karsiTaraf.isNotEmpty()) sb.appendLine("KARŞI TARAF: ${girdi.karsiTaraf.joinToString(", ")}")
        sb.appendLine("YARGI KOLU: ${(bilgi.yargiKolu ?: girdi.urun.kol.takeIf { it != YargiKolu.GENEL })?.ad ?: "belgeden çıkarılamadı"}")
        sb.appendLine("BELGE: ${bilgi.belgeTuru ?: "türü çıkarılamadı"}")
        val mahkeme = (bilgi.mahkemeler + bilgi.dosyaEtiketleri).joinToString(" · ")
        sb.appendLine("MAHKEME / DOSYA: ${mahkeme.ifEmpty { "belgede bulunamadı" }}${if (bilgi.dosyaEtiketleri.isEmpty()) " (esas no belgede yok; uydurma)" else ""}")
        sb.appendLine("TARİHLER: ${bilgi.tarihler.joinToString(" · ") { "${it.etiket} ${it.tarih}" }.ifEmpty { "etiketli tarih bulunamadı (OLAYLAR'a bakın)" }}")
        sb.appendLine("SÜRE: telefonda hesaplanmadı; Claude ilgili süre maddesini okuyup tebliğ tarihinden hesaplamalı.")
        if (bilgi.tutarKalemleri.isNotEmpty()) {
            sb.appendLine("TUTAR KALEMLERİ (belgedeki yazımla; kalemleri birbirine karıştırma, toplamı kendin hesaplama):")
            bilgi.tutarKalemleri.forEach { sb.appendLine("- $it") }
        } else if (bilgi.tutarlar.isNotEmpty()) sb.appendLine("TUTARLAR: ${bilgi.tutarlar.joinToString(" · ")}")
        sb.appendLine("ATIF YAPILAN MEVZUAT: ${bilgi.mevzuat.joinToString(" · ").ifEmpty { "yok" }}")
        sb.appendLine("ATIF YAPILAN KARARLAR: ${bilgi.emsaller.joinToString(" · ").ifEmpty { "yok" }}${if (bilgi.emsaller.isNotEmpty()) " (belgede geçen; künyeler doğrulanmadı)" else ""}")

        for (b in Prompts.DEVIR_BASLIKLARI.filter { it != "ANAHTAR KAVRAMLAR" }) {
            sb.appendLine()
            sb.appendLine("## $b")
            sb.appendLine(govde[b]?.ifBlank { null } ?: "- belgede yok")
        }
        sb.appendLine()
        sb.appendLine("## AVUKATIN NOTU")
        sb.appendLine(not.ifBlank { "- yok" })
        sb.appendLine()
        sb.appendLine("## ÖNERİLEN ARAŞTIRMA (Kendi Yargı)")
        val arama = buildList {
            bilgi.mevzuat.filter { it.kanunNo != null }.take(6).forEach {
                add("mevzuat_madde_getir: kanun_no=${it.kanunNo}, madde_no=${it.madde.substringBefore('/')}")
            }
            bilgi.emsaller.take(4).forEach { add("karar_dogrula: $it") }
            kavramlar.forEach { add("karar_ara: \"$it\"") }
            if (kavramlar.isNotEmpty()) add("semantik_karar_ara: ${kavramlar.take(3).joinToString(" ")}")
        }
        sb.appendLine(arama.joinToString("\n") { "- $it" }.ifEmpty { "- belgeden sorgu çıkarılamadı; UYUŞMAZLIK NOKTALARI'ndan kur" })
        sb.appendLine()
        val sayim = maskCounts.entries.joinToString(", ") { "${it.key.tag}×${it.value}" }
        sb.appendLine("## MASKELEME: ${sayim.ifEmpty { "${vault.size} değer" }} · emsal künyeleri açık, kendi dosya numarası maskeli")

        val metin = sb.toString().trimEnd() + "\n"
        val sizinti = OutboundGuard().check(metin, vault).map { "${it.reason}: ${it.sample}" }
        val uyarilar = PlaceholderCheck.problems(modelGovdesi, vault).map { "Modelin yazdığı ama belgede olmayan: $it" } +
            Prompts.DEVIR_BASLIKLARI.filter { govde[it].isNullOrBlank() }.map { "Model \"$it\" başlığını yazmadı" }
        val son = if (sizinti.isEmpty()) metin + "## SIZINTI KONTROLÜ: geçti\n" else metin + "## SIZINTI KONTROLÜ: KALDI (${sizinti.size})\n"
        return DevirNotu(son, sizinti, uyarilar)
    }

    /** Model çıktısını "## BAŞLIK" bölümlerine ayırır. Başlıklar küçük farklarla (":" ya da "#" sayısı) da tanınır. */
    internal fun bolumler(govde: String): Map<String, String> {
        val out = LinkedHashMap<String, StringBuilder>()
        var cur: String? = null
        for (line in govde.lines()) {
            val h = line.trim().trimStart('#', '*', ' ').trimEnd(':', '*', ' ')
            val match = Prompts.DEVIR_BASLIKLARI.firstOrNull { tr(h).startsWith(tr(it)) && h.length <= it.length + 30 }
            if (match != null && (line.trimStart().startsWith("#") || line.trimStart().startsWith("**") || line.trim().endsWith(":") || h == match)) {
                cur = match; out.getOrPut(match) { StringBuilder() }
                continue
            }
            cur?.let { out.getValue(it).appendLine(line) }
        }
        return out.mapValues { it.value.toString().trim() }
    }

    private fun tr(s: String) = s.uppercase(java.util.Locale.forLanguageTag("tr")).replace("İ", "I")

    /** Avukatın notunu dosyanın kasasıyla maskeler: aynı kişi aynı etiketi alır. */
    private fun maskeleNot(not: String, vault: MaskingVault): String {
        if (not.isBlank()) return ""
        val known = vault.entries().filterKeys { it.startsWith("[KISI_") || it.startsWith("[SIRKET_") }
            .map { (ph, orig) -> orig to (if (ph.startsWith("[KISI_")) EntityType.KISI else EntityType.SIRKET) }.toMap()
        return MaskingEngine(MaskingConfig(knownEntities = known)).mask(not.trim(), vault).maskedText
    }
}
