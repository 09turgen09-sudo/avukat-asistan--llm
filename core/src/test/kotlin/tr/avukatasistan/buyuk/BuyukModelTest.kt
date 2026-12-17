package tr.avukatasistan.buyuk

import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.net.HttpPost
import tr.avukatasistan.net.Json
import tr.avukatasistan.net.McpBaglanti
import tr.avukatasistan.net.ServerConfig
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuyukModelTest {
    /** Sahte MCP sunucusu: tools/list ve tools/call; çağrılan sorgular kaydedilir. */
    private class SahteMcp(val araclar: List<String>) : HttpPost {
        val cagrilar = ArrayList<Map<*, *>>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            val m = Json.parse(body) as Map<*, *>
            val id = m["id"] ?: return Triple(202, emptyMap(), "")
            val result: Any = when (m["method"]) {
                "initialize" -> mapOf("serverInfo" to mapOf("name" to "sahte"))
                "tools/list" -> mapOf("tools" to araclar.map { mapOf("name" to it, "description" to "$it aracı", "inputSchema" to mapOf("type" to "object")) })
                "tools/call" -> {
                    cagrilar += (m["params"] as Map<*, *>)
                    mapOf("content" to listOf(mapOf("type" to "text", "text" to "SONUÇ: Yargıtay 11. HD, E. 2023/100, K. 2024/200")))
                }
                else -> emptyMap<String, Any>()
            }
            return Triple(200, mapOf("Mcp-Session-Id" to "s1"), Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to result)))
        }
    }

    /** Sahte OpenRouter: sırayla verilen yanıtları döndürür; gelen gövdeleri kaydeder. */
    private class SahteOpenRouter(val yanitlar: List<String>) : HttpPost {
        val govdeler = ArrayList<String>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            require(url.host == "openrouter.ai")
            govdeler += body
            return Triple(200, emptyMap(), yanitlar[govdeler.size - 1])
        }
    }

    private fun aracYaniti(ad: String, args: String) = Json.write(
        mapOf(
            "choices" to listOf(mapOf("finish_reason" to "tool_calls", "message" to mapOf("content" to "", "tool_calls" to listOf(mapOf("id" to "c1", "type" to "function", "function" to mapOf("name" to ad, "arguments" to args)))))),
            "usage" to mapOf("prompt_tokens" to 100, "completion_tokens" to 10, "cost" to 0.001),
        ),
    )

    private fun metinYaniti(t: String, bitis: String = "stop") = Json.write(
        mapOf("choices" to listOf(mapOf("finish_reason" to bitis, "message" to mapOf("content" to t))), "usage" to mapOf("prompt_tokens" to 200, "completion_tokens" to 50, "cost" to 0.002)),
    )

    private fun kopru(mcp: SahteMcp, vaultBelge: Pair<tr.avukatasistan.mask.MaskingVault?, String> = null to "") = AracKoprusu(
        listOf(AracSunucusu("Kendi Yargı", McpBaglanti(ServerConfig("https://ornek.test/mcp"), mcp), AracKoprusu.KENDI_YARGI_ARACLARI)),
        vaultBelge.first, vaultBelge.second,
    )

    @Test fun istekZdrZorunluVeYalnizIzinliAraclar() {
        val mcp = SahteMcp(listOf("semantik_karar_ara", "tehlikeli_arac"))
        val or = SahteOpenRouter(listOf(aracYaniti("semantik_karar_ara", """{"detayli_sorgu":"kefilin sorumluluğu kefalet sınırı"}"""), metinYaniti("Sonuç: [KISI_1] sorumludur.")))
        val s = BuyukModelAjani(OpenRouterIstemci(OpenRouterAyari("anahtar", "saglayici/model-1"), or), kopru(mcp))
            .calistir(BuyukModelTalimati.GENEL, "[KISI_1] kefil oldu. Sorumluluğu nedir?", null)
        assertEquals("Sonuç: [KISI_1] sorumludur.", s.metin)
        assertEquals(1, mcp.cagrilar.size)
        assertEquals(300, s.girdiToken)
        assertEquals(0.003, s.maliyet!!, 1e-9)
        val ilk = Json.parse(or.govdeler[0]) as Map<*, *>
        assertEquals(mapOf("zdr" to true, "data_collection" to "deny"), ilk["provider"])
        val adlar = (ilk["tools"] as List<*>).map { ((it as Map<*, *>)["function"] as Map<*, *>)["name"] }
        assertEquals(listOf("semantik_karar_ara"), adlar)
        // Araç sonucu ikinci isteğe "tool" mesajı olarak eklendi.
        assertTrue(or.govdeler[1].contains("\"tool_call_id\":\"c1\""))
    }

    @Test fun kisiselVeriliAracSorgusuGonderilmez() {
        val r = MaskingEngine().mask("Davacı Ayşe Kaya, T.C. 10000000146.")
        val gercek = r.vault.originals().first()
        val mcp = SahteMcp(listOf("karar_ara"))
        val k = kopru(mcp, r.vault to r.maskedText).also { it.tanimlar() }
        val cevap = k.calistir(AracCagrisi("c1", "karar_ara", Json.write(mapOf("sorgu" to "$gercek kefalet"))))
        assertTrue(cevap.startsWith("ENGELLENDİ"), cevap)
        assertTrue(mcp.cagrilar.isEmpty())
        assertTrue(k.calistir(AracCagrisi("c2", "bilinmeyen", "{}")).startsWith("HATA"))
    }

    @Test fun sizintiliNotModeleHicGitmez() {
        val r = MaskingEngine().mask("Davacı Ayşe Kaya")
        val gercek = r.vault.originals().first()
        val or = SahteOpenRouter(emptyList())
        assertFailsWith<OutboundGuard.LeakException> {
            BuyukModelAjani(OpenRouterIstemci(OpenRouterAyari("k", "a/b"), or), kopru(SahteMcp(emptyList()))).calistir("s", "$gercek borçlu mu?", r.vault)
        }
        assertTrue(or.govdeler.isEmpty())
    }

    @Test fun karArgumanlariArastirmayiEngellemez() {
        // Karar künyesi ve belge kimliği kişisel veri sayılmamalı (doğrulama ve okuma araçları çalışabilsin).
        val mcp = SahteMcp(listOf("karar_dogrula", "karar_getir"))
        val k = kopru(mcp).also { it.tanimlar() }
        val a = k.calistir(AracCagrisi("1", "karar_dogrula", """{"daire":"11. Hukuk Dairesi","esas_no":"2023/100","karar_no":"2024/200"}"""))
        assertFalse(a.startsWith("ENGELLENDİ"), a)
        val b = k.calistir(AracCagrisi("2", "karar_getir", """{"document_id":"1123456789"}"""))
        assertFalse(b.startsWith("ENGELLENDİ"), b)
    }

    @Test fun belgedeAraYalnizMaskeliMetinde() {
        val k = AracKoprusu(emptyList(), null, "Giriş paragrafı.\n\nKredi sözleşmesi 1.3.2024 tarihinde [KISI_1] ile imzalandı.\n\nAlakasız son.")
        val t = k.tanimlar().map { ((it["function"] as Map<*, *>)["name"]) }
        assertEquals(listOf(AracKoprusu.BELGEDE_ARA), t)
        val c = k.calistir(AracCagrisi("1", AracKoprusu.BELGEDE_ARA, """{"ifade":"kredi sözleşmesi"}"""))
        assertTrue(c.contains("[KISI_1]") && !c.contains("Alakasız"), c)
    }

    @Test fun beceriTalimatiYuklenir() {
        assertEquals("bilgi-notu", BuyukModelTalimati.beceriAdi("İSTENEN ÜRÜN: Bilgi notu (Hukuk) · beceri: bilgi-notu"))
        val t = BuyukModelTalimati.icin("hukuki-mutalaa")
        assertTrue(t.contains("BECERİ TALİMATI: hukuki-mutalaa") && !t.contains("\nname: hukuki-mutalaa"))
        val y = BuyukModelTalimati.icin("yok-boyle-beceri", java.time.LocalDate.of(2026, 12, 17))
        assertTrue(y.startsWith(BuyukModelTalimati.GENEL) && y.contains("BUGÜN: 17.12.2026") && !y.contains("BECERİ TALİMATI"), y.takeLast(200))
        assertFailsWith<IllegalArgumentException> { OpenRouterAyari("k", "gecersiz model") }
    }

    @Test fun urundeArastirmaZorunluVeKesilenMetinDevamEder() {
        val mcp = SahteMcp(listOf("mevzuat_madde_getir"))
        val or = SahteOpenRouter(listOf(
            metinYaniti("Dilekçe (araştırmasız)"),
            aracYaniti("mevzuat_madde_getir", """{"kanun_no":"1475","madde_no":"14"}"""),
            metinYaniti("CEVAP DİLEKÇESİ birinci kısım ", "length"),
            metinYaniti("ikinci kısım."),
        ))
        val s = BuyukModelAjani(OpenRouterIstemci(OpenRouterAyari("k", "anthropic/claude-x"), or), kopru(mcp))
            .calistir(BuyukModelTalimati.icin("hukuk-yargilamasi-dilekceleri"), "devir notu", null, azamiToken = 16000, arastirmaZorunlu = true)
        assertEquals("CEVAP DİLEKÇESİ birinci kısım ikinci kısım.", s.metin)
        assertEquals(1, mcp.cagrilar.size)
        assertTrue(s.uyarilar.isEmpty(), s.uyarilar.toString())
        assertTrue(or.govdeler[1].contains("Yazmadan önce araştır"))
        // Anthropic modelinde sistem talimatı önbelleğe işaretlenir; azami token istekte.
        val ilk = Json.parse(or.govdeler[0]) as Map<*, *>
        assertTrue(or.govdeler[0].contains("\"cache_control\":{\"type\":\"ephemeral\"}"))
        assertEquals(16000, (ilk["max_tokens"] as Number).toInt())
        assertFalse(or.govdeler[3].contains("\"tools\""))
    }

    @Test fun aracButcesiDolunacaYazmayaGecer() {
        val mcp = SahteMcp(listOf("karar_ara"))
        val or = SahteOpenRouter(List(3) { aracYaniti("karar_ara", """{"sorgu":"kefalet"}""") } + metinYaniti("Cevap."))
        val s = BuyukModelAjani(OpenRouterIstemci(OpenRouterAyari("k", "anthropic/claude-x"), or), kopru(mcp), azamiArac = 3)
            .calistir("sistem", "soru", null)
        assertEquals("Cevap.", s.metin)
        assertEquals(3, mcp.cagrilar.size)
        assertEquals(4, or.govdeler.size)
        assertFalse(or.govdeler.last().contains("\"tools\""))
        // Son mesaj (araç sonucu) da önbellek işareti taşır: döngüde önceki turun önbelleği okunur.
        val son = ((Json.parse(or.govdeler[2]) as Map<*, *>)["messages"] as List<*>).last() as Map<*, *>
        assertEquals("tool", son["role"])
        assertTrue(Json.write(son).contains("cache_control"), Json.write(son))
    }
}
