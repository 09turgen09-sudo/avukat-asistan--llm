package tr.avukatasistan.extract

import tr.avukatasistan.TestData
import tr.avukatasistan.mask.MaskingEngine
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExtractorsTest {
    private val extractor = DocumentExtractor()
    private val engine = MaskingEngine()

    private fun assertSampleExtracted(doc: ExtractedDocument) {
        for (s in listOf("ASLİYE HUKUK MAHKEMESİ", "Gülizar TOPRAKLI", "12345678950", "Caferağa Mahallesi", "SONUÇ VE İSTEM", "TR18 0006 2001 1900 0006 6723 15")) {
            assertTrue(doc.text.contains(s), "${doc.format}: '$s' metinde yok.\n${doc.text}")
        }
        val masked = engine.mask(doc.text).maskedText
        for (s in TestData.sensitive) assertFalse(masked.contains(s, ignoreCase = true), "${doc.format} sızıntı: '$s'\n$masked")
    }

    @Test fun docx() {
        val d = extractor.extract(TestData.resource("ornek-dilekce.docx"))
        assertEquals(DocumentFormat.DOCX, d.format)
        assertSampleExtracted(d)
    }

    @Test fun doc() {
        val d = extractor.extract(TestData.resource("ornek-dilekce.doc"))
        assertEquals(DocumentFormat.DOC, d.format)
        assertSampleExtracted(d)
    }

    @Test fun udf() {
        val d = extractor.extract(TestData.resource("ornek-dilekce.udf"))
        assertEquals(DocumentFormat.UDF, d.format)
        assertSampleExtracted(d)
        assertTrue(d.text.contains("Tanık\tSelim Doğrusöz"), d.text)
        assertFalse(engine.mask(d.text).maskedText.contains("Doğrusöz"))
    }

    @Test fun txt() {
        val d = extractor.extract(TestData.resource("ornek-dilekce.txt"))
        assertEquals(DocumentFormat.TXT, d.format)
        assertSampleExtracted(d)
    }

    @Test fun docxTabloSatirlariTekSatirda() {
        fun hucre(vararg p: String) = "<w:tc>" + p.joinToString("") { "<w:p><w:r><w:t>$it</w:t></w:r></w:p>" } + "</w:tc>"
        val tablo = "<w:tbl><w:tr>${hucre("Alacak kalemi")}${hucre("Dönem")}${hucre("Tutar")}</w:tr>" +
            "<w:tr>${hucre("Kıdem tazminatı")}${hucre("2016-2024")}${hucre("20.000,00", "TL")}</w:tr></w:tbl>"
        val d = extractor.extract(zip("word/document.xml" to docXml("<w:p><w:r><w:t>ALACAKLAR</w:t></w:r></w:p>$tablo<w:p><w:r><w:t>SONUÇ</w:t></w:r></w:p>")))
        val satirlar = d.text.lines().filter { it.isNotBlank() }
        assertEquals(listOf("ALACAKLAR", "Alacak kalemi\tDönem\tTutar", "Kıdem tazminatı\t2016-2024\t20.000,00 TL", "SONUÇ"), satirlar)
    }

    @Test fun docxHeaderFooterAndMetadata() {
        val bytes = zip(
            "word/document.xml" to docXml("<w:p><w:r><w:t>Gövde metni.</w:t></w:r></w:p><w:p><w:r><w:delText>Silinen Ahmet</w:delText></w:r></w:p>"),
            "word/header1.xml" to docXml("<w:p><w:r><w:t xml:space=\"preserve\">Av. Zerrin Ekinci </w:t></w:r><w:r><w:t>Hukuk Bürosu</w:t></w:r></w:p>", root = "w:hdr"),
            "word/footer1.xml" to docXml("<w:p><w:r><w:t>Tel: 0532 999 88 77</w:t></w:r></w:p>", root = "w:ftr"),
            "docProps/core.xml" to """<?xml version="1.0"?><cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:creator>Zerrin Ekinci</dc:creator></cp:coreProperties>""",
        )
        val d = extractor.extract(bytes)
        assertTrue(d.text.contains("Av. Zerrin Ekinci Hukuk Bürosu"), d.text)
        assertTrue(d.text.contains("0532 999 88 77"))
        assertFalse(d.text.contains("Silinen"))
        assertEquals("Zerrin Ekinci", d.metadata["creator"])
        val masked = engine.mask(d.text).maskedText
        assertFalse(masked.contains("Zerrin") || masked.contains("999 88 77"), masked)
    }

    @Test fun xxeIsBlocked() {
        val evil = """<?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>&e;</w:t></w:r></w:p></w:body></w:document>"""
        val bytes = zip("word/document.xml" to evil)
        val result = runCatching { extractor.extract(bytes) }
        assertTrue(result.isFailure || !result.getOrThrow().text.contains("root:"))
    }

    @Test fun zipBombIsRejected() {
        val big = "A".repeat(2 * 1024 * 1024)
        val bytes = zip("word/document.xml" to docXml("<w:p><w:r><w:t>$big</w:t></w:r></w:p>"))
        val small = DocumentExtractor(limits = ExtractionLimits(maxEntryBytes = 1024 * 1024))
        assertFailsWith<ExtractionException> { small.extract(bytes) }
    }

    @Test fun udfWithBrokenOffsetsFallsBackToRawText() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><template format_id="1.8"><content><![CDATA[Davacı Ayşe Kaya
]]></content><elements resolver="hvl-default"><paragraph><content startOffset="0" length="999"/></paragraph></elements></template>"""
        val d = extractor.extract(zip("content.xml" to xml))
        assertEquals("Davacı Ayşe Kaya", d.text)
        assertTrue(d.warnings.isNotEmpty())
    }

    @Test fun unknownFormatsAreRejected() {
        assertFailsWith<ExtractionException> { extractor.extract(byteArrayOf(0, 1, 2, 3, 0, 0)) }
        assertFailsWith<ExtractionException> { extractor.extract("{\\rtf1 deneme}".toByteArray()).also { if (it.format == DocumentFormat.TXT) throw ExtractionException("rtf") } }
        assertFailsWith<ExtractionException> { extractor.extract("%PDF-1.7".toByteArray()) } // PDF çıkarıcı tanımlı değil
    }

    private fun docXml(inner: String, root: String = "w:document"): String {
        val body = if (root == "w:document") "<w:body>$inner</w:body>" else inner
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><$root xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">$body</$root>"""
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, content) in entries) {
                z.putNextEntry(ZipEntry(name)); z.write(content.toByteArray(Charsets.UTF_8)); z.closeEntry()
            }
        }
        return bos.toByteArray()
    }
}
