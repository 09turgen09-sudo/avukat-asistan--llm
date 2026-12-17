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

    @Test fun tabloDisiTestSorulariArtikEslesir() {
        // 2026-12-17 telefon testinde tablo dışı kalan ve zayıf cevaplanan sorular.
        assertEquals("Komşu ağacının dalları", KaynakPlani.konu("Komşunun ağacının dalları bahçeme sarkıyor, kesebilir miyim?")?.ad)
        assertEquals("Limited şirket müdürünün sorumluluğu", KaynakPlani.konu("Limited şirket müdürü şirkete verdiği zarardan şahsen sorumlu mu?")?.ad)
        assertEquals("Limited şirketin kamu borcu", KaynakPlani.konu("Limited şirketin vergi borcu için müdüre ödeme emri gönderildi, ne yapabiliriz?")?.ad)
        assertEquals("İzinsiz alt kira", KaynakPlani.konu("Kiracım evimi izinsiz başkasına kiraya vermiş, tahliye isteyebilir miyim?")?.ad)
        assertEquals("Kiralananı yeni edinen", KaynakPlani.konu("Evi yeni aldım, oğlumun ihtiyacı için kiracıyı nasıl çıkarırım?")?.ad)
        assertEquals("Zina nedeniyle boşanma", KaynakPlani.konu("Eşim beni aldattı, boşanma davası için süre var mı?")?.ad)
        assertEquals("Şikayet süresi", KaynakPlani.konu("Hakaret suçunda şikayet süresi ne kadar?")?.ad)
        assertEquals("Tutuklamaya itiraz", KaynakPlani.konu("Müvekkil tutuklandı, itiraz süresi kaç gün?")?.ad)
        assertEquals("Karşılıksız çek", KaynakPlani.konu("Karşılıksız çek için ne ceza verilir?")?.ad)
        assertEquals("Hizmet tespiti", KaynakPlani.konu("İşveren sigortamı yatırmadı, ne yapabilirim?")?.ad)
        assertEquals("Destekten yoksun kalma", KaynakPlani.konu("Eşi trafik kazasında öldü, hangi tazminatları isteyebilir?")?.ad)
        assertTrue(KonuNotlari.not("İzinsiz alt kira")!!.startsWith("Kısa cevap: Evet"))
    }

    @Test fun kararlardakiAtiflardanMaddeAdayi() {
        val metinler = listOf(
            "Dava TMK'nın 740. maddesine dayanır. Mahkemece 4721 sayılı Türk Medeni Kanunu'nun 740. maddesi gözetilmeli, HMK 266 uyarınca bilirkişi alınmalıdır.",
            "Komşu hakkı TMK m. 737 ve TMK 740 kapsamında değerlendirilir.",
        )
        val a = KaynakPlani.atifAdaylari(metinler, listOf("6100" to "266"))
        assertEquals("4721" to "740", a.first())
        assertTrue(("4721" to "737") in a)
        assertTrue(("6100" to "266") !in a)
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
