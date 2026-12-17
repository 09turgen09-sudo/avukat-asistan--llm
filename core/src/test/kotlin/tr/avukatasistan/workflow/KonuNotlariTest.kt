package tr.avukatasistan.workflow

import tr.avukatasistan.net.IctihatKaynagi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KonuNotlariTest {
    @Test fun herKonununNotuVar() {
        val adlar = KaynakPlani.KONULAR.map { it.ad }.toSet()
        assertEquals(adlar, KonuNotlari.adlar, "Konu tablosu ile notlar aynı konuları kapsamalı")
    }

    @Test fun notlardaKararNumarasiYok() {
        // Esas/karar numaraları yalnızca Kendi Yargı'dan gelmeli; nota elle numara yazılmaz.
        KonuNotlari.adlar.forEach { ad ->
            assertTrue(!Regex("\\b(19|20)\\d{2}/\\d{1,6}\\b").containsMatchIn(KonuNotlari.not(ad)!!), ad)
        }
    }

    @Test fun yeniKonularEslesir() {
        assertEquals("Mirasın reddi", KaynakPlani.konu("Babam borçlarıyla öldü, mirası reddetmek için ne kadar sürem var?")?.ad)
        assertEquals("Ortaklığın giderilmesi", KaynakPlani.konu("Hisseli tapudaki tarlanın satışını nasıl isteriz?")?.ad)
        assertEquals("HAGB", KaynakPlani.konu("Müvekkile HAGB verilebilir mi?")?.ad)
        assertEquals("İdari dava süresi", KaynakPlani.konu("Disiplin cezasına karşı iptal davası açma süresi kaç gün?")?.ad)
    }

    @Test fun notOnceKanunSonaVeButceKorunur() {
        val not = IctihatKaynagi("Uygulama notu: X", "N".repeat(1300), IctihatKaynagi.Tur.NOT)
        val karar = IctihatKaynagi("Yargıtay 1. HD, E. 2026/1", "K".repeat(1800), IctihatKaynagi.Tur.KARAR)
        val madde = IctihatKaynagi("6098 sayılı TBK madde 19", "M".repeat(900), IctihatKaynagi.Tur.MEVZUAT)
        val sirali = ChatPrompt.sirala(listOf(madde, karar, not))
        assertEquals(listOf(IctihatKaynagi.Tur.NOT, IctihatKaynagi.Tur.KARAR, IctihatKaynagi.Tur.MEVZUAT), sirali.map { it.tur })
        val istem = ChatPrompt.build("", null, emptyList(), "soru?", sirali)
        assertTrue("N".repeat(1300) in istem, "Not kesilmemeli")
        assertTrue("M".repeat(900) in istem, "Madde kesilmemeli")
        assertTrue("UYGULAMA NOTU" in istem)
    }
}
