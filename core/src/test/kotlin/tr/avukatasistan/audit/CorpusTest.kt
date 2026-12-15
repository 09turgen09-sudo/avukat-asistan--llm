package tr.avukatasistan.audit

import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.mask.MaskingEngine
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Uydurma test belgeleriyle (testdata/sahte-belgeler) maskeleme ölçümü.
 * Her belgede bilinen hassas değerlerin HİÇBİRİ maskeli metinde kalmamalı; anlam için gereken
 * ifadeler (mahkeme, tutar, kanun maddesi) açık kalmalı.
 */
class CorpusTest {
    private fun res(name: String): ByteArray? = javaClass.getResourceAsStream("/sahte-belgeler/$name")?.readBytes()

    private val docs = listOf(
        "01-ortakligin-giderilmesi-uzun", "02-is-davasi-kidem-ihbar", "03-sikayet-dilekcesi-ceza",
        "04-ihtarname-taranmis", "05-kira-tahliye-ayni-soyad", "06-trafik-kazasi-bilirkisi", "07-bosanma-velayet-kor",
    )

    private fun expected(d: String) = MaskAudit.parseExpected(String(res("$d.beklenen.tsv")!!, Charsets.UTF_8))

    @Test fun plainTextHasNoLeaks() {
        val sb = StringBuilder()
        var leaks = 0
        var over = 0
        for (d in docs) {
            val text = String(res("$d.txt")!!, Charsets.UTF_8)
            val r = MaskAudit().audit(MaskingEngine().mask(text).maskedText, expected(d))
            sb.append("$d: ${r.summary()}\n${r.details(showValues = true)}")
            leaks += r.leaks.size
            over += r.overMasked.size
        }
        println(sb)
        assertTrue(leaks == 0, "Kaçan değer var:\n$sb")
        assertTrue(over == 0, "Gereksiz maskelenen ifade var:\n$sb")
    }

    @Test fun docxRenditionsHaveNoLeaks() {
        for (d in docs) {
            val bytes = res("$d.docx") ?: continue
            val doc = DocumentExtractor().extract(bytes)
            val r = MaskAudit().audit(MaskingEngine().mask(doc.text).maskedText, expected(d))
            assertTrue(r.leaks.isEmpty(), "$d (DOCX): ${r.summary()}\n${r.details(true)}")
            assertTrue(doc.metadata.values.none { it.isNotBlank() && !it.contains("python-docx") }, "Belge özelliklerinde ad olmamalı: ${doc.metadata}")
        }
    }
}
