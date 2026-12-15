package tr.avukatasistan.export

import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.extract.DocumentFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocxWriterTest {
    @Test fun roundTrip() {
        val text = "İSTANBUL 5. ASLİYE HUKUK MAHKEMESİ HAKİMLİĞİNE\n\nDAVACI : Gülizar Topraklı & Ortakları <test>\nAÇIKLAMALAR :\n1. Şöyle ki \"ğüşıöç\"."
        val bytes = DocxWriter.write(text)
        val doc = DocumentExtractor().extract(bytes)
        assertEquals(DocumentFormat.DOCX, doc.format)
        assertTrue(doc.text.contains("Gülizar Topraklı & Ortakları <test>"), doc.text)
        assertTrue(doc.text.contains("1. Şöyle ki \"ğüşıöç\"."))
        assertTrue(doc.metadata.isEmpty())
    }
}
