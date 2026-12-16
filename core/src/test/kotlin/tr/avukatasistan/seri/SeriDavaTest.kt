package tr.avukatasistan.seri

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tüm kişiler, numaralar ve adresler UYDURMADIR. */
class SeriDavaTest {
    private fun dava(ad: String, tckn: String, adres: String, ekParagraf: String = "", tarih: String = "10.11.2026") = """
        ANKARA NÖBETÇİ İDARE MAHKEMESİ BAŞKANLIĞINA

        DAVACI       : $ad (T.C. Kimlik No: $tckn)
        ADRES        : $adres
        VEKİLİ       : Av. Deniz ÖRNEKOĞLU, Kızılay Mah. Örnek Sok. No: 5 Çankaya/ANKARA
        DAVALI       : Örnek Bakanlığı - ANKARA
        KONU         : 01.10.2026 tarihli ve 2026/45 sayılı genelgenin müvekkile uygulanmasına ilişkin işlemin iptali istemidir.

        AÇIKLAMALAR  :
        1. Müvekkil, davalı idarede memur olarak görev yapmaktadır. Davalı idare tarafından tesis edilen işlemle
        müvekkilin ek ödemesi kesilmiştir.
        2. Söz konusu işlem hukuka aykırıdır. Anayasa'nın 128. maddesi uyarınca memurların malî hakları kanunla düzenlenir.$ekParagraf
        3. Açıklanan nedenlerle işlemin iptaline karar verilmesi gerekmektedir.

        SONUÇ VE İSTEM: Dava konusu işlemin yürütmesinin durdurulmasına ve iptaline karar verilmesini saygıyla arz ederiz.
        $tarih
        Davacı Vekili Av. Deniz ÖRNEKOĞLU
    """.trimIndent()

    private val ornek = dava("Ahmet YILMAZ", "10000000146", "Atatürk Mah. Gül Sok. No: 3 Keçiören/ANKARA")
    private val yeni = dava("Zeynep KARACA", "12345678950", "Bahçelievler Mah. Lale Cad. No: 17/2\nYenimahalle/ANKARA", tarih = "24.11.2026")
    private val farkli = dava("Mehmet DEMİR", "11111111110", "Esat Mah. No: 1 Çankaya/ANKARA",
        ekParagraf = "\n2/a. Ayrıca müvekkil 2025 yılında sağlık sorunları nedeniyle izinli olduğundan farklı bir hesaplama yapılmalıdır.")

    private val cevap = """
        ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA

        DOSYA NO     : 2026/1234 E.
        DAVACI       : AHMET YILMAZ
        VEKİLİ       : Av. Deniz ÖRNEKOĞLU
        DAVALI       : Örnek Bakanlığı
        KONU         : Davaya cevaplarımızın sunulmasıdır.

        AÇIKLAMALAR  :
        1. Davacı Ahmet YILMAZ (T.C. 10000000146) tarafından açılan davada, işlem 657 sayılı Kanun'a uygundur.
        2. Davacının Atatürk Mah. Gül Sok. No: 3 Keçiören/ANKARA adresine tebligat yapılmıştır.
        SONUÇ: Davanın reddine karar verilmesini arz ederiz.
    """.trimIndent()

    @Test fun davaciBilgileriCekilir() {
        val a = AlanCikarici.cikar(yeni)
        assertEquals("Zeynep KARACA", a[Alan.AD])
        assertEquals("12345678950", a[Alan.TCKN])
        assertEquals("Bahçelievler Mah. Lale Cad. No: 17/2 Yenimahalle/ANKARA", a[Alan.ADRES])
        assertEquals("Av. Deniz ÖRNEKOĞLU", a[Alan.VEKIL]?.substringBefore(","))
        assertEquals("ANKARA NÖBETÇİ İDARE MAHKEMESİ BAŞKANLIĞINA", a[Alan.MAHKEME])
        assertEquals("2026/1234", AlanCikarici.cikar(cevap)[Alan.ESAS])
    }

    @Test fun yalnizcaDavacisiFarkliDilekceAyniSayilir() {
        val k = Kiyaslayici.kiyasla(ornek, AlanCikarici.cikar(ornek), yeni, AlanCikarici.cikar(yeni))
        assertEquals(Kiyas.Durum.AYNI, k.durum, k.farklar.toString())
        assertEquals(1.0, k.benzerlik, 0.0001)
    }

    @Test fun ekParagrafFarkOlarakGosterilir() {
        val k = Kiyaslayici.kiyasla(ornek, AlanCikarici.cikar(ornek), farkli, AlanCikarici.cikar(farkli))
        assertTrue(k.durum != Kiyas.Durum.AYNI)
        assertEquals(1, k.farklar.size, k.farklar.toString())
        assertTrue(k.farklar.single().yeni.joinToString(" ").contains("sağlık sorunları"))
        assertTrue(k.farklar.single().ornek.isEmpty())
    }

    @Test fun cokFarkliDilekceFarkliSayilir() {
        val baska = "İSTANBUL 1. İŞ MAHKEMESİ HAKİMLİĞİNE\n\nDAVACI : Ali VELİ\n\nKıdem tazminatı alacağının tahsili istemidir. Müvekkil işçi olarak çalışmıştır. Ücreti ödenmemiştir."
        assertEquals(Kiyas.Durum.FARKLI, Kiyaslayici.kiyasla(ornek, AlanCikarici.cikar(ornek), baska, AlanCikarici.cikar(baska)).durum)
    }

