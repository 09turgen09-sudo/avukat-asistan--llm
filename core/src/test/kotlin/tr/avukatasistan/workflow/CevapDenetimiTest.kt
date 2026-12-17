package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.net.IctihatKaynagi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CevapDenetimiTest {
    private val kaynaklar = listOf(
        IctihatKaynagi("Yargıtay 3. Hukuk Dairesi, E. 2024/2951, K. 2025/3118, T. 28.05.2025", "İki haklı ihtar …", IctihatKaynagi.Tur.KARAR),
        IctihatKaynagi("6098 sayılı Türk Borçlar Kanunu madde 352", "Kiracı …", IctihatKaynagi.Tur.MEVZUAT),
    )

    @Test fun sahteEtiketlerSilinirGercekleriKalir() {
        val vault = MaskingEngine().mask("Davacı Ayşe Kaya").vault
        val gercek = vault.entries().keys.first()
        val d = CevapDenetimi.denetle("[KISI_4] Tahliye istenebilir. $gercek davacıdır. [ADRES_2] Süre bir aydır.", vault, emptyList(), 1)
        assertEquals("Tahliye istenebilir. $gercek davacıdır. Süre bir aydır.", d.metin)
    }

    @Test fun kaynaktaOlmayanNumaraUyarilir() {
        val d = CevapDenetimi.denetle(
            "1) SONUÇ: Evet.\nDAYANAK: 6098 sayılı TBK m.352\nKARAR: Yargıtay 3. HD E. 2024/2951 K. 2025/3118 ve E. 2019/1234",
            MaskingVault(), kaynaklar, 1,
        )
        assertEquals(1, d.uyarilar.size)
        assertTrue(d.uyarilar.single().contains("2019/1234"))
    }

    @Test fun kaynakNumarasiKunyeyleDegisir() {
        val d = CevapDenetimi.denetle("Tahliye istenebilir ([K1]; KAYNAK 2).", MaskingVault(), kaynaklar, 1)
        assertEquals("Tahliye istenebilir (Yargıtay 3. Hukuk Dairesi, E. 2024/2951, K. 2025/3118, T. 28.05.2025; 6098 sayılı Türk Borçlar Kanunu madde 352).", d.metin)
        assertTrue(d.uyarilar.isEmpty())
    }

    @Test fun birdenCokKaynakNumarasiCevrilir() {
        // Telefon testi: "(KAYNAK 1, 4)" çevrilince ", 4" artığı kalıyordu.
        val d = CevapDenetimi.denetle("Tahliye istenebilir (KAYNAK 1, 2). Süre kısadır (KAYNAK 2 ve 9).", MaskingVault(), kaynaklar, 1)
        assertEquals(
            "Tahliye istenebilir (Yargıtay 3. Hukuk Dairesi, E. 2024/2951, K. 2025/3118, T. 28.05.2025; 6098 sayılı Türk Borçlar Kanunu madde 352). " +
                "Süre kısadır (6098 sayılı Türk Borçlar Kanunu madde 352).",
            d.metin,
        )
    }

    @Test fun tekrarlananSatirlarAtilir() {
        val satir = "Ayıp oranında bedelden indirim isteme hakkı vardır (6098 sayılı Türk Borçlar Kanunu madde 352)."
        val d = CevapDenetimi.denetle("$satir\n$satir\nİkinci hüküm farklıdır ve tekrar değildir.\n$satir", MaskingVault(), kaynaklar, 1)
        assertEquals("$satir\nİkinci hüküm farklıdır ve tekrar değildir.", d.metin)
        assertTrue(d.uyarilar.single().contains("2 tekrar satır"))
    }

    @Test fun kunyeYinelemeleriTemizlenir() {
        val k = "Yargıtay 3. Hukuk Dairesi, E. 2024/2951, K. 2025/3118, T. 28.05.2025"
        val d = CevapDenetimi.denetle(
            "Açılabilir (6098 sayılı Türk Borçlar Kanunu madde 352, MADDE 352).\nDayanak:\n$k, $k",
            MaskingVault(), kaynaklar, 1,
        )
        assertEquals("Açılabilir (6098 sayılı Türk Borçlar Kanunu madde 352).\nDayanak:\n$k", d.metin)
    }

    @Test fun kaynaktaOlmayanKanunUyarilir() {
        val d = CevapDenetimi.denetle("DAYANAK: 4857 sayılı İş Kanunu", MaskingVault(), kaynaklar, 1)
        assertTrue(d.uyarilar.single().contains("4857 sayılı"))
    }

    @Test fun kaynaksizNumaraUyarilir() {
        val d = CevapDenetimi.denetle("Yargıtay 9. HD 2020/5555 E.", MaskingVault(), emptyList(), 1)
        assertTrue(d.uyarilar.single().startsWith("Kaynak verilmeden"))
    }

    @Test fun atlananSoruUyarilir() {
        val d = CevapDenetimi.denetle("1) SONUÇ: Evet.\nDAYANAK: kaynaklarda yok", MaskingVault(), kaynaklar, 2)
        assertTrue(d.uyarilar.single().contains("2 sorudan 1"))
        assertFalse(CevapDenetimi.denetle("1) Evet.\n2) Bir ay.", MaskingVault(), kaynaklar, 2).uyarilar.any { it.contains("sorudan") })
    }
}
