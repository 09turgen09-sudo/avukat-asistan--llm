package tr.avukatasistan.pdf

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.extract.DocumentFormat
import tr.avukatasistan.mask.MaskingEngine
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PdfBoxExtractorTest {
    private val extractor = DocumentExtractor(pdf = PdfBoxExtractor())

    @Test fun textPdfIsExtractedAndMasked() {
        val bytes = javaClass.getResourceAsStream("/fixtures/ornek-dilekce.pdf")!!.readBytes()
        val d = extractor.extract(bytes)
        assertEquals(DocumentFormat.PDF, d.format)
        assertFalse(d.needsOcr)
        for (s in listOf("ASLİYE HUKUK MAHKEMESİ", "Gülizar TOPRAKLI", "12345678950", "Caferağa Mahallesi")) {
            assertTrue(d.text.contains(s), "'$s' yok:\n${d.text}")
        }
        val masked = MaskingEngine().mask(d.text).maskedText
        for (s in listOf("Gülizar", "TOPRAKLI", "12345678950", "Caferağa", "0532 123 45 67", "Ayşe Kaya", "34 ABC 123", "2024/1234")) {
            assertFalse(masked.contains(s, ignoreCase = true), "Sızıntı '$s':\n$masked")
        }
    }

    @Test fun scannedPdfIsFlaggedForOcr() {
        val bos = ByteArrayOutputStream()
        PDDocument().use { it.addPage(PDPage()); it.save(bos) }
        val d = extractor.extract(bos.toByteArray())
        assertTrue(d.needsOcr)
        assertEquals(1, d.pageCount)
    }
}
