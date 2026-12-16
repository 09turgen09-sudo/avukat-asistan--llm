package tr.avukatasistan.extract

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * DOCX (Office Open XML) metin çıkarma. Harici kütüphane kullanmaz.
 * Gövde, üst/alt bilgi, dipnot, sonnot ve yorumlar dahil edilir; çünkü isim/adres sıklıkla
 * antet ve altbilgide bulunur ve maskelenmesi gerekir.
 */
class DocxExtractor(private val limits: ExtractionLimits = ExtractionLimits()) {

    fun extract(bytes: ByteArray): ExtractedDocument {
        val parts = SafeZip.read(bytes, limits) { name ->
            name == "word/document.xml" || name == "docProps/core.xml" ||
                Regex("word/(header|footer)\\d*\\.xml").matches(name) ||
                name == "word/footnotes.xml" || name == "word/endnotes.xml" || name == "word/comments.xml"
        }
        val body = parts["word/document.xml"] ?: throw ExtractionException("DOCX içinde word/document.xml yok")
        val warnings = mutableListOf<String>()

        val sb = StringBuilder()
        fun section(title: String, names: List<String>) {
            val texts = names.mapNotNull { parts[it] }.map { parse(it, warnings) }.filter { it.isNotBlank() }
            if (texts.isNotEmpty()) {
                sb.append("\n\n[").append(title).append("]\n")
                texts.forEach { sb.append(it).append('\n') }
            }
        }
        val headers = parts.keys.filter { it.startsWith("word/header") }.sorted()
        val footers = parts.keys.filter { it.startsWith("word/footer") }.sorted()
        section("Üst bilgi", headers)
        sb.append(parse(body, warnings))
        section("Alt bilgi", footers)
        section("Dipnotlar", listOf("word/footnotes.xml"))
        section("Sonnotlar", listOf("word/endnotes.xml"))
        section("Yorumlar", listOf("word/comments.xml"))

        val meta = parts["docProps/core.xml"]?.let { coreProps(it) } ?: emptyMap()
        if (meta.isNotEmpty()) warnings += "Belge özelliklerinde yazar bilgisi var (metne dahil edilmedi): ${meta.keys.joinToString()}"
        return ExtractedDocument(DocumentFormat.DOCX, normalizeText(sb.toString()), warnings.distinct(), metadata = meta)
    }

    private fun parse(xml: ByteArray, warnings: MutableList<String>): String {
        val h = object : DefaultHandler() {
            val sb = StringBuilder()
            var inText = false
            var skipDepth = 0
            // Tablo hücresindeyken paragraf sonu yeni satır değil boşluk olur; hücre sonu sekme, tablo satırı sonu
            // yeni satır. Önceden her hücre ayrı satıra düşüyordu ("Alacak kalemi\n\tDönem\n\tTutar").
            var cellDepth = 0
            fun kirp() { while (sb.isNotEmpty() && (sb.last() == ' ' || sb.last() == '\t')) sb.setLength(sb.length - 1) }
            override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes?) {
                when (localName) {
                    "t" -> inText = true
                    "delText", "instrText" -> {
                        skipDepth++
                        if (localName == "delText") warnings += "Belgede silinmiş izlenen değişiklik var (metne dahil edilmedi)"
                    }
                    "tab" -> sb.append('\t')
                    "br", "cr" -> sb.append(if (cellDepth > 0) ' ' else '\n')
                    "noBreakHyphen" -> sb.append('-')
                    "tc" -> cellDepth++
                }
            }
            override fun endElement(uri: String?, localName: String, qName: String?) {
                when (localName) {
                    "t" -> inText = false
                    "delText", "instrText" -> skipDepth--
                    "p" -> if (cellDepth > 0) { if (sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ') } else sb.append('\n')
                    "tc" -> { kirp(); sb.append('\t'); cellDepth-- }
                    "tr" -> { kirp(); sb.append('\n') }
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText && skipDepth == 0) sb.append(ch, start, length)
            }
        }
        SafeXml.parse(xml, h)
        return h.sb.toString()
    }

    private fun coreProps(xml: ByteArray): Map<String, String> {
        val wanted = setOf("creator", "lastModifiedBy", "title", "subject", "description", "keywords")
        val out = LinkedHashMap<String, String>()
        val h = object : DefaultHandler() {
            var cur: String? = null
            val sb = StringBuilder()
            override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes?) {
                cur = if (localName in wanted) localName else null; sb.setLength(0)
            }
            override fun endElement(uri: String?, localName: String, qName: String?) {
                if (cur != null && sb.isNotBlank()) out[cur!!] = sb.toString().trim()
                cur = null
            }
            override fun characters(ch: CharArray, start: Int, length: Int) { if (cur != null) sb.append(ch, start, length) }
        }
        SafeXml.parse(xml, h)
        return out
    }
}
