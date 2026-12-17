package tr.avukatasistan.workflow

import tr.avukatasistan.net.IctihatKaynagi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KaynakPlaniTest {
    @Test fun ciktiAyristirilir() {
        val p = KaynakPlani.coz("ARAMA: iki haklı ihtar tahliye\nMADDE: 6098/352, 6098 sayılı TBK/315")
        assertEquals("iki haklı ihtar tahliye", p.arama)
        assertEquals(listOf("6098" to "352", "6098" to "315"), p.maddeler)
    }

    @Test fun kisiselVeriVeRakamAtilir() {
        val p = KaynakPlani.coz("**ARAMA:** [KISI_1] 12345678950 kıdem tazminatı, \"ücret\"\nMADDE:")
        assertEquals("kıdem tazminatı ücret", p.arama)
        assertTrue(p.maddeler.isEmpty())
    }

    @Test fun genisletmeKisalir() {
        assertEquals(listOf("a1b ikb ucb", "a1b ikb", "a1b"), KaynakPlani.genisletmeler("a1b ikb ucb"))
        assertEquals(listOf("\"iki haklı ihtar\" tahliye", "\"iki haklı ihtar\""), KaynakPlani.genisletmeler("\"iki haklı ihtar\" tahliye").take(2))
    }

    @Test fun konuEslesir() {
        // Telefon testi 2026-12-17: bu iki soru tabloda yoktu ya da yanlış maddeye gidiyordu.
        assertEquals("Muris muvazaası", KaynakPlani.konu("Miras bırakan babamız evini mirasçılardan mal kaçırmak için satış gibi gösterip başkasına devretti, tapu iptali ve tescil davası açabilir miyiz?")?.ad)
        val z = KaynakPlani.konu("Trafik kazasında aracımda oluşan değer kaybını sigorta şirketinden hangi süre içinde isteyebilirim, zamanaşımı ne kadardır?")
        assertEquals("Trafik kazasında zamanaşımı", z?.ad)
        assertTrue("2918" to "109" in z!!.maddeler)
        assertEquals("Trafik kazası değer kaybı", KaynakPlani.konu("Kazada aracımda değer kaybı oluştu, nasıl hesaplanır?")?.ad)
        assertEquals("Ücreti ödenmeyen işçinin feshi", KaynakPlani.konu("Müvekkilimin maaşı 3 aydır ödenmiyor. Kıdem alabilir mi?")?.ad)
        assertEquals("İki haklı ihtar", KaynakPlani.konu("Kiracı kirayı ödemedi, iki ayrı yazılı ihtar çektik")?.ad)
        assertEquals("Ayıplı araç", KaynakPlani.konu("Sıfır km aracı 10 kez arıza nedeniyle servise götürdü")?.ad)
        assertEquals("Boşanmada tazminat", KaynakPlani.konu("Boşanma davasında manevi tazminat isteyebilir mi?")?.ad)
        assertEquals(null, KaynakPlani.konu("Şirket ortaklığından çıkma nasıl olur?"))
    }

    @Test fun puanSoruKelimeleriniSayar() {
        assertEquals(3, KaynakPlani.puan("Ücretin ödenmemesi haklı fesih sebebidir.", "Maaşı ödenmiyor, ücreti yok, fesih"))
    }

    @Test fun ilgisizMaddeElenir() {
        val m = IctihatKaynagi("6098 sayılı Türk Borçlar Kanunu madde 352", "Kiracı … iki haklı ihtarda bulunulmasına sebep olmuşsa …", IctihatKaynagi.Tur.MEVZUAT)
        assertTrue(KaynakPlani.maddeIlgili(m, "iki haklı ihtar tahliye"))
        assertFalse(KaynakPlani.maddeIlgili(m, "kıdem tazminatı"))
    }
}
