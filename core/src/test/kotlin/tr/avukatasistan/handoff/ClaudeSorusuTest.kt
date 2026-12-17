package tr.avukatasistan.handoff

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClaudeSorusuTest {
    @Test fun soruVeBecereVarBaglamKisaltilir() {
        val n = ClaudeSorusu.yaz("[KISI_1] kefil olduğu kredi için bankaya karşı ne kadar sorumlu?", "x".repeat(ClaudeSorusu.BAGLAM_SINIRI + 50), "dosya.pdf")
        assertTrue(n.startsWith(ClaudeSorusu.BASLIK))
        assertTrue(n.contains("turkish-legal-research"))
        assertTrue(n.contains("SORU:\n[KISI_1] kefil"))
        assertTrue(n.contains("DOSYA (dosya.pdf)"))
        assertTrue(n.contains("kısaltıldı"))
    }

    @Test fun baglamsizSorudaDosyaBolumuYok() {
        assertFalse(ClaudeSorusu.yaz("İdari para cezasına itiraz süresi?").contains("DOSYA"))
    }

    @Test fun takipSorusundaKonusmaSondanSigdirilir() {
        val uzun = "a".repeat(3990)
        val gecmis = listOf(true to "İLK $uzun") + List(3) { false to "ORTA $uzun" } +
            listOf(true to "Kefalet sınırı nedir?", false to "Sonuç: kefil yazılı limitle sorumludur.")
        val n = ClaudeSorusu.yaz("Peki eş rızası gerekir mi?", gecmis = gecmis)
        assertTrue(n.contains("Avukat: Kefalet sınırı nedir?") && n.contains("Cevap: Sonuç: kefil"))
        assertFalse(n.contains("İLK"))
        assertTrue(n.contains("ORTA"))
        assertTrue(n.indexOf("ÖNCEKİ KONUŞMA") < n.indexOf("SORU:\nPeki"))
    }
}
