package tr.avukatasistan.export

import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.extract.DocumentFormat
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UdfWriterTest {
    private val dilekce = """
        ANKARA NÖBETÇİ İŞ MAHKEMESİ HAKİMLİĞİNE

        DAVACI: [uydurma] Deniz Yılmaz
        KONU: Kıdem ve ihbar tazminatı & fazla çalışma <alacağı> "talebi"

        AÇIKLAMALAR:
        1. Müvekkil işçi, ücreti üç aydır ödenmediği için iş sözleşmesini 4857 sayılı Kanun m.24/II-e uyarınca feshetmiştir.
        2. Şık karakterler: ğüşıöç ĞÜŞİÖÇ — “tırnak” ]]> sonu.

        SONUÇ VE İSTEM: Davanın kabulüne karar verilmesini saygıyla arz ederiz.
    """.trimIndent()

    private fun girdiler(udf: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(udf)).use { z ->
            while (true) { val e = z.nextEntry ?: break; out[e.name] = z.readBytes().toString(Charsets.UTF_8) }
        }
        return out
    }

    @Test fun uygulamaninUdfOkuyucusuAyniMetniGeriOkur() {
        val udf = UdfWriter.write(dilekce)
        // Dış araçlarla (UYAP Editör, udfpdf) elle kontrol için örnek dosya.
        java.io.File("build/ornek-dilekce.udf").writeBytes(udf)
        val doc = DocumentExtractor().extract(udf)
        assertEquals(DocumentFormat.UDF, doc.format)
        assertTrue(doc.warnings.isEmpty(), doc.warnings.toString())
        dilekce.lines().filter { it.isNotBlank() }.forEach { assertTrue(it in doc.text, "eksik satır: $it") }
    }

    @Test fun yapiUyapBiciminde() {
        val g = girdiler(UdfWriter.write(dilekce))
        assertEquals(listOf("content.xml"), g.keys.toList())
        val xml = g.getValue("content.xml")
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" ?>\n<template format_id=\"1.8\" >"))
        assertTrue("<pageFormat mediaSizeName=\"1\"" in xml)
        assertTrue("<elements resolver=\"hvl-default\" >" in xml)
        // Makam başlığı ortalı, başlık satırı kalın, gövde iki yana yaslı.
        assertTrue(Regex("<paragraph Alignment=\"1\"[^>]*><content [^>]*startOffset=\"0\"").containsMatchIn(xml))
        assertTrue(Regex("<content [^>]*bold=\"true\"").containsMatchIn(xml))
        assertTrue("<paragraph Alignment=\"3\"" in xml)
        assertTrue("&amp;" !in xml.substringAfter("CDATA[").substringBefore("]]></content>").take(5))
    }

    @Test fun konumlarBosluksuzVeArtarakIlerler() {
        val xml = girdiler(UdfWriter.write("A\n\nÇok güzel")).getValue("content.xml")
        val konumlar = Regex("startOffset=\"(\\d+)\" length=\"(\\d+)\"").findAll(xml).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
        assertEquals(listOf(0 to 2, 2 to 1, 3 to 10), konumlar)
    }

    @Test fun emojiVeDenetimKarakteriAtilir() {
        val doc = DocumentExtractor().extract(UdfWriter.write("Merhaba 😀 dünya\u0007"))
        assertEquals("Merhaba  dünya", doc.text.trim())
    }
}
