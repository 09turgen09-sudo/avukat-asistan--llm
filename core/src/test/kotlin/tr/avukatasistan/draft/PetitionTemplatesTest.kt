package tr.avukatasistan.draft

import tr.avukatasistan.handoff.Urun
import tr.avukatasistan.handoff.YargiKolu
import tr.avukatasistan.llm.LocalLlm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PetitionTemplatesTest {
    @Test fun everyClaudeProductHasATemplate() {
        val covered = PetitionTemplates.all.map { it.urun }.toSet()
        val missing = Urun.entries.filter { it !in covered }
        assertTrue(missing.isEmpty(), "Şablonu olmayan ürünler: $missing")
    }

    @Test fun idsAreUniqueAndNamesNonBlank() {
        val ids = PetitionTemplates.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "Tekrarlanan kimlik: ${ids.groupBy { it }.filter { it.value.size > 1 }.keys}")
        PetitionTemplates.all.forEach { assertTrue(it.ad.isNotBlank() && it.yonlendirme.isNotBlank(), it.id) }
    }

    @Test fun everyKolHasProductsAndOneSkill() {
        for (k in YargiKolu.entries) assertTrue(PetitionTemplates.byKol(k).isNotEmpty(), k.name)
        for (k in listOf(YargiKolu.IDARI, YargiKolu.HUKUK, YargiKolu.CEZA)) {
            assertEquals(1, PetitionTemplates.byKol(k).map { it.skill }.distinct().size, k.name)
        }
    }

    @Test fun oldIdsStillResolve() {
        assertEquals("hukuk-dava", PetitionTemplates.byId("dava").id)
        assertEquals("hukuk-istinaf", PetitionTemplates.byId("istinaf").id)
    }

    @Test fun prosecutorHeaderHasNoExtraHitap() {
        val t = PetitionTemplates.byId("ceza-suc-duyurusu")
        val text = PetitionDrafter(LocalLlm { "" }).assemble(
            PetitionInput(t, "İstanbul Cumhuriyet Başsavcılığına", bizim = listOf(Party("Ali Veli")), karsi = listOf(Party("Deniz Kaya")), konu = "k", olaylar = "o"),
            "1. Olay.", "Kamu davası açılmasını talep ederiz.",
        )
        assertTrue(text.startsWith("İSTANBUL CUMHURİYET BAŞSAVCILIĞINA\n"), text)
        assertTrue(text.contains("ŞÜPHELİ"))
    }

    @Test fun opinionHasNoPartyHeaderOrPetitionSections() {
        val t = PetitionTemplates.byId("genel-mutalaa")
        val text = PetitionDrafter(LocalLlm { "" }).assemble(
            PetitionInput(t, "", bizim = listOf(Party("ABC A.Ş.")), karsi = emptyList(), vekil = "Av. Ayşe Demir", konu = "Rekabet yasağı", olaylar = "o"),
            "1. Değerlendirme.", "Sözleşme hükmü geçerlidir.",
        )
        assertTrue(text.startsWith("HUKUKİ MÜTALAA\n"), text)
        assertFalse(text.contains("HUKUKİ DELİLLER"))
        assertTrue(text.contains("SONUÇ :\nSözleşme hükmü geçerlidir."))
    }

    @Test fun noOpposingRoleMeansNoOpposingLineInPrompt() {
        var prompt = ""
        val t = PetitionTemplates.byId("ceza-tahliye-talebi")
        PetitionDrafter(LocalLlm { p -> prompt = p; "AÇIKLAMALAR:\n1. A.\nSONUÇ VE İSTEM:\nTahliye." })
            .draft(PetitionInput(t, "X Ağır Ceza Mahkemesi", bizim = listOf(Party("Ali Veli")), karsi = emptyList(), konu = "k", olaylar = "Ali Veli 6 aydır tutuklu."))
        assertFalse(prompt.contains("(belirtilmemiş)"), prompt)
    }
}
