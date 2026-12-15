package tr.avukatasistan.extract

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * UYAP UDF metin çıkarma.
 *
 * UDF bir zip dosyasıdır; içindeki `content.xml` şöyledir:
 * ```
 * <template format_id="1.8">
 *   <content><![CDATA[ belgenin tüm düz metni ]]></content>
 *   <properties>...</properties>
 *   <elements resolver="hvl-default">
 *     <paragraph ...><content startOffset="0" length="12"/>...</paragraph>
 *     <table><row><cell><paragraph>...</paragraph></cell></row></table>
 *   </elements>
 * </template>
 * ```
 * Paragraflar CDATA metnine konum (startOffset/length) ile başvurur. Önce paragraf yapısından
 * metin kurulur; yapı yoksa ya da bozuksa CDATA metni olduğu gibi kullanılır.
 */
class UdfExtractor(private val limits: ExtractionLimits = ExtractionLimits()) {

    fun extract(bytes: ByteArray): ExtractedDocument {
        val parts = SafeZip.read(bytes, limits) { it == "content.xml" }
        val xml = parts["content.xml"] ?: throw ExtractionException("UDF içinde content.xml yok")
        val h = Handler()
        SafeXml.parse(xml, h, namespaceAware = false)
        if (!h.sawTemplate) throw ExtractionException("UDF content.xml beklenen <template> yapısında değil")

        val raw = h.content.toString()
        val warnings = mutableListOf<String>()
        val structured = h.out.toString()
        fun visible(s: String) = s.count { !it.isWhitespace() }
        // Paragraf yapısı metnin bir kısmını atlıyorsa (ör. bilinmeyen öğe) hiçbir metin kaybolmasın diye ham metne dön.
        val text = if (h.badOffsets == 0 && structured.isNotBlank() && visible(structured) >= visible(raw) * 0.98) {
            structured
        } else {
            if (h.badOffsets > 0) warnings += "UDF paragraf konumları metinle uyuşmuyor; ham metin kullanıldı"
            else if (structured.isNotBlank()) warnings += "UDF yapısı metnin tamamını kapsamıyor; ham metin kullanıldı"
            raw
        }
        return ExtractedDocument(DocumentFormat.UDF, normalizeText(text), warnings)
    }

    private class Handler : DefaultHandler() {
        var sawTemplate = false
        val content = StringBuilder()
        val out = StringBuilder()
        var badOffsets = 0
        private var inRootContent = false
        private var inElements = false
        private var depth = 0

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            depth++
            when {
                qName == "template" -> sawTemplate = true
                qName == "content" && depth == 2 -> inRootContent = true
                qName == "elements" -> inElements = true
                inElements && qName in setOf("content", "field", "space", "tab", "hyperlink") -> {
                    val s = attributes.getValue("startOffset")?.toIntOrNull()
                    val l = attributes.getValue("length")?.toIntOrNull()
                    if (s != null && l != null) {
                        if (s < 0 || l < 0 || s + l > content.length) {
                            badOffsets++
                        } else {
                            out.append(content, s, s + l)
                        }
                    }
                }
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            when {
                qName == "content" && depth == 2 -> inRootContent = false
                qName == "elements" -> inElements = false
                inElements && qName == "paragraph" -> if (out.isEmpty() || out.last() != '\n') out.append('\n')
                inElements && qName == "cell" -> { if (out.isNotEmpty() && out.last() == '\n') out.setLength(out.length - 1); out.append('\t') }
                inElements && qName == "row" -> out.append('\n')
            }
            depth--
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inRootContent) content.append(ch, start, length)
        }
    }
}
