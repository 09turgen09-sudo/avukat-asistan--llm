package tr.avukatasistan.workflow

import tr.avukatasistan.net.IctihatKaynagi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CevapDuzeniTest {
    private val not = IctihatKaynagi("Uygulama notu: Mirasın reddi", "…", IctihatKaynagi.Tur.NOT)
    private val madde = IctihatKaynagi("4721 sayılı Türk Medeni Kanunu madde 606", "…", IctihatKaynagi.Tur.MEVZUAT)
    private val karar = IctihatKaynagi("Yargıtay 7. Hukuk Dairesi, E. 2025/5146, T. 19.10.2026", "…", IctihatKaynagi.Tur.KARAR)
    private val ilgisiz = IctihatKaynagi("Yargıtay 10. Hukuk Dairesi, E. 2025/11424, T. 02.02.2026", "…", IctihatKaynagi.Tur.KARAR)
    private val hepsi = listOf(not, karar, ilgisiz, madde)

    @Test fun tekrarlarVeModelinDayanagiAtilir() {
        // Telefon testi Senaryo 6'nın kısaltılmışı: aynı cümleler üç bölümde tekrarlanıyordu.
        val ham = """
            Miras 3 ay içinde reddedilebilir (4721 sayılı Türk Medeni Kanunu madde 606). Ret sulh hukuk mahkemesine beyanla yapılır (Uygulama notu: Mirasın reddi).

            Şartlar ve süreler:
            Miras 3 ay içinde reddedilebilir (Uygulama notu: Mirasın reddi). Özel vekaletname gerekir (Yargıtay 7. Hukuk Dairesi, E. 2025/5146, T. 19.10.2026).

            Dayanaklar:
            Miras 3 ay içinde reddedilebilir (Uygulama notu: Mirasın reddi, 4721 sayılı Türk Medeni Kanunu madde 606).

            Sonuç:
            Ret sulh hukuk mahkemesine beyanla yapılır (Uygulama notu: Mirasın reddi).
        """.trimIndent()
        val d = CevapDuzeni.duzenle(ham, hepsi)
        assertEquals(1, Regex("3 ay içinde").findAll(d).count(), d)
        assertEquals(1, Regex("sulh hukuk").findAll(d).count(), d)
        assertFalse(d.contains("Sonuç:"), "İçi boşalan bölüm başlığı silinmeli: $d")
        assertTrue(d.contains("Şartlar ve süreler:\nÖzel vekaletname"), d)
        assertTrue(d.endsWith("Dayanak:\n• Uygulama notu: Mirasın reddi\n• Yargıtay 7. Hukuk Dairesi, E. 2025/5146, T. 19.10.2026\n• 4721 sayılı Türk Medeni Kanunu madde 606"), d)
        assertFalse(d.contains("2025/11424"), "Anılmayan karar Dayanak'a girmemeli")
    }

    @Test fun bosBolumSilinir() {
        val d = CevapDuzeni.duzenle("Sonuç:\nAçılabilir (md. 606).\n\nŞartlar ve süreler:\n\nDayanak:\nx", listOf(madde))
        assertFalse(d.contains("Şartlar ve süreler"), d)
    }

    @Test fun kisaltmalarCumleBolmez() {
        assertEquals(1, CevapDuzeni.cumlelereBol("Süre 2 yıldır (KTK md. 109). ").size)
        assertEquals(2, CevapDuzeni.cumlelereBol("Yargıtay 9. Hukuk Dairesi böyle der. Ayrıca E. 2026/1 sayılı karar da var.").size)
    }
}
