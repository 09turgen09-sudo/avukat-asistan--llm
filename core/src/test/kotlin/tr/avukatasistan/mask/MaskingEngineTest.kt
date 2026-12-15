package tr.avukatasistan.mask

import tr.avukatasistan.TestData
import javax.crypto.KeyGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MaskingEngineTest {
    private val engine = MaskingEngine()

    @Test fun sampleDocumentHasNoLeaks() {
        val r = engine.mask(TestData.sampleText)
        for (s in TestData.sensitive) {
            assertFalse(r.maskedText.contains(s, ignoreCase = true), "Sızıntı: '$s'\n${r.maskedText}")
        }
        // Hukuki içerik okunabilir kalmalı.
        assertTrue(r.maskedText.contains("ASLİYE HUKUK MAHKEMESİ"))
        assertTrue(r.maskedText.contains("Kira bedelinin tahsili"))
        assertTrue(OutboundGuard(engine).check(r.maskedText, r.vault).isEmpty(), OutboundGuard(engine).check(r.maskedText, r.vault).toString())
    }

    @Test fun roundTrip() {
        val original = TestData.sampleText
        val r = engine.mask(original)
        // Aynı kişinin farklı yazılışları (TOPRAKLI/Topraklı) tek yer tutucu alır; geri açınca ilk yazılış kullanılır.
        // Tek başına geçen soyadı tam adın yer tutucusunu alır, geri açınca tam ad yazılır.
        val expected = original.replace("TOPRAKLI'nın", "Gülizar TOPRAKLI'nın")
        assertEquals(Turkish.lower(expected), Turkish.lower(r.vault.unmask(r.maskedText)))
    }

    @Test fun samePersonSamePlaceholder() {
        val r = engine.mask("Davacı Ayşe Kaya geldi. Tanık Ayşe Kaya ifade verdi. AYŞE KAYA imzaladı.")
        assertEquals(1, r.vault.entries().count { it.key.startsWith("[KISI_") }, r.maskedText)
        assertEquals(3, Regex("\\[KISI_1]").findAll(r.maskedText).count(), r.maskedText)
    }

    @Test fun sharedVaultAcrossChunks() {
        val vault = MaskingVault()
        val a = engine.mask("Davacı Ayşe Kaya", vault)
        val b = engine.mask("Ayşe Kaya tanık olarak dinlenmiştir", vault)
        assertTrue(a.maskedText.contains("[KISI_1]") && b.maskedText.contains("[KISI_1]"), a.maskedText + " | " + b.maskedText)
    }

    @Test fun alreadyMaskedTextIsNotRemasked() {
        val r1 = engine.mask("Davacı Ayşe Kaya, TC 12345678950")
        val r2 = engine.mask(r1.maskedText, r1.vault)
        assertEquals(r1.maskedText, r2.maskedText)
    }

    @Test fun overlappingDetectionsNeverLeaveGaps() {
        // Adres içindeki isim benzeri sokak adı, adres + isim çakışması.
        val text = "Adres: Mehmet Akif Ersoy Mahallesi 12. Sokak No: 3 Keçiören/ANKARA, Tel 0312 444 55 66"
        val r = engine.mask(text)
        assertFalse(r.maskedText.contains("Akif") || r.maskedText.contains("444 55 66"), r.maskedText)
    }

    @Test fun llmStyleUnmask() {
        val r = engine.mask("Davacı Ayşe Kaya, TC 12345678950")
        val llmOutput = "Özet: [kisi_1] (kimlik TCKN_1) davayı açmıştır. [KISI 1] haklıdır. kart 2 adet."
        assertEquals("Özet: Ayşe Kaya (kimlik 12345678950) davayı açmıştır. Ayşe Kaya haklıdır. kart 2 adet.", r.vault.unmask(llmOutput))
    }

    @Test fun vaultEncryptionRoundTrip() {
        val r = engine.mask(TestData.sampleText)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val enc = r.vault.encrypt(key)
        assertFalse(String(enc, Charsets.ISO_8859_1).contains("TOPRAKLI"))
        val restored = MaskingVault.decrypt(enc, key)
        assertEquals(r.vault.entries(), restored.entries())
        // Yeni değerler numaralandırmaya kaldığı yerden devam eder.
        val next = restored.placeholderFor(EntityType.KISI, "Yepyeni Kişi")
        assertFalse(r.vault.entries().containsKey(next))
        // Yanlış anahtarla açılmaz.
        val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertFailsWith<Exception> { MaskingVault.decrypt(enc, other) }
    }

    @Test fun clearWipesVault() {
        val r = engine.mask("Davacı Ayşe Kaya")
        r.vault.clear()
        assertEquals(0, r.vault.size)
    }
}

class SurnameAliasTest {
    @Test fun surnameAloneGetsSamePlaceholderAsFullName() {
        val r = MaskingEngine().mask("Davacı Gülizar TOPRAKLI dava açmıştır. TOPRAKLI'nın zararı belgelidir.")
        kotlin.test.assertEquals(1, Regex("\\[KISI_\\d+]").findAll(r.maskedText).map { it.value }.toSet().size, r.maskedText)
        kotlin.test.assertTrue(r.vault.unmask(r.maskedText).contains("Gülizar TOPRAKLI'nın"))
    }

    @Test fun sharedSurnameStaysSeparate() {
        val r = MaskingEngine().mask("Davacı Ali YILMAZ ve davalı Ayşe YILMAZ. YILMAZ'ın beyanı alındı.")
        kotlin.test.assertEquals(3, Regex("\\[KISI_\\d+]").findAll(r.maskedText).map { it.value }.toSet().size, r.maskedText)
    }
}
