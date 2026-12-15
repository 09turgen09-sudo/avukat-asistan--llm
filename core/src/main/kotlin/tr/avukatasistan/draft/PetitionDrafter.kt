package tr.avukatasistan.draft

import tr.avukatasistan.llm.LocalLlm
import tr.avukatasistan.mask.EntityType
import tr.avukatasistan.mask.MaskingConfig
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault

data class Party(
    val ad: String,
    /** T.C. kimlik / vergi no, adres gibi ek bilgiler (başlığa aynen yazılır, modele gitmez). */
    val ekBilgi: String = "",
)

data class PetitionInput(
    val template: PetitionTemplate,
    val mahkeme: String,
    val dosyaNo: String = "",
    val bizim: List<Party>,
    val karsi: List<Party>,
    val vekil: String = "",
    val konu: String,
    /** Avukatın serbest anlatımı: olaylar, talepler, dikkat edilecekler. */
    val olaylar: String,
    /** İsteğe bağlı: açık belgenin (maskeli) özeti. Zaten maskeli olmalıdır. */
    val belgeOzetiMaskeli: String = "",
)

/** Taslak. [text] ekranda gösterilecek gerçek değerli metindir; [maskedBody] modele giden/gelen maskeli gövdedir. */
data class PetitionDraft(val text: String, val maskedBody: String, val warnings: List<String>)

/**
 * Dilekçe taslağı üretir.
 *
 * Güvenlik: Taraf adları ve avukatın anlatımı modele gitmeden önce maskelenir (taraf adları
 * `knownEntities` olarak verilir, böylece metnin her yerinde aynı etiketi alır). Başlık bölümü
 * (mahkeme, taraflar, ek bilgiler, vekil) modele hiç gönderilmez; kodla gerçek değerlerle yazılır.
 */
