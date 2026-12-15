package tr.avukatasistan.net

import tr.avukatasistan.audit.MaskAudit
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.Turkish
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Ağ güvenliği: açık belgenin kasasındaki HİÇBİR değer içtihat sorgusuyla sunucuya gidemez.
 * Uydurma belgelerdeki her hassas değer sorguya eklenir; istek ağa hiç çıkmadan engellenmeli.
 */
class CorpusOutboundTest {
    private class RecordingServer : HttpPost {
        val bodies = mutableListOf<String>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            assertEquals("yargi.example.org", url.host, "Yalnızca kullanıcının sunucusuna gidilmeli")
            bodies += body
            val req = Json.parse(body) as Map<*, *>
            val id = req["id"] ?: return Triple(202, emptyMap(), "")
            val result: Any = if (req["method"] == "initialize") mapOf("protocolVersion" to "2025-06-18")
            else mapOf("content" to listOf(mapOf("type" to "text", "text" to "{\"decisions\":[],\"total_records\":0}")))
            return Triple(200, mapOf("Content-Type" to "application/json", "Mcp-Session-Id" to "s1"), Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to result)))
        }
    }

    private val docs = listOf(
        "01-ortakligin-giderilmesi-uzun", "02-is-davasi-kidem-ihbar", "03-sikayet-dilekcesi-ceza", "04-ihtarname-taranmis",
        "05-kira-tahliye-ayni-soyad", "06-trafik-kazasi-bilirkisi", "07-bosanma-velayet-kor",
    )

    private fun res(n: String) = String(javaClass.getResourceAsStream("/sahte-belgeler/$n")!!.readBytes(), Charsets.UTF_8)

    @Test fun everySensitiveValueIsBlockedBeforeTheNetwork() {
        var blocked = 0
        for (d in docs) {
            val vault = MaskingEngine().mask(res("$d.txt")).vault
            val srv = RecordingServer()
            val client = KendiYargiClient(ServerConfig("https://yargi.example.org/mcp"), http = srv)
            // "No: 211/7" gibi tek başına kimseyi tanıtmayan kapı/daire numaraları hariç; sokak/mahalle adları dahil.
            val values = MaskAudit.parseExpected(res("$d.beklenen.tsv"))
                .filter { it.type != MaskAudit.KORU && !(it.type == "ADRES" && Regex("^(No|Daire|Kat)\\b").containsMatchIn(it.value)) }
            for (e in values) {
                // Ad parçaları Türkçe ekle de denenir ("Yılmaz'ın").
                val variants = listOf("kira alacağı ${e.value}", "${e.value} tapu iptali") +
                    if (e.type == "KISI") listOf("${Turkish.lower(e.value)}'ın muvazaa davası") else emptyList()
                for (q in variants) {
                    try {
                        client.kararAra(q, vault = vault)
                        fail("$d: sorgu engellenmedi (${e.type}): $q")
                    } catch (_: BlockedQueryException) {
                        blocked++
                    }
                }
            }
            assertTrue(srv.bodies.isEmpty(), "$d: engellenen sorgular ağa çıkmamalı")
        }
        println("Engellenen kişisel veri içeren sorgu: $blocked")
    }

    @Test fun cleanLegalQueriesPassAndCarryNoVaultValue() {
        val vault = MaskingEngine().mask(res("01-ortakligin-giderilmesi-uzun.txt")).vault
        val srv = RecordingServer()
        val client = KendiYargiClient(ServerConfig("https://yargi.example.org/mcp"), http = srv)
        for (q in listOf("muris muvazaası tapu iptali", "\"ortaklığın giderilmesi\" AND satış", "kıdem tazminatı haklı fesih", "destekten yoksun kalma aktüerya")) {
            client.kararAra(q, "yargitay", vault = vault)
        }
        val sent = srv.bodies.joinToString("\n")
        for ((_, v) in vault.entries()) assertTrue(!sent.contains(v, ignoreCase = true), "Kasadaki değer gönderildi: ${v.take(1)}…")
        assertEquals(6, srv.bodies.size) // initialize + initialized + 4 sorgu
    }
}
