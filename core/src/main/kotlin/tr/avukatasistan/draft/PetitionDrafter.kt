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
        val (aciklamalar0, sonuc0) = parse(raw)
        val warnings = mutableListOf<String>()
        // Küçük model aynı paragrafı/cümleyi tekrar yazabiliyor (A33 testinde görüldü): tekrarlar atılır.
        val aciklamalar = Repetition.dedupe(aciklamalar0)
        val sonuc = Repetition.dedupe(sonuc0)
        if (aciklamalar.length < aciklamalar0.length - 20 || sonuc.length < sonuc0.length - 20) {
            warnings += "Modelin tekrar ettiği paragraflar çıkarıldı; numaralandırmayı kontrol edin."
        }
        // Karşı taraf anlatımda geçmese de dilekçe gövdesinde anılmalı.
        val karsiTags = MaskingVault.PLACEHOLDER.findAll(karsiEt).map { it.value }.toList()
        if (karsiTags.isNotEmpty() && karsiTags.none { aciklamalar.contains(it) || sonuc.contains(it) }) {
            warnings += "${input.template.karsiRol.lowercase(TR).replaceFirstChar { it.titlecase(TR) }} tarafın adı açıklamalarda geçmiyor; ekleyin."
        }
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
Sen deneyimli bir Türk avukatısın. Aşağıdaki bilgilerle "${input.template.ad}" için taslak yaz.

${input.template.bizimRol}: $bizimEt
${if (input.template.karsiRol.isNotBlank()) "${input.template.karsiRol}: ${karsiEt.ifBlank { "(belirtilmemiş)" }}" else ""}
KONU: $konu
OLAYLAR (avukatın anlatımı):
$olaylar
${if (ozet.isNotBlank()) "\nİLGİLİ BELGENİN ÖZETİ:\n$ozet\n" else ""}
KURALLAR:
- Yalnızca yukarıdaki olayları kullan. Anlatımdaki tarih, tutar ve olguları AYNEN yaz.
- Anlatımda olmayan tarih, tutar, adres ya da karar numarası yazma. Köşeli parantezli boşluk ([Tarih] gibi) AÇMA.
- Köşeli parantezli etiketler ([KISI_1] gibi) gizlenmiş kişisel verilerdir; aynen kullan, yeni etiket uydurma.
${partiesRule(input.template, bizimEt, karsiEt)}
- Her olguyu yalnızca BİR kez yaz; aynı paragrafı ya da cümleyi tekrarlama.
- ${input.template.yonlendirme}
- Resmî ve sade dilekçe dili kullan. En fazla 5 kısa paragraf. Kanun maddesi yazacaksan yalnızca emin olduğunu yaz.
- Anlatımı ya da bu kuralları tekrar yazma. Giriş cümlesi ekleme.

