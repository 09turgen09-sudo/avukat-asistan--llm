package tr.avukatasistan.export

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Düz metinden basit bir DOCX üretir (Word, LibreOffice ve UYAP Editör'e aktarım için).
 * Harici kütüphane kullanmaz. Her satır bir paragraf olur; yazı tipi Times New Roman 12 punto.
 * Belge özelliklerine (yazar vb.) hiçbir bilgi yazılmaz.
 */
object DocxWriter {
    fun write(text: String, font: String = "Times New Roman", sizePt: Int = 12): ByteArray {
        val halfPts = sizePt * 2
        val paras = text.replace("\r\n", "\n").split('\n').joinToString("") { line ->
            val bold = baslikMi(line)
            val rPr = "<w:rPr><w:rFonts w:ascii=\"${esc(font)}\" w:hAnsi=\"${esc(font)}\" w:cs=\"${esc(font)}\"/>" +
                (if (bold) "<w:b/>" else "") + "<w:sz w:val=\"$halfPts\"/><w:szCs w:val=\"$halfPts\"/></w:rPr>"
            val jc = if (makamBasligiMi(line)) "<w:jc w:val=\"center\"/>" else "<w:jc w:val=\"both\"/>"
            "<w:p><w:pPr>$jc<w:spacing w:after=\"60\"/></w:pPr>" +
                (if (line.isEmpty()) "" else "<w:r>$rPr<w:t xml:space=\"preserve\">${esc(line)}</w:t></w:r>") + "</w:p>"
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$paras<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1418" w:right="1418" w:bottom="1418" w:left="1418" w:header="709" w:footer="709" w:gutter="0"/></w:sectPr></w:body></w:document>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, body) in listOf("[Content_Types].xml" to contentTypes, "_rels/.rels" to rels, "word/document.xml" to document)) {
                z.putNextEntry(ZipEntry(name).apply { time = 0L })
                z.write(body.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    /** Mahkeme ya da makam başlığı ("... HAKİMLİĞİNE"): ortalanır. UdfWriter da aynı kuralı kullanır. */
    fun makamBasligiMi(line: String): Boolean = line.trimEnd().let { it.endsWith("HAKİMLİĞİNE") || it.endsWith("BAŞKANLIĞINA") || it.endsWith("MÜDÜRLÜĞÜNE") }

    /** "DAVACI:" gibi büyük harfli başlık satırı: kalın yazılır. */
    fun baslikMi(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        val head = t.substringBefore(':').trim()
        return head.isNotEmpty() && head.length <= 30 && head == head.uppercase(java.util.Locale.forLanguageTag("tr-TR")) && head.any { it.isLetter() }
    }

    private fun esc(s: String) = buildString(s.length) {
        for (c in s) when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c == '\t' -> append(' ')
            c.code < 0x20 -> {}
            else -> append(c)
        }
    }
}
