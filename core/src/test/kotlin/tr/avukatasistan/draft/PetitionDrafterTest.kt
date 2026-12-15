package tr.avukatasistan.draft

import tr.avukatasistan.llm.LocalLlm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PetitionDrafterTest {
    private val input = PetitionInput(
        template = PetitionTemplates.byId("dava"),
        mahkeme = "İstanbul Anadolu 5. Asliye Hukuk Mahkemesi",
        bizim = listOf(Party("Gülizar Topraklı", "TCKN: 12345678950, Caferağa Mah. Moda Cad. No:12 Kadıköy/İstanbul")),
        karsi = listOf(Party("Fadimana Yücetepe")),
        vekil = "Av. Mehmet Ali Karabulut",
        konu = "50.000 TL kira alacağının tahsili",
        olaylar = "Müvekkil Gülizar Topraklı, Fadimana Yücetepe'ye daireyi kiraya verdi. Yücetepe 2024 Mart'tan beri kira ödemiyor. Tel 0532 123 45 67.",
    )

    @Test fun promptHasNoPersonalDataAndOutputIsUnmasked() {
        var prompt = ""
        val llm = LocalLlm { p ->
            prompt = p
            "AÇIKLAMALAR:\n1. Müvekkil [KISI_1], davalı [KISI_2] ile kira sözleşmesi yapmıştır.\n\nSONUÇ VE İSTEM:\nAlacağın [KISI_2]'den tahsiline karar verilmesini talep ederiz."
        }
        val d = PetitionDrafter(llm).draft(input)
        for (s in listOf("Gülizar", "Topraklı", "Fadimana", "Yücetepe", "12345678950", "Caferağa", "Karabulut", "0532")) {
            assertFalse(prompt.contains(s, ignoreCase = true), "İstemde açık veri: $s")
        }
        assertTrue(d.text.startsWith("İSTANBUL ANADOLU 5. ASLİYE HUKUK MAHKEMESİ HAKİMLİĞİNE"))
        assertTrue(d.text.contains("Müvekkil Gülizar Topraklı, davalı Fadimana Yücetepe ile"), d.text)
        assertTrue(d.text.contains("TCKN: 12345678950"), "Başlık gerçek değerle yazılmalı")
        assertTrue(d.text.contains("Fadimana Yücetepe'den tahsiline"))
        assertTrue(d.text.contains("Davacı Vekili\nAv. Mehmet Ali Karabulut"))
        assertTrue(d.warnings.isEmpty(), d.warnings.toString())
    }

    @Test fun parseWithoutHeadingsPutsAllInExplanations() {
        val (a, s) = PetitionDrafter(LocalLlm { "" }).parse("1. Bir.\n2. İki.")
        assertEquals("1. Bir.\n2. İki.", a)
        assertEquals("", s)
    }

    @Test fun echoedPromptIsCut() {
        val (a, s) = PetitionDrafter(LocalLlm { "" }).parse("AÇIKLAMALAR:\n1. Bir.\nSONUÇ VE İSTEM:\nKabulü.\n\nAVUKATIN ANLATIMI:\n<<<\nMüvekkil...\n>>>")
        assertEquals("1. Bir.", a)
        assertEquals("Kabulü.", s)
    }

    @Test fun parseMarkdownHeadings() {
        val (a, s) = PetitionDrafter(LocalLlm { "" }).parse("## **AÇIKLAMALAR:**\n1. Bir.\n\n**SONUÇ VE İSTEM:** Kabulü.")
        assertEquals("1. Bir.", a)
        assertEquals("Kabulü.", s)
    }

    @Test fun warnsOnInventedTagsAndArticles() {
        val d = PetitionDrafter(LocalLlm { "AÇIKLAMALAR:\n1. [KISI_9] TBK m. 315 uyarınca temerrüde düştü.\nSONUÇ VE İSTEM:\nKabulü." }).draft(input)
        assertTrue(d.warnings.any { "kasada olmayan" in it }, d.warnings.toString())
        assertTrue(d.warnings.any { "kanun maddesi" in it }, d.warnings.toString())
        assertTrue(d.warnings.any { "Davalı tarafın adı" in it }, "Davalı adı geçmiyor uyarısı bekleniyor: ${d.warnings}")
    }

    @Test fun promptNamesBothPartiesEvenIfNarrativeDoesNot() {
        var prompt = ""
        PetitionDrafter(LocalLlm { p -> prompt = p; "AÇIKLAMALAR:\n1. Bir.\nSONUÇ VE İSTEM:\nKabulü." })
            .draft(input.copy(olaylar = "Kiracı 2024 Mart'tan beri ödemiyor."))
        assertTrue(Regex("İlk paragrafta tarafları etiketleriyle an: davacı \\[KISI_\\d+], davalı \\[KISI_\\d+]").containsMatchIn(prompt), prompt)
    }

    @Test fun repeatedParagraphsAndSentencesAreRemoved() {
        val raw = """AÇIKLAMALAR:
1. Müvekkil [KISI_1], davalı [KISI_2] ile 01.01.2023 tarihli kira sözleşmesi yapmıştır.
2. Davalı 2024 Mart ayından beri kira bedelini ödememektedir. Davalı 2024 Mart ayından beri kira bedelini ödememektedir.
3. Müvekkil [KISI_1], davalı [KISI_2] ile 01.01.2023 tarihli kira sözleşmesini yapmıştır.
4. Toplam alacak 50.000 TL'dir.
SONUÇ VE İSTEM:
Davanın kabulüne karar verilmesini talep ederiz."""
        val d = PetitionDrafter(LocalLlm { raw }).draft(input)
        val body = d.text.substringAfter("AÇIKLAMALAR :").substringBefore("HUKUKİ NEDENLER")
        assertEquals(1, Regex("kira sözleşmesi").findAll(body).count(), body)
        assertEquals(1, Regex("ödememektedir").findAll(body).count(), body)
        assertTrue(body.contains("3. Toplam alacak 50.000 TL'dir."), "Yeniden numaralanmalı:\n$body")
        assertTrue(d.warnings.any { "tekrar" in it }, d.warnings.toString())
    }
}

