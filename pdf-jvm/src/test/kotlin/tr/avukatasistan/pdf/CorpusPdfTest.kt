package tr.avukatasistan.pdf

import tr.avukatasistan.audit.MaskAudit
import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.mask.MaskingEngine
import kotlin.test.Test
import kotlin.test.assertTrue

/** Uydurma PDF'ler (testdata/sahte-belgeler): PDF'ten çıkarılan metin de sızıntısız maskelenmeli. */
class CorpusPdfTest {
    private val extractor = DocumentExtractor(pdf = PdfBoxExtractor())
    private fun res(name: String) = javaClass.getResourceAsStream("/sahte-belgeler/$name")!!.readBytes()

    @Test fun textPdfsHaveNoLeaks() {
        for (d in listOf("01-ortakligin-giderilmesi-uzun", "03-sikayet-dilekcesi-ceza", "06-trafik-kazasi-bilirkisi")) {
            val doc = extractor.extract(res("$d.pdf"))
            assertTrue(!doc.needsOcr, "$d metin katmanlı olmalı")
            val r = MaskAudit().audit(MaskingEngine().mask(doc.text).maskedText, MaskAudit.parseExpected(String(res("$d.beklenen.tsv"))))
            println("$d (PDF, ${doc.pageCount} sayfa): ${r.summary()}")
            assertTrue(r.leaks.isEmpty() && r.overMasked.isEmpty(), "$d: ${r.summary()}\n${r.details(true)}")
        }
    }

    @Test fun scannedPdfNeedsOcr() {
        val doc = extractor.extract(res("04-ihtarname-taranmis.pdf"))
        assertTrue(doc.needsOcr, "Taranmış PDF'te metin katmanı olmamalı: ${doc.text.take(100)}")
    }
}
