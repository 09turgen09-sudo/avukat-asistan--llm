package tr.avukatasistan.workflow

import tr.avukatasistan.llm.LocalLlm
import tr.avukatasistan.llm.TextChunker
import tr.avukatasistan.mask.MaskingVault

/** Özet biçimi. */
enum class SummaryStyle(val ad: String) {
    KISA("Kısa özet (5-8 madde)"),
    DETAYLI("Ayrıntılı özet (taraflar, olaylar, talepler, deliller, süreler)"),
    /** Claude devir notunun model bölümü (sabit başlıklar). Bkz. [tr.avukatasistan.handoff.DevirNotuYazici]. */
    DEVIR("Claude devir notu (olaylar, iddialar, gerekçe, uyuşmazlık noktaları)"),
}

/** Uzun işlerde arayüze ilerleme bildirimi. */
data class Progress(val step: Int, val total: Int, val label: String, val partial: String = "")

/**
 * Maskelenmiş metni cihazdaki modelle özetler.
 *
 * Metin 4.096 token bağlamına sığmazsa parçalara bölünür: önce her parça ayrı özetlenir (map),
 * sonra parça özetleri tek özette birleştirilir (reduce). Model yalnızca MASKELİ metni görür;
 * gerçek değerler ekranda gösterilirken [MaskingVault.unmask] ile geri konur.
 */
class Summarizer(
    private val llm: LocalLlm,
    private val chunker: TextChunker = TextChunker(maxTokens = 2400),
    private val mapOutputTokens: Int = 400,
    private val reduceOutputTokens: Int = 700,
) {
    fun summarize(
        maskedText: String,
        style: SummaryStyle = SummaryStyle.DETAYLI,
        onProgress: (Progress) -> Unit = {},
    ): String {
        val chunks = chunker.chunk(maskedText).filter { it.isNotBlank() }
        require(chunks.isNotEmpty()) { "Özetlenecek metin boş" }
        if (chunks.size == 1) {
            onProgress(Progress(1, 1, "Özet yazılıyor"))
            return llm.generate(Prompts.summary(chunks[0], style), outTokens(style)) {
                onProgress(Progress(1, 1, "Özet yazılıyor", it))
            }.trim()
        }
        val total = chunks.size + 1
        val partials = chunks.mapIndexed { i, c ->
            val label = "Bölüm ${i + 1}/${chunks.size} okunuyor"
            onProgress(Progress(i + 1, total, label))
            llm.generate(Prompts.partialSummary(c, i + 1, chunks.size), mapOutputTokens) {
                onProgress(Progress(i + 1, total, label, it))
            }.trim()
        }
        return reduce(partials, style, total, onProgress, depth = 0)
    }

    /** Devir notunun altı başlığı daha uzun çıktı ister (2400 + istem + 900 < 4096). */
    private fun outTokens(style: SummaryStyle) = if (style == SummaryStyle.DEVIR) reduceOutputTokens + 200 else reduceOutputTokens

    private fun reduce(partials: List<String>, style: SummaryStyle, total: Int, onProgress: (Progress) -> Unit, depth: Int): String {
        // Parça özetleri de sığmıyorsa önce kendi aralarında birleştirilir.
        val joined = partials.mapIndexed { i, p -> "### Bölüm ${i + 1}\n$p" }.joinToString("\n\n")
        val groups = chunker.chunk(joined)
        if (groups.size > 1 && depth < 3) {
            val merged = groups.map { g -> llm.generate(Prompts.partialSummary(g, 0, 0), mapOutputTokens) { }.trim() }
            return reduce(merged, style, total, onProgress, depth + 1)
        }
        onProgress(Progress(total, total, "Bölüm özetleri birleştiriliyor"))
        return llm.generate(Prompts.mergeSummaries(groups.first(), style), outTokens(style)) {
            onProgress(Progress(total, total, "Bölüm özetleri birleştiriliyor", it))
        }.trim()
    }
}

/** Model çıktısındaki yer tutucuların kasada olup olmadığını denetler. */
object PlaceholderCheck {
    /** Model uydurmuş olabilir: metinde geçen ama kasada karşılığı olmayan yer tutucular. */
    fun unknown(text: String, vault: MaskingVault): List<String> {
        val known = vault.entries().keys
        return MaskingVault.PLACEHOLDER.findAll(text).map { it.value }.filter { it !in known }.distinct().toList()
    }

    /** Modelin açtığı boşluklar ("[Yıl]", "[Tarih]"): köşeli parantezli ama etiket olmayan ifadeler. */
    fun blanks(text: String): List<String> =
        Regex("\\[([^\\]\\n]{1,40})]").findAll(text).map { it.value }.filterNot { MaskingVault.PLACEHOLDER.matches(it) }.distinct().toList()

    /** [unknown] ve [blanks] birlikte: kullanıcıya gösterilecek tek uyarı listesi. */
    fun problems(text: String, vault: MaskingVault): List<String> = (unknown(text, vault) + blanks(text)).distinct()
}