class PetitionDrafterWarningsTest {
    @Test fun blanksAndTruncationAreReported() {
        val input = PetitionInput(PetitionTemplates.byId("dava"), "X Mahkemesi", bizim = listOf(Party("Ali Veli")), karsi = listOf(Party("Deniz Yapı Ltd. Şti.")), konu = "k", olaylar = "Ali Veli yapı ruhsatı aldı, Deniz Yapı Ltd. Şti. ödemedi.")
        var prompt = ""
        val d = PetitionDrafter(LocalLlm { p -> prompt = p; "AÇIKLAMALAR:\n1. [Kira Miktarı] ödenmedi.\nSONUÇ VE İSTEM:\nYargılama giderlerinin davalı" }).draft(input)
        assertTrue(d.warnings.any { it.contains("[Kira Miktarı]") }, d.warnings.toString())
        assertTrue(d.warnings.any { it.contains("yarıda") }, d.warnings.toString())
        assertTrue(prompt.contains("yapı ruhsatı"), "Şirket adının parçası sıradan kelimeyi maskelememeli")
        assertFalse(prompt.contains("Deniz Yapı"))
    }

    @Test fun unnumberedClosingIsNotRenumbered() {
        val out = Repetition.dedupe("Yukarıda arz ve izah edilen nedenlerle;\n1. Tapunun iptaline,\n2. Yargılama giderlerinin davalıya yükletilmesine karar verilmesini talep ederiz.")
        assertTrue(out.startsWith("Yukarıda arz ve izah edilen nedenlerle;\n1. Tapunun iptaline,"), out)
    }

    @Test fun inventedBlanksAreReported() {
        val v = tr.avukatasistan.mask.MaskingEngine().mask("Davacı Ahmet Yılmaz").vault
        val p = tr.avukatasistan.workflow.PlaceholderCheck.problems("[KISI_1] 12.1. [Yıl] tarihinde vefat etti. [KISI_7] geldi.", v)
        assertEquals(listOf("[KISI_7]", "[Yıl]"), p)
    }
}
