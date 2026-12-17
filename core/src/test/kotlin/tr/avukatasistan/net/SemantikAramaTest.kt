package tr.avukatasistan.net

import tr.avukatasistan.mask.MaskingEngine
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SemantikAramaTest {
    // Kendi Yargı semantik_karar_ara çıktısının gerçek biçimi (2026-12-17, kısaltılmış).
    private val ornek = """{"status":"ok","candidate_count":15,"keywords_used":["\"ihbar tazminatı\" AND \"istifa\""],"rerank":"kapali","results":[
        {"document_id":"1241028400","reference":"2026/13812","kaynak_turu":"9. Hukuk Dairesi","tarih":"22.10.2026","score":0.7804,
         "snippet":"iş sözleşmesinin  kıdem ve ihbar tazminatını gerektirmeyecek şekilde feshedildiğinin ispatı","court":"9. Hukuk Dairesi","karar_tarihi":"22.10.2026"}]}"""

    private class Sunucu(val metin: String) : HttpPost {
        val govdeler = mutableListOf<String>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            govdeler += body
            val req = Json.parse(body) as Map<*, *>
            val id = req["id"] ?: return Triple(202, emptyMap(), "")
            val result: Any = if (req["method"] == "initialize") mapOf("protocolVersion" to "2025-06-18")
            else mapOf("content" to listOf(mapOf("type" to "text", "text" to metin)))
            return Triple(200, mapOf("Content-Type" to "application/json"), Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to result)))
        }
    }

    private val cfg = ServerConfig("https://yargi.example.org/mcp")

    @Test fun anlamsalSonucCozulurVeKimlikKaydedilir() {
        val srv = Sunucu(ornek)
        val c = KendiYargiClient(cfg, http = srv)
        val r = c.semantikAra(listOf("\"ihbar tazminatı\" AND istifa"), "İstifa eden işçi ihbar tazminatı alabilir mi", "yargitay", 5, 15)
        assertTrue(r.anlamsal)
        val k = r.kararlar.single()
        assertEquals("2026/13812", k.esasNo)
        assertEquals("Yargıtay", k.tur)
        assertEquals("Yargıtay 9. Hukuk Dairesi, E. 2026/13812, T. 22.10.2026", KaynakMetni.kunye(k))
        assertEquals(0.7804, k.skor)
        assertTrue(srv.govdeler.last().contains("semantik_karar_ara"))
        assertTrue(srv.govdeler.last().contains("\"aday_sayisi\":15"))
        c.kararGetir("1241028400") // sunucudan gelen kimlik açılabilir
    }

    @Test fun kisiselVeriGonderilmez() {
        val srv = Sunucu(ornek)
        val c = KendiYargiClient(cfg, http = srv)
        val vault = MaskingEngine().mask("Davacı Gülizar TOPRAKLI").vault
        assertFailsWith<BlockedQueryException> { c.semantikAra(listOf("kira tespiti"), "Topraklı kira tespiti davası", vault = vault) }
        assertFailsWith<BlockedQueryException> { c.semantikAra(listOf("12345678950"), "kira tespiti") }
        assertTrue(srv.govdeler.isEmpty())
    }

    @Test fun sunucuHatasiIstisnaOlur() {
        val c = KendiYargiClient(cfg, http = Sunucu("""{"status":"error","message":"embedding sağlayıcısı yok"}"""))
        assertFailsWith<java.io.IOException> { c.semantikAra(listOf("kira"), "kira tespiti") }
    }

    @Test fun mahkemeTuruTahmini() {
        assertEquals("Yargıtay", KendiYargiClient.mahkemeTuru("hepsi", "Hukuk Genel Kurulu"))
        assertEquals("Danıştay", KendiYargiClient.mahkemeTuru("hepsi", "13. Daire"))
        assertEquals("", KendiYargiClient.mahkemeTuru("hepsi", "İstanbul BAM 5. Hukuk Dairesi"))
    }

    @Test fun anahtarIfadeler() {
        val a = SemantikSorgu.anahtarlar("İstifa eden işçi ihbar tazminatı alabilir mi?")
        assertTrue(a.first() == "istifa AND işçi AND ihbar", a.toString())
        assertTrue("ihbar AND tazminatı" in a, a.toString())
        assertTrue(a.size <= 5)
        assertEquals(listOf("\"kira tespiti\" AND \"hak ve nesafet\""), SemantikSorgu.anahtarlar("\"kira tespiti\" AND \"hak ve nesafet\"").take(1))
        val ek = SemantikSorgu.anahtarlar("[KISI_1] kira ihtar", listOf("\"iki haklı ihtar\" AND tahliye"))
        assertEquals("\"iki haklı ihtar\" AND tahliye", ek.first())
        assertTrue(ek.none { it.contains("KISI") })
        assertEquals("kira tespiti", SemantikSorgu.cumle("[KISI_1] 2024 kira tespiti"))
    }
}