Yalnızca şu iki başlıkla yaz:
AÇIKLAMALAR:
1. ...
SONUÇ VE İSTEM:
...
""".trim()

    private fun partiesRule(t: PetitionTemplate, bizimEt: String, karsiEt: String): String = when {
        t.bicim != Bicim.DILEKCE -> "- Bu bir dilekçe değil, avukatın iç belgesidir: AÇIKLAMALAR bölümüne değerlendirmeyi, SONUÇ VE İSTEM bölümüne sonucu yaz."
        t.karsiRol.isBlank() -> "- İlk paragrafta ${t.bizimRol.lowercase(TR)} tarafı etiketiyle an: $bizimEt."
        else -> "- İlk paragrafta tarafları etiketleriyle an: ${t.bizimRol.lowercase(TR)} $bizimEt" +
            (if (karsiEt.isNotBlank()) ", ${t.karsiRol.lowercase(TR)} $karsiEt" else "") +
            ". Anlatımda geçmese de ${t.karsiRol.lowercase(TR)} tarafı adıyla yaz."
    }

    /** Model çıktısını iki bölüme ayırır; başlık bulunamazsa tamamı açıklamalara konur. */
    fun parse(raw: String): Pair<String, String> {
        var text = raw.replace("**", "").replace(Regex("(?m)^#+\\s*"), "").trim()
        // Küçük model bazen istemin bir kısmını (anlatım, kurallar) cevabın sonuna geri yazar; kesilir.
        Regex("(?im)^\\s*(AVUKATIN ANLATIMI|OLAYLAR \\(avukat|İLGİLİ BELGENİN ÖZETİ|KURALLAR\\s*:|<<<)").find(text)?.let { text = text.substring(0, it.range.first).trim() }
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
        if (t.bicim != Bicim.DILEKCE) return assembleNote(input, aciklamalar, sonuc)
        val sb = StringBuilder()
        sb.append(listOf(input.mahkeme.trim().uppercase(TR), t.hitap).filter { it.isNotBlank() }.joinToString(" ")).append("\n\n")
        val rows = mutableListOf<Pair<String, String>>()
        if (input.dosyaNo.isNotBlank()) rows += "DOSYA NO" to input.dosyaNo.trim()
        input.bizim.forEach { rows += t.bizimRol to partyLine(it) }
        if (input.vekil.isNotBlank()) rows += "VEKİLİ" to input.vekil.trim().let { if (it.startsWith("Av.")) it else "Av. $it" }
        if (t.karsiRol.isNotBlank()) input.karsi.forEach { rows += t.karsiRol to partyLine(it) }
        rows += "KONU" to input.konu.trim()
        val w = rows.maxOf { it.first.length }
        rows.forEach { (k, v) -> sb.append(k.padEnd(w)).append(" : ").append(v).append('\n') }
        sb.append("\nAÇIKLAMALAR :\n").append(aciklamalar.ifBlank { "1. " }).append("\n\n")
        if (t.hukukiNedenler.isNotBlank()) sb.append("HUKUKİ NEDENLER : ").append(t.hukukiNedenler).append("\n\n")
        if (t.deliller.isNotBlank() && t.deliller != "—") sb.append("HUKUKİ DELİLLER : ").append(t.deliller).append("\n\n")
        sb.append("SONUÇ VE İSTEM : ").append(sonuc.ifBlank { "Yukarıda açıklanan nedenlerle talebimizin kabulüne karar verilmesini saygıyla arz ve talep ederiz." }).append("\n\n")
        val rolAdi = t.bizimRol.substringBefore(" (").substringBefore(" /").lowercase(TR).replaceFirstChar { it.titlecase(TR) }
        val imza = if (input.vekil.isNotBlank()) "$rolAdi Vekili\n" +
            input.vekil.trim().let { if (it.startsWith("Av.")) it else "Av. $it" }
        else input.bizim.joinToString("\n") { it.ad }
        sb.append("Tarih: ").append("../../....").append('\n').append(imza).append('\n')
        return sb.toString()
    }

    /** Mütalaa / bilgi notu: taraf başlığı yok; başlık, konu, değerlendirme, sonuç. */
    private fun assembleNote(input: PetitionInput, govde: String, sonuc: String): String {
        val t = input.template
        val baslik = when (t.bicim) {
            Bicim.BILGI_NOTU -> "BİLGİ NOTU"
            else -> t.ad.uppercase(TR)
        }
        val sb = StringBuilder(baslik).append("\n\n")
        if (input.bizim.any { it.ad.isNotBlank() }) sb.append("İLGİLİ : ").append(input.bizim.joinToString(", ") { it.ad.trim() }).append('\n')
        if (input.dosyaNo.isNotBlank()) sb.append("DOSYA : ").append(input.dosyaNo.trim()).append('\n')
        sb.append("KONU : ").append(input.konu.trim()).append("\n\n")
        sb.append(if (t.bicim == Bicim.BILGI_NOTU) "DURUM VE DEĞERLENDİRME :\n" else "DEĞERLENDİRME :\n").append(govde.ifBlank { "1. " }).append("\n\n")
        sb.append(if (t.bicim == Bicim.BILGI_NOTU) "YAPILACAKLAR VE SONUÇ :\n" else "SONUÇ :\n").append(sonuc).append("\n\n")
        sb.append("Tarih: ../../....\n")
        if (input.vekil.isNotBlank()) sb.append(input.vekil.trim().let { if (it.startsWith("Av.")) it else "Av. $it" }).append('\n')
        return sb.toString()
    }

    private fun partyLine(p: Party) = if (p.ekBilgi.isBlank()) p.ad.trim() else "${p.ad.trim()}, ${p.ekBilgi.trim()}"

    private companion object {
        val TR: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")
    }
}

/** Model çıktısındaki tekrarları temizler (küçük modellerde sık görülen döngüler). */
object Repetition {
    private val numbered = Regex("(?m)^\\s*(\\d+)[.)-]\\s+")

    /**
     * Aynı (ya da neredeyse aynı) paragrafları ve bir paragraf içinde art arda tekrarlanan cümleleri atar,
     * numaralı paragrafları yeniden numaralar. Benzerlik: kelime kümesi örtüşmesi ≥ %85.
     */
    fun dedupe(text: String): String {
        if (text.isBlank()) return text
        val paras = splitParagraphs(text)
        val kept = mutableListOf<String>()
        val seen = mutableListOf<Set<String>>()
        // Yalnızca bütün paragraflar numaralıysa yeniden numaralanır; aksi hâlde metnin kendi biçimi korunur
        // (ör. SONUÇ bölümündeki "Yukarıda arz ve izah edilen nedenlerle;" satırına numara eklenmez).
        val allNumbered = paras.all { numbered.containsMatchIn(it) }
        for (p in paras) {
            val body = dedupeSentences(numbered.replaceFirst(p, "").trim())
            if (body.isBlank()) continue
            val w = words(body)
            if (w.isNotEmpty() && seen.any { similar(it, w) }) continue
            seen += w
            kept += if (allNumbered) body else p.substring(0, p.length - p.trimStart().length) + numberPrefix(p) + body
        }
        return if (allNumbered) kept.mapIndexed { i, b -> "${i + 1}. $b" }.joinToString("\n") else kept.joinToString("\n")
    }

    private fun numberPrefix(p: String) = numbered.find(p)?.takeIf { it.range.first == 0 }?.value?.trimStart().orEmpty()

    private fun splitParagraphs(text: String): List<String> {
        val lines = text.lines()
        val out = mutableListOf<StringBuilder>()
        for (l in lines) {
            if (l.isBlank()) { out += StringBuilder(); continue }
            if (numbered.containsMatchIn(l) || out.isEmpty() || out.last().isEmpty()) out += StringBuilder(l)
            else out.last().append(' ').append(l.trim())
        }
        return out.map { it.toString() }.filter { it.isNotBlank() }
    }

    private fun dedupeSentences(p: String): String {
        val parts = Regex("(?<=[.!?])\\s+").split(p)
        val kept = mutableListOf<String>()
        val seen = mutableListOf<Set<String>>()
        for (s in parts) {
            val w = words(s)
            if (w.size >= 4 && seen.any { similar(it, w) }) continue
            if (w.isNotEmpty()) seen += w
            kept += s
        }
        return kept.joinToString(" ")
    }

    private fun words(s: String): Set<String> =
        Regex("[\\p{L}\\d\\[\\]_]+").findAll(s.lowercase(java.util.Locale.forLanguageTag("tr-TR"))).map { it.value }.filter { it.length > 1 }.toSet()

    private fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val inter = a.intersect(b).size.toDouble()
        return inter / minOf(a.size, b.size) >= 0.85 && inter / maxOf(a.size, b.size) >= 0.6
    }
}