class PetitionDrafter(
    private val llm: LocalLlm,
    private val maxOutputTokens: Int = 900,
) {
    fun draft(input: PetitionInput, vault: MaskingVault = MaskingVault(), onPartial: (String) -> Unit = {}): PetitionDraft {
        val known = LinkedHashMap<String, EntityType>()
        (input.bizim + input.karsi).map { it.ad.trim() }.filter { it.length >= 2 }.forEach { known[it] = EntityType.KISI }
        input.vekil.trim().takeIf { it.length >= 2 }?.let { known[it.removePrefix("Av.").trim()] = EntityType.KISI }
        val engine = MaskingEngine(MaskingConfig(knownEntities = known))

        fun m(s: String) = if (s.isBlank()) "" else engine.mask(s, vault).maskedText
        val bizimEt = input.bizim.joinToString(", ") { m(it.ad) }
        val karsiEt = input.karsi.joinToString(", ") { m(it.ad) }
        val prompt = buildPrompt(input, bizimEt, karsiEt, m(input.konu), m(input.olaylar), m(input.belgeOzetiMaskeli))

        val raw = llm.generate(prompt, maxOutputTokens) { partial -> onPartial(vault.unmask(partial)) }
        val (aciklamalar, sonuc) = parse(raw)
        val warnings = mutableListOf<String>()
        tr.avukatasistan.workflow.PlaceholderCheck.unknown(raw, vault).takeIf { it.isNotEmpty() }?.let {
            warnings += "Model kasada olmayan etiketler yazdı (${it.joinToString()}); bu yerleri elle düzeltin."
        }
        val blanks = Regex("\\[([^\\]]{2,60})]").findAll(raw).map { it.value }.filterNot { MaskingVault.PLACEHOLDER.matches(it) }.distinct().toList()
        if (blanks.isNotEmpty()) warnings += "Taslakta doldurulması gereken boşluklar var: ${blanks.take(5).joinToString()}"
        if (raw.trimEnd().let { it.isNotEmpty() && it.last() !in ".!?)\"" }) {
            warnings += "Taslak yarıda kesilmiş olabilir (uzunluk sınırı); sonunu kontrol edin."
        }
        if (Regex("(?i)\\bm(adde)?\\.?\\s*\\d+").containsMatchIn(aciklamalar + sonuc)) {
            warnings += "Taslakta kanun maddesi atfı var; madde numaralarını mutlaka kontrol edin."
        }
        val body = vault.unmask(aciklamalar)
        val istem = vault.unmask(sonuc)
        return PetitionDraft(assemble(input, body, istem), "$aciklamalar\n\n$sonuc", warnings)
    }

    fun buildPrompt(
        input: PetitionInput,
        bizimEt: String,
        karsiEt: String,
        konu: String,
        olaylar: String,
        ozet: String,
    ): String = """
Sen deneyimli bir Türk avukatısın. "${input.template.ad}" için taslak yazacaksın.
${input.template.bizimRol}: $bizimEt
${input.template.karsiRol}: $karsiEt
KONU: $konu

Köşeli parantezli etiketler ([KISI_1] gibi) gizlenmiş kişisel verilerdir. Onları AYNEN kullan, yeni etiket uydurma.
${input.template.yonlendirme}
Resmî ve sade dilekçe dili kullan. Anlatımda olmayan olgu, tarih, tutar ya da karar numarası UYDURMA.
Kanun maddesi yazacaksan yalnızca emin olduğunu yaz.
Anlatımda verilmeyen bilgi için köşeli parantezli boşluk ([Tarih] gibi) AÇMA; o bilgiyi hiç yazma.
En fazla 6 paragraf yaz, kısa tut. Giriş cümlesi ya da açıklama ekleme, doğrudan "AÇIKLAMALAR:" ile başla.

Sadece iki bölüm yaz ve başlıkları aynen kullan:
AÇIKLAMALAR:
1. ...
SONUÇ VE İSTEM:
...

AVUKATIN ANLATIMI:
<<<
$olaylar
>>>
${if (ozet.isNotBlank()) "\nİLGİLİ BELGENİN ÖZETİ:\n<<<\n$ozet\n>>>\n" else ""}
""".trim()

    /** Model çıktısını iki bölüme ayırır; başlık bulunamazsa tamamı açıklamalara konur. */
    fun parse(raw: String): Pair<String, String> {
        val text = raw.replace("**", "").replace(Regex("(?m)^#+\\s*"), "").trim()
        val sonucRe = Regex("(?im)^\\s*SONUÇ\\s+VE\\s+(İSTEM|TALEP)\\s*:?\\s*$|(?im)^\\s*SONUÇ\\s+VE\\s+(İSTEM|TALEP)\\s*:")
        val acikRe = Regex("(?im)^\\s*AÇIKLAMALAR\\s*:?")
        val sm = sonucRe.find(text)
        val beforeSonuc = if (sm != null) text.substring(0, sm.range.first) else text
        val sonuc = if (sm != null) text.substring(sm.range.last + 1).trim() else ""
        val am = acikRe.find(beforeSonuc)
        val aciklama = (if (am != null) beforeSonuc.substring(am.range.last + 1) else beforeSonuc).trim()
        return aciklama to sonuc
    }

    /** Dilekçeyi gerçek değerlerle birleştirir (bu kısım modele gönderilmez). */
    fun assemble(input: PetitionInput, aciklamalar: String, sonuc: String): String {
        val t = input.template
        val sb = StringBuilder()
        sb.append(input.mahkeme.trim().uppercase(TR)).append(" ").append(t.hitap).append("\n\n")
        val rows = mutableListOf<Pair<String, String>>()
        if (input.dosyaNo.isNotBlank()) rows += "DOSYA NO" to input.dosyaNo.trim()
        input.bizim.forEach { rows += t.bizimRol to partyLine(it) }
        if (input.vekil.isNotBlank()) rows += "VEKİLİ" to input.vekil.trim().let { if (it.startsWith("Av.")) it else "Av. $it" }
        input.karsi.forEach { rows += t.karsiRol to partyLine(it) }
        rows += "KONU" to input.konu.trim()
        val w = rows.maxOf { it.first.length }
        rows.forEach { (k, v) -> sb.append(k.padEnd(w)).append(" : ").append(v).append('\n') }
        sb.append("\nAÇIKLAMALAR :\n").append(aciklamalar.ifBlank { "1. " }).append("\n\n")
        sb.append("HUKUKİ NEDENLER : ").append(t.hukukiNedenler).append("\n\n")
        sb.append("HUKUKİ DELİLLER : ").append(t.deliller).append("\n\n")
        sb.append("SONUÇ VE İSTEM : ").append(sonuc.ifBlank { "Yukarıda açıklanan nedenlerle talebimizin kabulüne karar verilmesini saygıyla arz ve talep ederiz." }).append("\n\n")
        val imza = if (input.vekil.isNotBlank()) "${t.bizimRol.lowercase(TR).replaceFirstChar { it.titlecase(TR) }} Vekili\n" +
            input.vekil.trim().let { if (it.startsWith("Av.")) it else "Av. $it" }
        else input.bizim.joinToString("\n") { it.ad }
        sb.append("Tarih: ").append("../../....").append('\n').append(imza).append('\n')
        return sb.toString()
    }

    private fun partyLine(p: Party) = if (p.ekBilgi.isBlank()) p.ad.trim() else "${p.ad.trim()}, ${p.ekBilgi.trim()}"

    private companion object {
        val TR: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")
    }
}
