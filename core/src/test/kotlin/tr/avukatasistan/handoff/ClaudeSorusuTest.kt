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
}
