package tr.avukatasistan.net

import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KaynakTest {
    private val arama = """{"decisions":[{"documentId":"1231866600","itemType":{"name":"YARGITAYKARARI","description":"Yargıtay Kararı"},"birimAdi":"3. Hukuk Dairesi","kararTarihiStr":"18.06.2026","kararNo":"2026/3938","esasNo":"2026/186"}],"total_records":1}"""

    /** Araç adına ve "bolum" argümanına göre farklı metin döndüren uydurma sunucu. */
    private class Sunucu(val cevaplar: (String, Map<*, *>) -> String) : HttpPost {
        val cagrilar = mutableListOf<Pair<String, Map<*, *>>>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            val req = Json.parse(body) as Map<*, *>
            val id = req["id"] ?: return Triple(202, emptyMap(), "")
            val result: Any = if (req["method"] == "initialize") mapOf("protocolVersion" to "2025-06-18") else {
                val p = req["params"] as Map<*, *>
                val ad = p["name"].toString(); val args = p["arguments"] as Map<*, *>
                cagrilar += ad to args
                mapOf("content" to listOf(mapOf("type" to "text", "text" to cevaplar(ad, args))))
            }
            return Triple(200, mapOf("Content-Type" to "application/json"), Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to result)))
        }
    }

    private val cfg = ServerConfig("https://yargi.example.org/mcp")

    @Test fun kararKaynagiGerekceKisaysaAltDereceyiEkler() {
        val srv = Sunucu { ad, args ->
            when {
                ad == "karar_ara" -> arama
                args["bolum"] == "gerekce" -> Json.write(mapOf("content" to "B. Değerlendirme ve Gerekçe\nUyuşmazlık, iş sözleşmesinin haklı nedenle feshine ilişkindir. Temyizen incelenen karar usul ve kanuna uygun olup temyiz nedenleri bozmayı gerektirecek nitelikte görülmemiştir."))
                args["bolum"] == "alt_derece" -> Json.write(mapOf("content" to "Ücretin ödenmemesi haklı fesih sebebidir; kıdem tazminatı kabul edildi."))
                else -> "{}"
            }
        }
        val c = KendiYargiClient(cfg, http = srv)
        val k = c.kararAra("\"ayıplı araç\"").kararlar.single()
        val kaynak = c.kararKaynagi(k)
        assertEquals("Yargıtay 3. Hukuk Dairesi, E. 2026/186, K. 2026/3938, T. 18.06.2026", kaynak.kunye)
        assertTrue(kaynak.metin.startsWith("Uyuşmazlık, iş sözleşmesinin haklı nedenle feshine ilişkindir."), kaynak.metin)
        assertTrue("usul ve kanuna" !in kaynak.metin)
        assertTrue(kaynak.metin.contains("Alt derece kararının aktarımı (Yargıtay onadı): Ücretin ödenmemesi"))
        assertEquals(listOf("gerekce", "alt_derece"), srv.cagrilar.drop(1).map { it.second["bolum"] })
    }

    @Test fun uzunGerekcedeOdakPasajlariAlinir() {
        val uzun = "Uyuşmazlık, feshe ilişkindir. " + "Genel ilke anlatımı. ".repeat(150)
        val srv = Sunucu { ad, args ->
            when {
                ad == "karar_ara" -> arama
                args["aranan"] != null -> Json.write(mapOf("pasajlar" to listOf(mapOf("metin" to "Fesheden taraf ihbar tazminatına hak kazanamaz."))))
                args["bolum"] == "gerekce" -> Json.write(mapOf("content" to uzun.take(1800)))
                else -> "{}"
            }
        }
        val c = KendiYargiClient(cfg, http = srv)
        val k = c.kararAra("\"ayıplı araç\"").kararlar.single()
        val kaynak = c.kararKaynagi(k, odak = "\"ihbar tazminatına hak\" OR fesih")
        assertTrue(kaynak.metin.startsWith("Uyuşmazlık, feshe ilişkindir."))
        assertTrue(kaynak.metin.contains("Fesheden taraf ihbar tazminatına hak kazanamaz."))
        assertEquals("\"ihbar tazminatına hak\" OR fesih", srv.cagrilar.last().second["aranan"])
        assertFailsWith<BlockedQueryException> { c.kararKaynagi(k, odak = "Ayşe Kaya 12345678950") }
    }

    @Test fun kararKaynagiYalnizcaSunucununVerdigiKimlikle() {
        val c = KendiYargiClient(cfg, http = Sunucu { _, _ -> "{}" })
        assertFailsWith<IllegalArgumentException> { c.kararKaynagi(KararOzet("12345678950", "", "", "", "", "")) }
    }

    @Test fun kanunMaddesiYalnizcaNumaraGonderir() {
        val srv = Sunucu { _, _ -> Json.write(mapOf("content" to "MADDE 352- Kiracı … iki haklı ihtarda bulunulmasına sebep olmuşsa …")) }
        val c = KendiYargiClient(cfg, http = srv)
        val k = c.kanunMaddesi("6098", "352")
        assertEquals("6098 sayılı Türk Borçlar Kanunu madde 352", k.kunye)
        assertTrue(k.metin.startsWith("MADDE 352"))
        assertEquals(mapOf("kanun_no" to "6098", "madde_no" to "352"), srv.cagrilar.single().second)
        assertEquals("geçici 6", (c.kanunMaddesi("1475", "Geçici 6").let { srv.cagrilar.last().second["madde_no"] }))
        assertFailsWith<IllegalArgumentException> { c.kanunMaddesi("Ayşe", "1") }
        assertFailsWith<IllegalArgumentException> { c.kanunMaddesi("6098", "12345678950") }
    }

    @Test fun pasajlarDaOkunur() {
        val raw = Json.write(mapOf("pasajlar" to listOf(mapOf("metin" to "birinci"), mapOf("metin" to "ikinci"))))
        assertEquals("birinci\n…\nikinci", KaynakMetni.karar(raw))
        assertEquals("düz metin", KaynakMetni.karar("düz   metin"))
    }

    @Test fun islecKisiAdiSanilmaz() {
        // Telefonda "ihbar AND temizlik AND kesintisiz" sorgusu "AND" kişi adı sanılıp engelleniyordu.
        val c = KendiYargiClient(cfg, http = Sunucu { _, _ -> arama })
        assertEquals(1, c.kararAra(SorguIyilestirici.iyilestir("ihbar temizlik kesintisiz")).kararlar.size)
        assertFailsWith<BlockedQueryException> { c.kararAra("Ayşe Kaya AND kira") }
    }

    @Test fun duzSorguDaraltilir() {
        assertEquals("ihtar AND tahliye AND kira", SorguIyilestirici.iyilestir("ihtar  tahliye kira"))
        assertEquals("\"iki haklı ihtar\" AND tahliye", SorguIyilestirici.iyilestir("\"iki haklı ihtar\" tahliye"))
        assertEquals("\"yarım tırnak tahliye", SorguIyilestirici.iyilestir("\"yarım tırnak tahliye"))
        assertEquals("kira OR kiracı", SorguIyilestirici.iyilestir("kira OR kiracı"))
        assertEquals("muvazaa", SorguIyilestirici.iyilestir("muvazaa"))
    }
}
