package tr.avukatasistan.llm

import tr.avukatasistan.mask.Detection
import tr.avukatasistan.mask.EntityType
import tr.avukatasistan.mask.MaskResult
import tr.avukatasistan.mask.MaskingVault

/**
 * Cihazdaki modele erişim. Android'de LiteRT-LM ile uygulanır (app/LiteRtLlm). Ağ kullanmaz.
 * Her çağrı bağımsızdır (önceki istemler hatırlanmaz).
 */
fun interface LocalLlm {
    fun generate(prompt: String): String

    /**
     * Akışlı üretim: [onPartial] her yeni parçada o ana kadarki TAM metinle çağrılır.
     * [maxOutputTokens] verilirse cevap bu kadar token ile sınırlanır.
     * Varsayılan uygulama akış desteklemeyen modeller içindir.
     */
    fun generate(prompt: String, maxOutputTokens: Int?, onPartial: (String) -> Unit): String =
        generate(prompt).also(onPartial)
}

/**
 * LLM ile ikinci kontrol: kuralların kaçırdığı kişisel verileri yakalamaya çalışır.
 *
 * Güvenlik ilkeleri:
 *  - LLM yalnızca maskeye EKLEME yapabilir; hiçbir maskeyi kaldıramaz.
 *  - LLM'in önerdiği metin maskelenmiş metinde birebir geçmiyorsa yok sayılır (uydurma koruması).
 *  - Model yalnızca cihazdaki [LocalLlm] üzerinden çağrılır.
 */
class SecondaryCheck(
    private val llm: LocalLlm,
    private val chunker: TextChunker = TextChunker(maxTokens = 1800),
) {
    data class Suggestion(val text: String, val type: EntityType)

    fun run(result: MaskResult): MaskResult {
        val suggestions = chunker.chunk(result.maskedText).flatMap { chunk ->
            parse(llm.generate(buildPrompt(chunk)))
        }
        return apply(result, suggestions)
    }

    fun buildPrompt(maskedChunk: String): String = """
Sen bir KVKK denetçisisin. Aşağıdaki hukuki metinde kişisel veriler köşeli parantezli etiketlerle ([KISI_1], [TCKN_1], [ADRES_1] gibi) maskelendi.
Görevin: metinde HÂLÂ AÇIKTA kalan kişisel verileri bulmak. Bunlar: gerçek kişi adları, adresler, telefon, e-posta, kimlik/vergi/hesap numaraları, plaka, doğum tarihi, sağlık ve ceza bilgisi gibi özel nitelikli veriler, kişiyi tanıtan diğer bilgiler.
Kurallar:
- Köşeli parantezli etiketleri ASLA listeleme.
- Mahkeme, kurum, kanun adlarını ve madde numaralarını listeleme.
- Her bulguyu metindeki yazılışıyla BİREBİR kopyala.
- Sadece JSON dizisi döndür, açıklama yazma. Bulgu yoksa [] döndür.
Biçim: [{"metin": "...", "tur": "KISI|ADRES|TELEFON|EPOSTA|TCKN|NUMARA|PLAKA|DIGER"}]

METİN:
<<<
$maskedChunk
>>>
""".trimIndent()

    fun parse(response: String): List<Suggestion> {
        val item = Regex("\\{[^{}]*\\}")
        val metin = Regex("\"metin\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val tur = Regex("\"tur\"\\s*:\\s*\"([A-Za-z_]+)\"")
        return item.findAll(response).mapNotNull { m ->
            val t = metin.find(m.value)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: return@mapNotNull null
            val type = tur.find(m.value)?.groupValues?.get(1)?.let { EntityType.fromTag(it) } ?: EntityType.DIGER
            Suggestion(t, type)
        }.toList()
    }

    fun apply(result: MaskResult, suggestions: List<Suggestion>): MaskResult {
        val text = result.maskedText
        val placeholders = MaskingVault.PLACEHOLDER.findAll(text).map { it.range }.toList()
        val spans = mutableListOf<Detection>()
        for (s in suggestions) {
            if (s.text.length < 2 || MaskingVault.PLACEHOLDER.containsMatchIn(s.text)) continue
            var i = text.indexOf(s.text)
            while (i >= 0) {
                val end = i + s.text.length
                val wordStart = i == 0 || !text[i - 1].isLetterOrDigit()
                val insidePh = placeholders.any { i < it.last + 1 && it.first < end }
                if (wordStart && !insidePh && spans.none { i < it.end && it.start < end }) {
                    spans += Detection(i, end, s.type, s.text, "llm-ikinci-kontrol", 0)
                }
                i = text.indexOf(s.text, end)
            }
        }
        if (spans.isEmpty()) return result
        spans.sortBy { it.start }
        val sb = StringBuilder()
        var pos = 0
        for (d in spans) {
            sb.append(text, pos, d.start).append(result.vault.placeholderFor(d.type, d.text))
            pos = d.end
        }
        sb.append(text, pos, text.length)
        return MaskResult(sb.toString(), result.detections + spans, result.vault)
    }

    private fun unescape(s: String) = s.replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\")
}
