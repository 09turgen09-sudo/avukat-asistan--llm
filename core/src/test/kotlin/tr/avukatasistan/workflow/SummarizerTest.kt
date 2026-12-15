package tr.avukatasistan.workflow

import tr.avukatasistan.TestData
import tr.avukatasistan.llm.LocalLlm
import tr.avukatasistan.llm.TextChunker
import tr.avukatasistan.mask.MaskingEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SummarizerTest {
    @Test fun singleChunkUsesOneCallAndPromptIsMasked() {
        val r = MaskingEngine().mask(TestData.sampleText)
        val prompts = mutableListOf<String>()
        val llm = LocalLlm { p -> prompts += p; "[KISI_1] alacak davası açmıştır." }
        val out = Summarizer(llm).summarize(r.maskedText, SummaryStyle.KISA)
        assertEquals(1, prompts.size)
        for (s in TestData.sensitive) assertFalse(prompts[0].contains(s), "İstemde açık veri: $s")
        assertTrue(r.vault.unmask(out).startsWith("Gülizar TOPRAKLI"))
        assertTrue(PlaceholderCheck.unknown(out, r.vault).isEmpty())
    }

    @Test fun longTextIsMappedThenReduced() {
        val text = "Davacı [KISI_1] kira bedelini ödemedi. ".repeat(40) + "\n"
        val long = text.repeat(10)
        val prompts = mutableListOf<String>()
        val llm = LocalLlm { p -> prompts += p; "- not ${prompts.size}" }
        val progress = mutableListOf<Progress>()
        val out = Summarizer(llm, TextChunker(maxTokens = 600, tokenCounter = { it.length / 3 })).summarize(long) { progress += it }
        assertTrue(prompts.size >= 3, "parça sayısı: ${prompts.size}")
        assertTrue(prompts.last().contains("NOTLAR:"))
        assertEquals("- not ${prompts.size}", out)
        assertEquals(progress.last().step, progress.last().total)
    }

    @Test fun inventedPlaceholdersAreReported() {
        val r = MaskingEngine().mask("Davacı Ayşe Kaya")
        assertEquals(listOf("[KISI_7]"), PlaceholderCheck.unknown("[KISI_1] ve [KISI_7]", r.vault))
    }
}