    @Test fun sablonOlusturulurVeDoldurulur() {
        val ornekAlan = AlanCikarici.cikar(ornek) + (Alan.ESAS to "2026/1234") + (Alan.MAHKEME to "ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA")
        val s = SablonMotoru.olustur(cevap, ornekAlan)
        assertEquals(2, s.bulunan[Alan.AD]) // "AHMET YILMAZ" ve "Ahmet YILMAZ"
        assertEquals(1, s.bulunan[Alan.TCKN])
        assertEquals(1, s.bulunan[Alan.ADRES])
        assertTrue("⟦AD:B⟧" in s.metin && "⟦AD⟧" in s.metin)

        val yeniAlan = AlanCikarici.cikar(yeni) + (Alan.ESAS to "2026/1301") + (Alan.MAHKEME to "ANKARA 5. İDARE MAHKEMESİ BAŞKANLIĞINA")
        val d = SablonMotoru.doldur(s.metin, yeniAlan, ornekAlan)
        assertTrue(d.eksik.isEmpty())
        assertTrue("DAVACI       : ZEYNEP KARACA" in d.metin, d.metin)
        assertTrue("Davacı Zeynep KARACA (T.C. 12345678950)" in d.metin)
        assertTrue("Bahçelievler Mah. Lale Cad. No: 17/2 Yenimahalle/ANKARA adresine" in d.metin)
        assertTrue("2026/1301 E." in d.metin && "ANKARA 5. İDARE MAHKEMESİ BAŞKANLIĞINA" in d.metin)
        assertFalse("YILMAZ" in d.metin || "10000000146" in d.metin || "Keçiören" in d.metin)
        assertTrue(d.eskiKalanlar.isEmpty(), d.eskiKalanlar.toString())
    }

    @Test fun seriKaydedilirVeTopluIslenir() {
        val ornekAlan = SeriKaydi.ornekAlanlari(ornek, cevap)
        // Mahkeme ve esas no cevaptan, davacı bilgileri dava dilekçesinden.
        assertEquals("ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA", ornekAlan[Alan.MAHKEME])
        assertEquals("2026/1234", ornekAlan[Alan.ESAS])
        assertEquals("Ahmet YILMAZ", ornekAlan[Alan.AD])
        val (seri, bulunan) = SeriKaydi.kur("Ek ödeme kesintisi", ornek, cevap, ornekAlan, 1L)
        assertEquals(1, bulunan[Alan.MAHKEME])
        val geri = SeriKaydi.oku(SeriKaydi.yaz(listOf(seri))).single()
        assertEquals(seri, geri)

        val r1 = SeriSonuc.isle(geri, "zeynep.pdf", yeni)
        assertEquals(Kiyas.Durum.AYNI, r1.kiyas.durum)
        // Dava dilekçesi nöbetçi mahkemeye yazılmış ve esas no yok: ikisi elle girilmeli.
        assertEquals(setOf(Alan.MAHKEME, Alan.ESAS), r1.doldurma.eksik.toSet())
        assertFalse(r1.hazir)
        val r1b = r1.guncelle(geri, Alan.ESAS, "2026/1301").guncelle(geri, Alan.MAHKEME, "ANKARA 5. İDARE MAHKEMESİ BAŞKANLIĞINA")
        assertTrue(r1b.hazir)
        assertTrue("2026/1301 E." in r1b.doldurma.metin && "ANKARA 5. İDARE" in r1b.doldurma.metin)

        val r2 = SeriSonuc.isle(geri, "mehmet.pdf", farkli, mapOf(Alan.ESAS to "2026/1400", Alan.MAHKEME to "ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA"))
        assertEquals(Kiyas.Durum.KUCUK_FARK, r2.kiyas.durum)
        assertFalse(r2.hazir)
        assertTrue(r2.copy(onaylandi = true).hazir)
    }

    /** Telefonda elle deneme için uydurma dosyalar (build/seri-ornek). */
    @Test fun ornekDosyalarYazilir() {
        val dir = java.io.File("build/seri-ornek").apply { mkdirs() }
        java.io.File(dir, "01-ornek-dava-yilmaz.docx").writeBytes(tr.avukatasistan.export.DocxWriter.write(ornek))
        java.io.File(dir, "02-cevap-yilmaz.docx").writeBytes(tr.avukatasistan.export.DocxWriter.write(cevap))
        java.io.File(dir, "03-dava-karaca.docx").writeBytes(tr.avukatasistan.export.DocxWriter.write(yeni))
        java.io.File(dir, "04-dava-demir.docx").writeBytes(tr.avukatasistan.export.DocxWriter.write(farkli))
        java.io.File(dir, "05-dava-ozturk.udf").writeBytes(tr.avukatasistan.export.UdfWriter.write(dava("Elif ÖZTÜRK", "10000000078", "Kavaklıdere Mah. Esat Cad. No: 9 Çankaya/ANKARA")))
        assertTrue(dir.listFiles()!!.size >= 5)
    }

    @Test fun eksikBilgiVeEskiDavacidanKalanlarBildirilir() {
        val ornekAlan = AlanCikarici.cikar(ornek)
        val s = SablonMotoru.olustur(cevap + "\nNot: YILMAZ ayrıca dilekçe vermiştir.", ornekAlan)
        val d = SablonMotoru.doldur(s.metin, mapOf(Alan.AD to "Zeynep KARACA"), ornekAlan)
        assertTrue(Alan.TCKN in d.eksik && Alan.ADRES in d.eksik)
        assertEquals(listOf("YILMAZ"), d.eskiKalanlar)
    }
}
