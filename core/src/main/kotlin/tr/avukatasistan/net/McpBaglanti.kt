package tr.avukatasistan.net

import java.io.IOException

/**
 * Bir MCP sunucusuna ("streamable HTTP", JSON-RPC) ham bağlantı: el sıkışma, araç listesi ve araç çağrısı.
 * İçerik denetimi YAPMAZ; çağıran taraf (ör. [KendiYargiClient], büyük model araç köprüsü) her metni
 * göndermeden önce OutboundGuard ile denetlemelidir. Yalnızca [config] adresine, yalnızca HTTPS ile gidilir.
 */
class McpBaglanti(private val config: ServerConfig, private val http: HttpPost = UrlConnectionPost) {
    private var sessionId: String? = null
    private var nextId = 1

    /** El sıkışır; sunucunun kendini tanıttığı adı döndürür. */
    @Synchronized
    fun selamlas(): String {
        sessionId = null
        val result = initialize()
        return ((result["serverInfo"] as? Map<*, *>)?.get("name") ?: "").toString().take(80)
    }

    /** Sunucunun araçları: ad, açıklama ve JSON şeması (inputSchema). */
    @Synchronized
    fun araclar(): List<Map<*, *>> {
        if (sessionId == null) initialize()
        val out = ArrayList<Map<*, *>>()
        var cursor: String? = null
        repeat(10) {
            val res = rpc("tools/list", if (cursor == null) emptyMap() else mapOf("cursor" to cursor))
            val result = res["result"] as? Map<*, *> ?: throw IOException("Araç listesi alınamadı: ${errorText(res)}")
            (result["tools"] as? List<*>).orEmpty().mapNotNullTo(out) { it as? Map<*, *> }
            cursor = result["nextCursor"]?.toString()?.takeIf { it.isNotBlank() } ?: return out
        }
        return out
    }

    /** Aracı çağırır, metin içeriğini döndürür. Sunucu aracı hata verirse IOException. */
    @Synchronized
    fun cagir(name: String, args: Map<String, Any?>): String {
        if (sessionId == null) initialize()
        val res = rpc("tools/call", mapOf("name" to name, "arguments" to args))
        val result = res["result"] as? Map<*, *> ?: throw IOException("Sunucu hatası: ${errorText(res)}")
        val content = (result["content"] as? List<*>).orEmpty()
        val text = content.mapNotNull { (it as? Map<*, *>)?.takeIf { c -> c["type"] == "text" }?.get("text")?.toString() }.joinToString("\n")
        if (result["isError"] == true) throw IOException("Sunucu aracı hata verdi: ${text.take(300)}")
        return text
    }

    private fun initialize(): Map<*, *> {
        val res = rpc(
            "initialize",
            mapOf(
                "protocolVersion" to "2025-06-18",
                "capabilities" to emptyMap<String, Any>(),
                "clientInfo" to mapOf("name" to "avukat-asistan", "version" to "0.1"),
            ),
        )
        val result = res["result"] as? Map<*, *> ?: throw IOException("Sunucuya bağlanılamadı: ${errorText(res)}")
        notify("notifications/initialized")
        return result
    }

    private fun rpc(method: String, params: Map<String, Any?>): Map<*, *> {
        val id = nextId++
        val body = Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "method" to method, "params" to params))
        val (code, headers, resp) = http.post(config.url, baseHeaders(), body)
        headers.entries.firstOrNull { it.key.equals("mcp-session-id", true) }?.let { sessionId = it.value }
        if (code == 404 && sessionId != null && method != "initialize") {
            sessionId = null; initialize(); return rpc(method, params)
        }
        if (code !in 200..299) throw IOException("Sunucu HTTP $code döndürdü")
        return extractJson(resp, headers, id)
    }

    private fun notify(method: String) {
        val body = Json.write(mapOf("jsonrpc" to "2.0", "method" to method))
        http.post(config.url, baseHeaders(), body)
    }

    private fun baseHeaders(): Map<String, String> = buildMap {
        put("Content-Type", "application/json")
        put("Accept", "application/json, text/event-stream")
        put("MCP-Protocol-Version", "2025-06-18")
        sessionId?.let { put("Mcp-Session-Id", it) }
        if (config.bearerToken.isNotBlank()) put("Authorization", "Bearer ${config.bearerToken.trim()}")
    }

    /** Yanıt düz JSON ya da SSE ("data: {...}") olabilir. */
    internal fun extractJson(resp: String, headers: Map<String, String>, id: Int): Map<*, *> {
        val isSse = headers.entries.any { it.key.equals("content-type", true) && it.value.contains("event-stream") } ||
            resp.trimStart().startsWith("event:") || resp.trimStart().startsWith("data:")
        val candidates = if (isSse) {
            resp.split(Regex("\\r?\\n\\r?\\n")).mapNotNull { ev ->
                ev.lines().filter { it.startsWith("data:") }.joinToString("\n") { it.removePrefix("data:").trimStart() }.ifBlank { null }
            }
        } else listOf(resp)
        for (c in candidates.asReversed()) {
            val m = runCatching { Json.parse(c) as? Map<*, *> }.getOrNull() ?: continue
            if ((m["id"] as? Number)?.toInt() == id) return m
        }
        throw IOException("Sunucu yanıtı anlaşılamadı")
    }

    private fun errorText(res: Map<*, *>) = ((res["error"] as? Map<*, *>)?.get("message") ?: "bilinmeyen").toString().take(300)
}
