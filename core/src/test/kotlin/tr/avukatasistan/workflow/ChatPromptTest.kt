package tr.avukatasistan.workflow

import kotlin.test.Test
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

    @Test fun staysWithinBudget() {
        val longDoc = "a".repeat(50_000)
        val hist = List(20) { (it % 2 == 0) to "b".repeat(2000) }
        val p = ChatPrompt.build(longDoc, "x", hist, "c".repeat(5000))
        assertTrue(p.length < ChatPrompt.BELGE_BUTCESI + ChatPrompt.GECMIS_BUTCESI + 3000, "uzunluk ${p.length}")
    }
}
