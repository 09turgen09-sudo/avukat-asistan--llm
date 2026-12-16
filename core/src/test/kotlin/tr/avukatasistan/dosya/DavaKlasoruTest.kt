package tr.avukatasistan.dosya

import tr.avukatasistan.mask.MaskingVault
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Kişiler ve olaylar UYDURMADIR. */
class DavaKlasoruTest {
    private val dava = """
        İSTANBUL ANADOLU 21. İŞ MAHKEMESİ HAKİMLİĞİNE
        DAVACI : Kadir BOZDOĞAN
        AÇIKLAMALAR:
        1. Müvekkil davalı şirkette 2016 yılından beri forklift operatörü olarak çalışmıştır.
        2. Müvekkilin iş sözleşmesi depo müdürü tarafından sözlü olarak ve gerekçe gösterilmeden feshedilmiştir.
        3. Müvekkil haftada altı gün sabah yedi buçuk ile akşam sekiz arasında çalışmış, fazla mesai ücreti ödenmemiştir.
        SONUÇ: Kıdem, ihbar ve fazla mesai alacaklarının davalıdan tahsiline karar verilmesini talep ederiz.
    """.trimIndent()

    private val cevap = """
        CEVAP DİLEKÇESİ
        1. Davacının iş sözleşmesi devamsızlık nedeniyle 4857 sayılı Kanun'un 25. maddesi uyarınca haklı nedenle feshedilmiştir.
        2. Davacı fazla mesai yapmamıştır; giriş çıkış kayıtları haftalık 45 saati aşmadığını göstermektedir.
        Sonuç olarak davanın reddine karar verilmesini talep ederiz.
    """.trimIndent()

    private val replik = """
        CEVABA CEVAP DİLEKÇESİ
        1. Müvekkil davalı şirkette 2016 yılından beri forklift operatörü olarak çalışmıştır.
        2. Müvekkilin iş sözleşmesi depo müdürü tarafından sözlü olarak, hiçbir gerekçe gösterilmeden ve yazılı bildirim yapılmadan feshedilmiştir.
        3. Davalının iddia ettiği devamsızlık tutanakları sonradan düzenlenmiş olup müvekkile hiç tebliğ edilmemiştir.
        4. Ayrıca müvekkilin son iki yıl yıllık izinleri kullandırılmamıştır.
        SONUÇ: Kıdem, ihbar ve fazla mesai alacaklarının davalıdan tahsiline karar verilmesini talep ederiz.
    """.trimIndent()

    @Test fun yalnizcaYeniVeDegismisKisimlarBulunur() {
        val p = YeniIddia.bul(replik, listOf(dava))
        val yeni = p.filter { it.durum == YeniIddia.Durum.YENI }.joinToString(" ") { it.metin }
        assertTrue("devamsızlık tutanakları sonradan düzenlenmiş" in yeni, p.toString())
        assertTrue("yıllık izinleri kullandırılmamıştır" in yeni)
        val degismis = p.filter { it.durum == YeniIddia.Durum.DEGISMIS }
        assertEquals(1, degismis.size, p.toString())
        assertTrue("yazılı bildirim yapılmadan" in degismis.single().metin)
        assertTrue("gerekçe gösterilmeden feshedilmiştir" in degismis.single().benzerOnceki!!)
        val eski = p.filter { it.durum == YeniIddia.Durum.ESKI }.joinToString(" ") { it.metin }
        assertTrue("forklift operatörü" in eski && "tahsiline karar" in eski)
        assertFalse("forklift" in yeni)
    }

    @Test fun dilekcelerimizKiyaslanir() {
        val ikinci = cevap
            .replace("haftalık 45 saati aşmadığını", "haftalık 45 saati hiçbir zaman aşmadığını")
            .replace("Sonuç olarak", "3. Davacının yıllık izinlerini kullandığı imzalı izin formlarıyla sabittir.\nSonuç olarak")
            .replace("CEVAP DİLEKÇESİ\n", "CEVAP DİLEKÇESİ\n")
            .replace("1. Davacının iş sözleşmesi devamsızlık nedeniyle 4857 sayılı Kanun'un 25. maddesi uyarınca haklı nedenle feshedilmiştir.\n", "")
        val b = DilekceKiyas.kiyasla(cevap, ikinci)
        assertTrue(b.any { it.tur == DilekceKiyas.Tur.CIKARILDI && "devamsızlık" in it.eski!! }, b.toString())
        assertTrue(b.any { it.tur == DilekceKiyas.Tur.EKLENDI && "izin formlarıyla" in it.yeni!! })
        val d = b.single { it.tur == DilekceKiyas.Tur.DEGISTI }
        assertEquals(listOf("hiçbir", "zaman"), d.kelimeler.filter { it.tur == DilekceKiyas.KelimeTur.EKLENDI }.map { it.metin })
    }

    /** Telefonda elle deneme için uydurma dosyalar (build/klasor-ornek). */
    @Test fun ornekDosyalarYazilir() {
        val dir = java.io.File("build/klasor-ornek").apply { mkdirs() }
        val cevap2 = cevap.replace("haftalık 45 saati aşmadığını", "haftalık 45 saati hiçbir zaman aşmadığını")
            .replace("Sonuç olarak", "3. Davacının yıllık izinlerini kullandığı imzalı izin formlarıyla sabittir.Ayrıca devamsızlık tutanakları usulüne uygun düzenlenmiş ve ve tebliğ edilmiştir.\n4. davacı vekili tazmniat talebinde haksızdır.\nSonuç olarak")
        listOf("k1-dava.docx" to dava, "k2-cevap.docx" to cevap, "k3-replik.docx" to replik, "k4-duplik.docx" to cevap2).forEach { (ad, m) ->
            java.io.File(dir, ad).writeBytes(tr.avukatasistan.export.DocxWriter.write(m))
        }
    }

    @Test fun devirNotuMaskeliVeYalnizcaYenileriIcerir() {
        val k = DavaKlasoru("k1", "Bozdoğan - işçilik", 1L, listOf(
            KlasorBelgesi("b1", "dava.pdf", Taraf.KARSI, BelgeTuru.DAVA, 1L, dava),
            KlasorBelgesi("b2", "cevap.docx", Taraf.BIZ, BelgeTuru.CEVAP, 2L, cevap),
            KlasorBelgesi("b3", "replik.udf", Taraf.KARSI, BelgeTuru.REPLIK, 3L, replik),
        ))
        val geri = DavaKlasoru.oku(DavaKlasoru.yaz(listOf(k))).single()
        assertEquals(k, geri)
        val b3 = geri.belgeler.last()
        val parcalar = YeniIddia.bul(b3.metin, geri.belgeler.filter { it.taraf == Taraf.KARSI && it.eklenme < b3.eklenme }.map { it.metin })
        val not = KlasorDevirNotu.yaz(geri, b3, parcalar, MaskingVault())
        assertTrue(not.gonderilebilir, not.sizintilar.toString())
        assertFalse("BOZDOĞAN" in not.metin)
        assertTrue("[Y1]" in not.metin && "devamsızlık tutanakları" in not.metin)
        // "Yeni ve değiştirilmiş" bölümünde eski iddia (forklift) yer almamalı.
        val yeniBolum = not.metin.substringAfter("## YENİ VE DEĞİŞTİRİLMİŞ").substringBefore("## BİZİM ÖNCEKİ")
        assertFalse("forklift" in yeniBolum)
        assertTrue("haklı nedenle feshedilmiştir" in not.metin.substringAfter("## BİZİM ÖNCEKİ"))
    }
}
