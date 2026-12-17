package tr.avukatasistan.handoff

import tr.avukatasistan.mask.CaseNumberDetector
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.OutboundGuard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DevirNotuTest {
    private fun res(name: String) = String(javaClass.getResourceAsStream("/sahte-belgeler/$name")!!.readBytes(), Charsets.UTF_8)

    private val ornekIdari = """
ANKARA BÖLGE İDARE MAHKEMESİ
İLGİLİ DAİRE BAŞKANLIĞINA
Gönderilmek üzere
ANKARA 3. İDARE MAHKEMESİ BAŞKANLIĞINA

DOSYA NO : 2026/451 Esas
İSTİNAF EDEN (DAVACI) : Mehmet Can Yıldırım
VEKİLİ : Av. Ayşe Demir
DAVALI : Sağlık Bakanlığı

KONU : Mahkemenizin 03.10.2026 tarihli kararına karşı istinaf başvurusudur.
Karar müvekkile 14.10.2026 tarihinde tebliğ edilmiştir.

AÇIKLAMALAR:
1. Müvekkil hakkında 657 sayılı Devlet Memurları Kanunu'nun 125. maddesi uyarınca kınama cezası verilmiştir.
2. İYUK m. 45 uyarınca süresinde başvuruyoruz. Savunma hakkı ihlal edilmiştir (Anayasa m.36).
3. Danıştay 12. Dairesi'nin E.2021/1234, K.2022/567 sayılı kararında savunma alınmadan ceza verilemeyeceği belirtilmiştir.
4. Dairenizin 2025/88 E. sayılı dosyası da aynı yöndedir.
Talep: 45.000,00 TL manevi tazminat.
""".trimIndent()

    @Test fun yanYanaKanunAtiflariKarismaz() {
        // Telefon testi: "4857 sayılı İş Kanunu, 1475 sayılı Kanunun 14. maddesi" → yanlışlıkla "4857 m.14" çıkıyordu.
        val m = KuralCikarim.mevzuat("HUKUKİ NEDENLER : 4857 sayılı İş Kanunu, 1475 sayılı Kanunun 14. maddesi, 7036 sayılı İş Mahkemeleri Kanunu.")
        kotlin.test.assertEquals(listOf("1475/14"), m.map { "${it.kanunNo}/${it.madde}" })
    }

    @Test fun precedentNumbersStayButOwnFileIsMasked() {
        val r = MaskingEngine().mask(ornekIdari)
        val m = r.maskedText
        assertTrue(m.contains("E.2021/1234"), m)
        assertTrue(m.contains("K.2022/567"), m)
        assertFalse(m.contains("2026/451"), "kendi dosya no açık kaldı")
        assertFalse(m.contains("2025/88"), "Dairenizin dosyası açık kaldı")
        assertFalse(m.contains("Yıldırım"))
        assertTrue(m.contains("Sağlık Bakanlığı"), "kurum adı kişi sanıldı")
    }

    @Test fun precedentsCanBeTurnedOff() {
        val d = CaseNumberDetector(keepPrecedents = false).detect("Yargıtay 9. HD, E.2021/123 K.2022/45")
        assertEquals(setOf("2021/123", "2022/45"), d.map { it.text }.toSet())
        val kept = CaseNumberDetector().detect("YARGITAY 9. HUKUK DAİRESİ 2021/123 E. 2022/45 K. sayılı ilamı")
        assertTrue(kept.isEmpty(), kept.toString())
        val bam = CaseNumberDetector().detect("İstanbul BAM 5. Hukuk Dairesi 2023/9 E. sayılı kararı")
        assertEquals(listOf("2023/9"), bam.map { it.text }.distinct())
        val header = CaseNumberDetector().detect("YARGITAY 3. HUKUK DAİRESİ\nESAS NO : 2025/123")
        assertEquals(listOf("2025/123"), header.map { it.text }.distinct())
    }

    @Test fun rulesExtractCourtDatesLawsAndPrecedents() {
        val masked = MaskingEngine().mask(ornekIdari).maskedText
        val b = KuralCikarim.cikar(masked)
        assertEquals(YargiKolu.IDARI, b.yargiKolu)
        assertEquals("İstinaf dilekçesi", b.belgeTuru)
        assertTrue(b.mahkemeler.any { it.contains("3. İdare Mahkemesi") }, b.mahkemeler.toString())
        assertTrue(b.tarihler.contains(EtiketliTarih("tebliğ", "14.10.2026")), b.tarihler.toString())
        assertTrue(b.tarihler.contains(EtiketliTarih("karar", "03.10.2026")), b.tarihler.toString())
        val laws = b.mevzuat.map { "${it.kanunNo}/${it.madde}" }
        assertTrue(laws.containsAll(listOf("657/125", "2577/45", "2709/36")), laws.toString())
        assertTrue(b.emsaller.any { it.contains("2021/1234") && it.contains("2022/567") }, b.emsaller.toString())
        assertTrue(b.tutarlar.contains("45.000,00 TL"), b.tutarlar.toString())
    }

    private val modelCiktisi = """
## OLAYLAR
- 03.10.2026: İdare Mahkemesi davayı reddetti.
## TARAFLARIN İDDİALARI
- [KISI_1] (davacı): savunma alınmadan ceza verildi.
**GEREKÇE:**
- belgede yok
## UYUŞMAZLIK NOKTALARI
- Savunma alınmadan verilen kınama cezası hukuka uygun mu?
## DELİLLER
- disiplin soruşturma dosyası
## ANAHTAR KAVRAMLAR
disiplin cezası, savunma hakkı, kınama, [KISI_1]
""".trimIndent()

    @Test fun noteHasAllSectionsAndPassesGuard() {
        val r = MaskingEngine().mask(ornekIdari)
        val kisi = r.vault.entries().entries.first { it.value.contains("Yıldırım") }.key
        val not = DevirNotuYazici.yaz(
            r.maskedText, modelCiktisi,
            DevirGirdisi(Urun.IDARI_ISTINAF, kisi, Sifat.DAVACI, avukatNotu = "Mehmet Can Yıldırım 20 yıllık memur, sicili temiz."),
            r.vault, r.countsByType(),
        )
        val t = not.metin
        println(t)
        assertTrue(not.gonderilebilir, not.sizintilar.toString())
        assertTrue(t.startsWith(DevirNotuYazici.BASLIK))
        for (h in listOf("İSTENEN ÜRÜN:", "## OLAYLAR", "## GEREKÇE", "## UYUŞMAZLIK NOKTALARI", "## AVUKATIN NOTU", "## ÖNERİLEN ARAŞTIRMA", "SIZINTI KONTROLÜ: geçti")) {
            assertTrue(t.contains(h), "eksik: $h")
        }
        assertTrue(t.contains("beceri: idari-yargi-dilekceleri"))
        assertTrue(t.contains("TEMSİL EDİLEN: $kisi (davacı)"))
        assertTrue(t.contains("$kisi 20 yıllık memur"), "avukat notu aynı etiketle maskelenmeli")
        assertTrue(t.contains("mevzuat_madde_getir: kanun_no=2577, madde_no=45"))
        assertTrue(t.contains("karar_ara: \"savunma hakkı\""))
        assertFalse(t.contains("karar_ara: \"[KISI"), "etiket sorguya girmemeli")
        assertFalse(t.contains("Yıldırım") || t.contains("Demir"))
        assertTrue(OutboundGuard().check(t, r.vault).isEmpty())
    }

    @Test fun leakingNoteIsBlocked() {
        val r = MaskingEngine().mask(ornekIdari)
        // Model gerçek adı bir şekilde yazdıysa (olmamalı) not gönderilemez.
        val not = DevirNotuYazici.yaz(r.maskedText, "## OLAYLAR\n- Mehmet Can Yıldırım ceza aldı", DevirGirdisi(Urun.MUTALAA), r.vault)
        assertFalse(not.gonderilebilir)
        assertTrue(not.metin.contains("SIZINTI KONTROLÜ: KALDI"))
    }

    @Test fun sectionParserToleratesFormatting() {
        val b = DevirNotuYazici.bolumler("OLAYLAR:\n- a\n### Uyuşmazlık Noktaları\n- b?\n")
        assertEquals("- a", b["OLAYLAR"])
        assertEquals("- b?", b["UYUŞMAZLIK NOKTALARI"])
        assertNull(b["DELİLLER"])
    }

    @Test fun corpusNotesPassGuard() {
        val docs = listOf(
            "01-ortakligin-giderilmesi-uzun", "02-is-davasi-kidem-ihbar", "03-sikayet-dilekcesi-ceza",
            "04-ihtarname-taranmis", "05-kira-tahliye-ayni-soyad", "06-trafik-kazasi-bilirkisi", "07-bosanma-velayet-kor",
        )
        val sb = StringBuilder()
        for (d in docs) {
            val r = MaskingEngine().mask(res("$d.txt"))
            val not = DevirNotuYazici.yaz(r.maskedText, modelCiktisi.replace("[KISI_1]", "[KISI_1]"), DevirGirdisi(Urun.HUKUK_CEVAP), r.vault, r.countsByType())
            val b = KuralCikarim.cikar(r.maskedText)
            sb.append("$d: tür=${b.belgeTuru} kol=${b.yargiKolu} mahkeme=${b.mahkemeler} tarih=${b.tarihler.size} mevzuat=${b.mevzuat} emsal=${b.emsaller}\n")
            assertTrue(not.gonderilebilir, "$d: ${not.sizintilar}")
        }
        println(sb)
    }

    @Test fun subtypeShowsMainProduct() {
        val bosanma = object : HukukiUrun {
            override val ad = "Boşanma davası"
            override val kol = YargiKolu.HUKUK
            override val skill = Urun.HUKUK_DAVA.skill
            override val anaUrun = Urun.HUKUK_DAVA
        }
        val r = MaskingEngine().mask(ornekIdari)
        val t = DevirNotuYazici.yaz(r.maskedText, modelCiktisi, DevirGirdisi(bosanma), r.vault).metin
        assertTrue(t.contains("İSTENEN ÜRÜN: Boşanma davası → Dava dilekçesi (Hukuk (özel hukuk) yargısı) · beceri: hukuk-yargilamasi-dilekceleri"), t)
    }

    @Test
    fun tutarKalemleriVeBaslikMahkemesi() {
        val doc = """
            T.C.
            İSTANBUL ANADOLU
            21. İŞ MAHKEMESİ HAKİMLİĞİ'NE

            DAVACI : Gökhan KUYTU
            TALEP: Kıdem tazminatı 38.420,00 TL; ihbar tazminatı 12.300,50 TL.
            Son aylık brüt ücret 41.250,00 TL olup fazla mesai alacağı için şimdilik 5.000 TL talep edilmektedir.
        """.trimIndent()
        val r = MaskingEngine().mask(doc)
        val b = KuralCikarim.cikar(r.maskedText)
        assertTrue(b.mahkemeler.isNotEmpty(), b.toString())
        assertTrue(b.mahkemeler.first().contains("21. İş Mahkemesi"), b.mahkemeler.toString())
        assertTrue(b.tutarKalemleri.any { it.startsWith("Kıdem tazminatı") && it.endsWith("38.420,00 TL") }, b.tutarKalemleri.toString())
        assertTrue(b.tutarKalemleri.any { it.startsWith("ihbar tazminatı") && it.endsWith("12.300,50 TL") }, b.tutarKalemleri.toString())
        assertTrue(b.tutarKalemleri.any { it.contains("brüt ücret") && it.endsWith("41.250,00 TL") }, b.tutarKalemleri.toString())
        val t = DevirNotuYazici.yaz(r.maskedText, "", DevirGirdisi(Urun.entries.first()), r.vault).metin
        assertTrue(t.contains("TUTAR KALEMLERİ"), t)
    }

    @Test
    fun ilkSatirdanMahkeme() {
        assertEquals("İstanbul Anadolu 21. İş Mahkemesi", KuralCikarim.baslikMahkemesi("İSTANBUL ANADOLU 21. İŞ MAHKEMESİ HAKİMLİĞİ'NE\n\nDAVACI: x"))
    }

    @Test
    fun isDavasiOrnegiMahkemeVeTutarlar() {
        val r = MaskingEngine().mask(res("02-is-davasi-kidem-ihbar.txt"))
        val b = KuralCikarim.cikar(r.maskedText)
        assertEquals("İstanbul Anadolu 21. İş Mahkemesi", b.mahkemeler.firstOrNull(), b.mahkemeler.toString())
        assertEquals("İstanbul Anadolu 21. İş Mahkemesi", KuralCikarim.baslikMahkemesi("İSTANBUL ANADOLU 21. İŞ MAHKEMESİ SAYIN HAKİMLİĞİNE\n"))
        assertTrue(b.tutarKalemleri.none { it.contains('\t') || it.contains("(şimdilik") }, b.tutarKalemleri.toString())
        assertTrue(b.tutarKalemleri.count { it.startsWith("TOPLAM") && it.endsWith("38.420,00 TL") } == 2, b.tutarKalemleri.toString())
        assertTrue(b.tutarKalemleri.none { it.startsWith("TOPLAM") && it.contains("20.000,00") }, b.tutarKalemleri.toString())
        val n = DevirNotuYazici.yaz(r.maskedText, "", DevirGirdisi(Urun.entries.first()), r.vault)
        assertTrue(n.gonderilebilir, n.sizintilar.toString())
    }

    @Test
    fun sizintiYeriGosterilir() {
        val r = MaskingEngine().mask("DAVACI: Kadir BOZDOĞAN")
        val l = OutboundGuard().check("## OLAYLAR\n- Davacı Bozdoğan işten çıkarıldı.", r.vault)
        assertTrue(l.isNotEmpty())
        assertTrue(l.first().aciklama().contains("OLAYLAR") && l.first().aciklama().contains("işten"), l.first().aciklama())
        assertFalse(l.first().aciklama().contains("Bozdoğan"), l.first().aciklama())
    }
}
