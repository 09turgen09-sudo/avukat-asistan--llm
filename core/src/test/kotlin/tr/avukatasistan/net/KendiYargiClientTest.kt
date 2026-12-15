package tr.avukatasistan.net

import tr.avukatasistan.mask.MaskingEngine
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KendiYargiClientTest {
    private val sample = """{"decisions":[{"documentId":"1231758000","itemType":{"name":"YARGITAYKARARI","description":"Yargıtay Kararı"},"birimAdi":"3. Hukuk Dairesi","kararTarihiStr":"17.06.2026","kararNo":"2026/3879","esasNo":"2026/546"}],"total_records":340,"requested_page":1}"""

    private class FakeServer(val sse: Boolean = false, val toolText: String) : HttpPost {
        val bodies = mutableListOf<String>()
        val headers = mutableListOf<Map<String, String>>()
        override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
            bodies += body; this.headers += headers
            val req = Json.parse(body) as Map<*, *>
            val id = req["id"] ?: return Triple(202, emptyMap(), "")
            val result: Any = if (req["method"] == "initialize") mapOf("protocolVersion" to "2025-06-18")
            else mapOf("content" to listOf(mapOf("type" to "text", "text" to toolText)))
            val json = Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to result))
            return if (sse) Triple(200, mapOf("Content-Type" to "text/event-stream", "mcp-session-id" to "abc"), "event: message\ndata: $json\n\n")
            else Triple(200, mapOf("Content-Type" to "application/json", "Mcp-Session-Id" to "abc"), json)
        }
    }

    private val cfg = ServerConfig("https://yargi.example.org/mcp", "gizli")

    @Test fun searchParsesResultsOverSse() {
        val srv = FakeServer(sse = true, toolText = sample)
        val c = KendiYargiClient(cfg, http = srv)
        val r = c.kararAra("\"kira tespiti\" AND \"hak ve nesafet\"", "yargitay")
        assertEquals(340, r.toplam)
        assertEquals("1231758000", r.kararlar.single().documentId)
        assertEquals("3. Hukuk Dairesi", r.kararlar.single().daire)
        assertEquals(3, srv.bodies.size) // initialize, initialized, tools/call
        assertEquals("abc", srv.headers.last()["Mcp-Session-Id"])
        assertEquals("Bearer gizli", srv.headers.last()["Authorization"])
        c.kararGetir("1231758000")
        assertTrue(srv.bodies.last().contains("karar_getir"))
    }

    @Test fun personalDataNeverLeavesDevice() {
        val srv = FakeServer(toolText = sample)
        val c = KendiYargiClient(cfg, http = srv)
        assertFailsWith<BlockedQueryException> { c.kararAra("Ayşe Kaya kira alacağı 12345678950") }
        val vault = MaskingEngine().mask("Davacı Gülizar TOPRAKLI").vault
        assertFailsWith<BlockedQueryException> { c.kararAra("topraklı kira tespiti", vault = vault) }
        assertTrue(srv.bodies.isEmpty(), "Hiçbir istek gönderilmemeli")
    }

    @Test fun unknownDocumentIdRefused() {
        val c = KendiYargiClient(cfg, http = FakeServer(toolText = sample))
        assertFailsWith<IllegalArgumentException> { c.kararGetir("12345678950") }
    }

    @Test fun onlyHttpsAllowed() {
        assertFailsWith<IllegalArgumentException> { ServerConfig("http://yargi.example.org/mcp").url }
        assertFailsWith<IllegalArgumentException> { ServerConfig("https://u:p@yargi.example.org/mcp").url }
    }

    @Test fun jsonRoundTrip() {
        val v = mapOf("a" to listOf(1L, 2.5, true, null, "ş\"\n\u0001"), "b" to emptyMap<String, Any>())
        assertEquals(v, Json.parse(Json.write(v)))
        assertEquals("é", (Json.parse("\"\\u00e9\"")))
    }
}
