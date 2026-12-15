package tr.avukatasistan.mask

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetectorsTest {
    private val engine = MaskingEngine()

    private fun found(text: String, type: EntityType): List<String> =
        engine.detect(text).filter { it.type == type }.map { it.text }

    private fun assertFound(text: String, type: EntityType, expected: String) {
        val f = found(text, type)
        assertTrue(f.any { it == expected }, "Beklenen $type '$expected' bulunamadı. Bulunanlar: ${engine.detect(text)}")
    }

    private fun assertNothing(text: String) {
        val d = engine.detect(text)
        assertTrue(d.isEmpty(), "Hiçbir şey bulunmamalıydı ama bulundu: $d")
    }

    @Test fun tckn() {
        assertFound("TC: 12345678950 numaralı", EntityType.TCKN, "12345678950")
        assertFound("kimlik no 123 456 789 50", EntityType.TCKN, "123 456 789 50")
        // Kontrol hanesi yanlış ama bağlam var → yine maskelenir.
        assertFound("T.C. Kimlik No: 12345678951", EntityType.TCKN, "12345678951")
        // Bağlamsız ve geçersiz 11 hane de sızmasın: NUMARA olarak maskelenir.
        assertFound("referans 12345678951", EntityType.NUMARA, "12345678951")
    }

    @Test fun vkn() {
        assertFound("Vergi No: 9876543217", EntityType.VKN, "9876543217")
        assertFound("VKN 1111111111", EntityType.VKN, "1111111111")
    }

    @Test fun iban() {
        assertFound("IBAN: TR18 0006 2001 1900 0006 6723 15 hesabı", EntityType.IBAN, "TR18 0006 2001 1900 0006 6723 15")
        assertFound("tr180006200119000006672315", EntityType.IBAN, "tr180006200119000006672315")
    }

    @Test fun phone() {
        for (p in listOf("0532 123 45 67", "+90 532 123 45 67", "(0216) 555 12 34", "05321234567", "0 (532) 123-45-67", "0850 222 33 44")) {
            assertFound("Tel: $p.", EntityType.TELEFON, p)
        }
    }

    @Test fun email() = assertFound("e-posta: ayse.yilmaz@ornek.com.tr adresine", EntityType.EPOSTA, "ayse.yilmaz@ornek.com.tr")

    @Test fun plate() {
        assertFound("34 ABC 123 plakalı", EntityType.PLAKA, "34 ABC 123")
        assertFound("06A1234 plakalı", EntityType.PLAKA, "06A1234")
        assertFound("35 KL 4567 plakalı", EntityType.PLAKA, "35 KL 4567")
        assertTrue(found("10 TL 500 ödendi", EntityType.PLAKA).isEmpty())
    }

    @Test fun caseNumbers() {
        assertFound("ESAS NO: 2024/1234", EntityType.DOSYA_NO, "2024/1234")
        assertFound("2023/5678 E. sayılı", EntityType.DOSYA_NO, "2023/5678")
        assertFound("2024/99 K. sayılı kararı", EntityType.DOSYA_NO, "2024/99")
        assertFound("Soruşturma No: 2024/45678", EntityType.DOSYA_NO, "2024/45678")
        assertFound("E: 2022/12 K: 2023/7", EntityType.DOSYA_NO, "2023/7")
        assertFound("2024/321 Talimat", EntityType.DOSYA_NO, "2024/321")
    }

    @Test fun birthDate() {
        assertFound("05.03.1985 doğumlu", EntityType.DOGUM_TARIHI, "05.03.1985")
        assertFound("Doğum Tarihi: 1/2/1990", EntityType.DOGUM_TARIHI, "1/2/1990")
        // Sıradan tarihler maskelenmez (dava tarihleri gerekli).
        assertTrue(found("15.12.2026 tarihli dilekçe", EntityType.DOGUM_TARIHI).isEmpty())
    }

    @Test fun cardNumber() = assertFound("kart 4532 0151 1283 0366 ile", EntityType.KREDI_KARTI, "4532 0151 1283 0366")

    @Test fun address() {
        assertFound(
            "Adres: Caferağa Mahallesi Moda Caddesi No: 12 Daire: 5 Kadıköy/İSTANBUL",
            EntityType.ADRES,
            "Caferağa Mahallesi Moda Caddesi No: 12 Daire: 5 Kadıköy/İSTANBUL",
        )
        val unlabeled = "davalı, Kızılay Mah. Atatürk Blv. No:15/3 Çankaya/ANKARA adresinde oturmaktadır."
        assertFound(unlabeled, EntityType.ADRES, "Kızılay Mah. Atatürk Blv. No:15/3 Çankaya/ANKARA")
        assertFound("1453. Sokak No: 7 Bornova/İzmir", EntityType.ADRES, "1453. Sokak No: 7 Bornova/İzmir")
    }

    @Test fun names() {
        assertFound("DAVACI: Gülizar TOPRAKLI", EntityType.KISI, "Gülizar TOPRAKLI")
        assertFound("Av. Zerrin Ekinci tarafından", EntityType.KISI, "Zerrin Ekinci")
        assertFound("toplantıya Mehmet Ali Öztürk katıldı", EntityType.KISI, "Mehmet Ali Öztürk")
        assertFound("Tanık olarak Feride Yılmaz dinlendi", EntityType.KISI, "Feride Yılmaz")
        assertFound("ve Gülnihal Şahin ile görüştü", EntityType.KISI, "Gülnihal Şahin") // ad sözlükte yok, soyad var
        assertFound("Hasan oğlu Veli", EntityType.KISI, "Hasan")
        assertFound("Kemal Bey toplantıdaydı", EntityType.KISI, "Kemal")
        // Yayılma: soyadı tek başına ve ekli kullanım.
        val t = "Davacı Gülizar TOPRAKLI dava açmıştır. TOPRAKLI'nın zararı büyüktür."
        assertEquals(2, found(t, EntityType.KISI).size, "Bulunanlar: ${engine.detect(t)}")
    }

    @Test fun companies() {
        assertFound("DAVALI: Deniz Yapı İnşaat Ticaret Ltd. Şti. (VKN", EntityType.SIRKET, "Deniz Yapı İnşaat Ticaret Ltd. Şti.")
        assertFound("Örnek Gıda Sanayi A.Ş. aleyhine", EntityType.SIRKET, "Örnek Gıda Sanayi A.Ş.")
    }

    @Test fun labeledFields() {
        assertFound("Baba Adı: Rüstem", EntityType.KISI, "Rüstem")
        assertFound("Seri No: A12B34567", EntityType.NUMARA, "A12B34567")
    }

    @Test fun knownEntities() {
        val e = MaskingEngine(MaskingConfig(knownEntities = mapOf("Zümrüt Ankaralı" to EntityType.KISI)))
        assertTrue(e.detect("zümrüt ankaralı ile görüşüldü").any { it.type == EntityType.KISI })
    }

    @Test fun legalTextStaysReadable() {
        // Kanun, mahkeme, kurum adları ve tutarlar maskelenmemeli.
        assertNothing("6100 sayılı Hukuk Muhakemeleri Kanunu'nun 119. maddesi uyarınca")
        assertNothing("Yargıtay Hukuk Genel Kurulu kararında belirtildiği üzere")
        assertNothing("Asliye Hukuk Mahkemesi'ne 1.250.000,00 TL değerli dava açılmıştır.")
        assertNothing("15.12.2026 tarihinde duruşma yapılmıştır.")
    }
}
