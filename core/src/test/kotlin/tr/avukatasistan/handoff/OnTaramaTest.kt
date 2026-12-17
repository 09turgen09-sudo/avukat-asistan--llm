package tr.avukatasistan.handoff

import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.net.AramaSonucu
import tr.avukatasistan.net.KararOzet
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnTaramaTest {
    private val belge = """
ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA
DAVACI : Mehmet Can Yıldırım
DAVALI : Sağlık Bakanlığı
KONU : Kınama cezasının iptali. Savunma alınmadan ceza verilmiştir.
""".trimIndent()

    private val model = "## OLAYLAR\n- ceza verildi\n## UYUŞMAZLIK NOKTALARI\n- Savunma alınmadan ceza verilebilir mi?\n## ANAHTAR KAVRAMLAR\ndisiplin cezası, savunma hakkı, kınama, memur, sicil"

    @Test fun queriesRunAndDecisionsAreAppendedBeforeMaskingLine() {
        val r = MaskingEngine().mask(belge)
        val not = DevirNotuYazici.yaz(r.maskedText, model, DevirGirdisi(Urun.IDARI_IPTAL), r.vault, r.countsByType())
        val q = OnTarama.sorgular(not.metin)
        assertEquals(listOf("disiplin cezası", "savunma hakkı", "kınama", "memur", "sicil"), q)
        val calisan = mutableListOf<String>()
        val sonuc = OnTarama.calistir(q) { s ->
            calisan += s
            if (s == "kınama") throw IOException("Sunucu HTTP 502 döndürdü")
            AramaSonucu(
                listOf(
                    KararOzet("1", "12. Daire", "2021/1234", "2022/567", "03.05.2022", "DANISTAYKARAR"),
                    KararOzet("2", "Ankara BAM 3. Hukuk Dairesi", "2023/9", "2023/10", "01.01.2023", "ISTINAFHUKUK"),
                    KararOzet("3", "Hukuk Genel Kurulu", "2019/1", "2020/2", "02.02.2020", "YARGITAYKARARI"),
                ),
                120,
            )
        }
        assertEquals(4, calisan.size, "en fazla 4 sorgu")
        val son = OnTarama.ekle(not, sonuc, r.vault)
        val t = son.metin
        println(t)
        assertTrue(son.gonderilebilir, son.sizintilar.toString())
        assertTrue(t.contains("- Danıştay 12. Daire · E.2021/1234 · K.2022/567 · 03.05.2022"))
        assertTrue(t.contains("- Yargıtay Hukuk Genel Kurulu · E.2019/1 · K.2020/2 · 02.02.2020"))
        assertFalse(t.contains("2023/9"), "BAM künyesi maskeleme kuralına takılır, nota girmemeli")
        assertTrue(t.contains("künye kişisel veri kontrolünü geçmediği için eklenmedi"))
        assertTrue(t.contains("### \"kınama\": sorgu çalışmadı"))
        assertTrue(t.indexOf(OnTarama.BASLIK) < t.indexOf("## MASKELEME:"))
        assertTrue(t.trimEnd().endsWith("## SIZINTI KONTROLÜ: geçti"))
        assertEquals(1, Regex("SIZINTI KONTROLÜ").findAll(t).count())
        assertTrue(t.contains("her durumda kendin, bağımsız olarak yap"))
    }
}

class OnTaramaSorguTest {
    @Test fun sorguTirnaklanirVeBozukTarihElenir() {
        kotlin.test.assertEquals("\"fazla mesai ücreti\"", OnTarama.sorguMetni("fazla mesai ücreti"))
        kotlin.test.assertEquals("kınama", OnTarama.sorguMetni("kınama"))
        kotlin.test.assertEquals("\"a b\" AND c", OnTarama.sorguMetni("\"a b\" AND c"))
        kotlin.test.assertFalse(OnTarama.tarihMakul("21.09.6006", 2026))
        kotlin.test.assertTrue(OnTarama.tarihMakul("15.10.2026", 2026))
        kotlin.test.assertEquals("danistay", OnTarama.mahkeme("YARGI KOLU: İdari yargı\n"))
        kotlin.test.assertEquals("yargitay", OnTarama.mahkeme("YARGI KOLU: Hukuk (özel hukuk) yargısı\n"))
    }
}
