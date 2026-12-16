package tr.avukatasistan.yazim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YazimDenetimiTest {
    /** Zemberek bir kez yüklenir (testler arasında paylaşılır). */
    private val sozluk by lazy { ZemberekSozluk() }

    private val metin = """
        İSTANBUL ANADOLU 21. İŞ MAHKEMESİ HAKİMLİĞİNE

        DAVACI       : Kadir BOZDOĞAN
        VEKİLİ       : Av. Deniz ÖRNEKOĞLU

        AÇIKLAMALAR  :
        1. Müvekilin iş sözleşmesi davalı tarafından haksız olarak feshedilmiştir.Davalı ,  ücreti ödemedi ve ve ihbar süresi tanınmadı.
        2. davacı vekili olarak tazmniat talep ederiz (HMK m. 119 uyarınca.
        3. Taraflar ayrı ayrı dinlenmiş,tanık Emre TAŞKIRAN dinlenmiştir. Av. Deniz bey dosyayı incelemiştir.
    """.trimIndent()

    @Test fun hatalarBulunurVeDuzeltilir() {
        val b = YazimDenetimi.denetle(metin, sozluk, setOf("Kadir BOZDOĞAN"))
        fun bulundu(tur: YazimBulgusu.Tur, m: String) = b.any { it.tur == tur && it.metin == m }
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.YAZIM && it.metin == "Müvekilin" && it.oneri == "Müvekkilin" }, b.toString())
        assertTrue(b.any { it.metin == "tazmniat" && it.oneri == "tazminat" }, b.toString())
        assertTrue(bulundu(YazimBulgusu.Tur.TEKRAR, "ve ve"))
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.NOKTALAMA && it.oneri == ". " })   // "feshedilmiştir.Davalı"
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.NOKTALAMA && it.metin == " ," })   // "Davalı ,"
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.NOKTALAMA && it.metin == "," && it.oneri == ", " }) // "dinlenmiş,tanık"
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.PARANTEZ })                          // "(HMK m. 119 uyarınca."
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.BUYUK_HARF && it.metin == "davacı" }, b.toString())

        // Yanlış alarm olmamalı: özel isimler, kısaltmalar, ikilemeler, başlık hizalaması, kısaltmadan sonra küçük harf.
        val yanlis = listOf("BOZDOĞAN", "ÖRNEKOĞLU", "TAŞKIRAN", "Emre", "HMK", "ayrı ayrı", "bey", "m")
        assertTrue(b.none { it.metin in yanlis }, b.filter { it.metin in yanlis }.toString())
        assertTrue(b.none { it.tur == YazimBulgusu.Tur.BOSLUK && it.metin.length > 3 }, "başlık hizalaması hata sayıldı")

        val duz = YazimDenetimi.uygula(metin, b)
        assertTrue("Müvekkilin iş sözleşmesi" in duz)
        assertTrue("feshedilmiştir. Davalı, ücreti ödemedi ve ihbar" in duz, duz)
        assertTrue("dinlenmiş, tanık" in duz && "tazminat talep" in duz && "2. Davacı vekili" in duz)
        assertTrue("DAVACI       : Kadir BOZDOĞAN" in duz)
    }

    @Test fun sahteSozlukleKurallarCalisir() {
        val sahte = object : Sozluk {
            override fun dogru(kelime: String) = kelime != "yanlşı"
            override fun oneriler(kelime: String) = listOf("yanlışı")
        }
        val b = YazimDenetimi.denetle("Bu yanlşı bir metin bir bir değil.", sahte)
        assertEquals(listOf("yanlışı"), b.filter { it.tur == YazimBulgusu.Tur.YAZIM }.map { it.oneri })
        assertTrue(b.any { it.tur == YazimBulgusu.Tur.TEKRAR && it.metin == "bir bir" })
        assertEquals("Bu yanlışı bir metin bir değil.", YazimDenetimi.uygula("Bu yanlşı bir metin bir bir değil.", b))
    }
}
