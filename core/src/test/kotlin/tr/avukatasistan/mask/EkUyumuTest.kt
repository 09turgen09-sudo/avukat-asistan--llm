package tr.avukatasistan.mask

import kotlin.test.Test
import kotlin.test.assertEquals

class EkUyumuTest {
    @Test
    fun telefondaGorulenHatalarDuzelir() {
        val v = MaskingVault()
        val a = v.placeholderFor(EntityType.KISI, "Gökhan KUYTU")
        val b = v.placeholderFor(EntityType.KISI, "Cengiz Bozdoğan")
        assertEquals("Gökhan KUYTU'nun ve Cengiz Bozdoğan'ın", v.unmask("$a'in ve $b'nın"))
        assertEquals("Gökhan KUYTU'ya, Cengiz Bozdoğan'a", v.unmask("$a'e, $b'ya"))
        assertEquals("Gökhan KUYTU'yu", v.unmask("$a'ı"))
    }

    @Test
    fun dogruEklerBozulmaz() {
        assertEquals("nın", EkUyumu.uyumla("Gülizar TOPRAKLI", "nın"))
        assertEquals("ın", EkUyumu.uyumla("Bozdoğan", "ın"))
        assertEquals("e", EkUyumu.uyumla("Ahmet", "e"))
        assertEquals("ndeki", EkUyumu.uyumla("Ayşe", "ndeki"))
    }

    @Test
    fun benzesmeVeUnluUyumu() {
        assertEquals("te", EkUyumu.uyumla("Ahmet", "de"))
        assertEquals("da", EkUyumu.uyumla("Ataşehir/İstanbul", "te"))
        assertEquals("den", EkUyumu.uyumla("Mehmet Öz", "dan"))
        assertEquals("ün", EkUyumu.uyumla("Mehmet Öz", "in"))
        assertEquals("NIN", EkUyumu.uyumla("ALİ KAYA", "IN"))
        assertEquals("le", EkUyumu.uyumla("Ahmet", "yla"))
    }

    @Test
    fun kisaltmaVeSayiDokunulmaz() {
        assertEquals("nin", EkUyumu.uyumla("Yıldız Lojistik A.Ş.", "nin"))
        assertEquals("ye", EkUyumu.uyumla("THY", "ye"))
        assertEquals("de", EkUyumu.uyumla("2026/123", "de"))
    }
}

class BaglacUyumuTest {
    @Test
    fun ayriYazilanDeDa() {
        val v = MaskingVault()
        val a = v.placeholderFor(EntityType.KISI, "Cengiz Bozdoğan")
        val b = v.placeholderFor(EntityType.KISI, "Ali Demir")
        assertEquals("Cengiz Bozdoğan da aynı işyerinde, Ali Demir de öyle; Ali Demir dedi.", v.unmask("$a de aynı işyerinde, $b da öyle; $b dedi."))
    }
}
