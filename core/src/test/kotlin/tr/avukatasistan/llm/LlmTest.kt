package tr.avukatasistan.llm

import tr.avukatasistan.mask.MaskingEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LlmTest {
    @Test fun chunkerKeepsTextIntactAndWithinLimit() {
        val para = "Bu bir deneme paragrafıdır ve dava dosyasının özetini içerir. ".repeat(20) + "\n"
        val text = para.repeat(40)
        val counter = { s: String -> s.length / 3 }
        val chunks = TextChunker(maxTokens = 500, tokenCounter = counter).chunk(text)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { counter(it) <= 500 }, chunks.map { counter(it) }.toString())
        assertEquals(text, chunks.joinToString(""))
    }

    @Test fun chunkerSplitsHugeParagraph() {
        val text = "kelime ".repeat(5000)
        val chunks = TextChunker(maxTokens = 300, tokenCounter = { it.length / 3 }).chunk(text)
        assertEquals(text, chunks.joinToString(""))
        assertTrue(chunks.all { it.length / 3 <= 300 })
    }

    @Test fun secondaryCheckOnlyAddsMasks() {
        val engine = MaskingEngine()
        // "Fadimana" sözlükte yok, rol kelimesi yok: kurallar kaçırır.
        val r = engine.mask("Olay günü fadimana hanımın evine gidildi. Davacı Ayşe Kaya beyanda bulundu.")
        assertTrue(r.maskedText.contains("fadimana"))
        val fakeLlm = LocalLlm {
            """Bulgular: [{"metin": "fadimana", "tur": "KISI"}, {"metin": "[KISI_1]", "tur": "KISI"}, {"metin": "Uydurma Ad", "tur": "KISI"}]"""
        }
        val r2 = SecondaryCheck(fakeLlm).run(r)
        assertFalse(r2.maskedText.contains("fadimana"), r2.maskedText)
        assertTrue(r2.maskedText.contains("[KISI_1]"), "Mevcut maske korunmalı")
        assertFalse(r2.maskedText.contains("Uydurma"))
        assertTrue(r2.vault.unmask(r2.maskedText).contains("fadimana hanımın"))
    }

    @Test fun promptContainsNoUnmaskedData() {
        val engine = MaskingEngine()
        val r = engine.mask("Davacı Ayşe Kaya, TC 12345678950")
        var captured = ""
        SecondaryCheck({ p -> captured = p; "[]" }).run(r)
        assertFalse(captured.contains("Ayşe") || captured.contains("12345678950"))
    }
}
