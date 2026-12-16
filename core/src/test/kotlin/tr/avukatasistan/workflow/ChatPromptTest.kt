package tr.avukatasistan.workflow

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatPromptTest {
    @Test fun includesContextHistoryAndQuestion() {
        val p = ChatPrompt.build("Davacı [KISI_1] kira bedelinin tespitini istedi.", "karar.pdf", listOf(true to "Ne isteniyor?", false to "Kira tespiti."), "[KISI_1] kim?")
        assertTrue(p.contains("BELGE (karar.pdf)"))
        assertTrue(p.contains("Avukat: Ne isteniyor?\nYardımcı: Kira tespiti."))
        assertTrue(p.trimEnd().endsWith("Avukat: [KISI_1] kim?\nYardımcı:"))
    }

    @Test fun noDocumentMeansNoDocumentBlock() {
        assertFalse(ChatPrompt.build("", null, emptyList(), "Merhaba").contains("BELGE"))
    }

    @Test fun ornekEtiketYazilmaz() {
        // Örnek etiket ("[KISI_1]" gibi) yazılınca model cevaba sahte etiket ekliyordu.
        val p = ChatPrompt.build("", null, emptyList(), "Kıdem tazminatı hangi maddede?")
        assertFalse(p.contains("[KISI_1]") || p.contains("[ADRES_2]"))
        assertTrue(p.contains("köşeli parantezli etiket kullanma"))
    }

    @Test fun kaynaklarNumaralanirVeBicimIstenir() {
        val k = listOf(
            tr.avukatasistan.net.IctihatKaynagi("6098 sayılı Türk Borçlar Kanunu madde 352", "MADDE 352- …", tr.avukatasistan.net.IctihatKaynagi.Tur.MEVZUAT),
            tr.avukatasistan.net.IctihatKaynagi("Yargıtay 3. Hukuk Dairesi, E. 2024/2951, K. 2025/3118, T. 28.05.2025", "İki haklı ihtar …", tr.avukatasistan.net.IctihatKaynagi.Tur.KARAR),
        )
        val p = ChatPrompt.build("", null, emptyList(), "Tahliye davası açabilir miyiz? Süre nedir?", k)
        assertTrue(p.contains("KAYNAK 1 (kanun metni): 6098 sayılı Türk Borçlar Kanunu madde 352\n"))
        assertTrue(p.contains("KAYNAK 2 (karar): Yargıtay 3. Hukuk Dairesi, E. 2024/2951"))
        assertTrue(p.contains("NASIL CEVAPLAYACAKSIN") && p.contains("\"Dayanak:\" satırında"))
        assertTrue(p.contains("1) Tahliye davası açabilir miyiz?\n2) Süre nedir?"))
    }

    @Test fun soruBolunur() {
        assertEquals(listOf("A alabilir mi?", "Dayanağı nedir? Künyeyi yaz."), SoruBolucu.bol("A alabilir mi? Dayanağı nedir? Künyeyi yaz."))
        assertEquals(listOf("Kıdem alabilir mi? Dayanağı yaz."), SoruBolucu.bol("Kıdem alabilir mi? Dayanağı yaz."))
        assertEquals(listOf("Tek soru mu?"), SoruBolucu.bol("Tek soru mu?"))
    }

    @Test fun kaynakliIstemBagliamaSigar() {
        val k = List(4) { tr.avukatasistan.net.IctihatKaynagi("K$it", "x".repeat(10_000), tr.avukatasistan.net.IctihatKaynagi.Tur.KARAR) }
        val p = ChatPrompt.build("a".repeat(50_000), "x", List(20) { (it % 2 == 0) to "b".repeat(2000) }, "c".repeat(5000), k)
        assertTrue(p.length < 10_000, "uzunluk ${p.length}")
    }

    @Test fun staysWithinBudget() {
        val longDoc = "a".repeat(50_000)
        val hist = List(20) { (it % 2 == 0) to "b".repeat(2000) }
        val p = ChatPrompt.build(longDoc, "x", hist, "c".repeat(5000))
        assertTrue(p.length < ChatPrompt.BELGE_BUTCESI + ChatPrompt.GECMIS_BUTCESI + 3000, "uzunluk ${p.length}")
    }
}
