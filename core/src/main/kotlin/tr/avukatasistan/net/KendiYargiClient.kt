package tr.avukatasistan.net

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Kendi Yargı sunucusu ayarı. Yalnızca HTTPS ve yalnızca bu adres. */
data class ServerConfig(val endpoint: String, val bearerToken: String = "") {
    val url: URL by lazy {
        val u = URI(SunucuAdresi.duzelt(endpoint).let { it.adres ?: throw IllegalArgumentException(it.hata) })
        require(u.scheme.equals("https", ignoreCase = true)) { "Sunucu adresi https:// ile başlamalı" }
        require(!u.host.isNullOrBlank()) { "Sunucu adresi geçersiz" }
        require(u.userInfo == null) { "Adreste kullanıcı adı/parola olmamalı" }
        u.toURL()
    }
}

data class KararOzet(
    val documentId: String,
    val daire: String,
    val esasNo: String,
    val kararNo: String,
    val tarih: String,
    val tur: String,
)

data class AramaSonucu(val kararlar: List<KararOzet>, val toplam: Int)

/** Gönderim, ağa çıkmadan önce engellendi. */
class BlockedQueryException(message: String, val leaks: List<OutboundGuard.Leak>) : SecurityException(message)

/** Ağ katmanı (testte sahte sunucu verilebilir). Uygulama ağa YALNIZCA bu arayüzle çıkar. */
fun interface HttpPost {
    /** @return (HTTP durum kodu, yanıt başlıkları, gövde) */
    fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String>
}

/**
 * Kullanıcının kendi Kendi Yargı MCP sunucusuna içtihat sorgusu gönderir (MCP "streamable HTTP").
 *
 * Sıfır sızıntı kuralları:
 *  - Kullanıcının yazdığı her metin gönderilmeden önce [OutboundGuard.requireSafe] ile denetlenir;
 *    kişisel veri ya da açık dosyanın kasasındaki bir değer varsa istek HİÇ gönderilmez.
 *  - Yalnızca [ServerConfig] adresine, yalnızca HTTPS ile gidilir; yönlendirme izlenmez.
 *  - Belge kimlikleri yalnızca sunucunun bu oturumda döndürdüğü kimlikler olabilir.
 */
class KendiYargiClient(
    private val config: ServerConfig,
    private val guard: OutboundGuard = OutboundGuard(),
    private val http: HttpPost = UrlConnectionPost,
) {
    private var sessionId: String? = null
    private var nextId = 1
    private val seenIds = HashSet<String>()

    /** Sorguyu denetler; sorun yoksa null, varsa okunur açıklama döner (gönderim yapılmaz). */
    fun preview(query: String, vault: MaskingVault?): String? {
        val leaks = guard.check(query, vault)
        return if (leaks.isEmpty()) null else "Sorguda kişisel veri olabilir: " + leaks.joinToString { "${it.reason}: ${it.sample}" }
    }

    @Synchronized
    fun kararAra(sorgu: String, mahkeme: String = "hepsi", sayfa: Int = 1, vault: MaskingVault? = null): AramaSonucu {
        val leaks = guard.check(sorgu, vault)
        if (leaks.isNotEmpty()) throw BlockedQueryException("Sorgu cihazdan çıkamaz: kişisel veri içeriyor", leaks)
        require(mahkeme in MAHKEMELER) { "Geçersiz mahkeme" }
        val text = callTool("karar_ara", mapOf("sorgu" to sorgu, "mahkeme" to mahkeme, "sayfa" to sayfa))
        return parseArama(text).also { r -> r.kararlar.forEach { seenIds += it.documentId } }
    }

    @Synchronized
    fun kararGetir(documentId: String, azamiKarakter: Int = 15000): String {
        // Kimlik kullanıcıdan değil sunucudan gelmeli; böylece bu alandan veri sızdırılamaz.
        require(documentId in seenIds && documentId.all { it.isLetterOrDigit() || it == '-' }) { "Bilinmeyen karar kimliği" }
        return callTool("karar_getir", mapOf("document_id" to documentId, "azami_karakter" to azamiKarakter))
    }

    /** Yalnızca el sıkışır (kullanıcı metni gitmez); sunucunun kendini tanıttığı adı döndürür. */
    @Synchronized
    fun selamlas(): String {
        sessionId = null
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
        return ((result["serverInfo"] as? Map<*, *>)?.get("name") ?: "").toString().take(80)
    }

    internal fun parseArama(text: String): AramaSonucu {
        val root = Json.parse(text) as? Map<*, *> ?: return AramaSonucu(emptyList(), 0)
        val list = (root["decisions"] as? List<*>).orEmpty().mapNotNull { d ->
            val m = d as? Map<*, *> ?: return@mapNotNull null
            KararOzet(
                documentId = m["documentId"]?.toString() ?: return@mapNotNull null,
                daire = m["birimAdi"]?.toString().orEmpty(),
                esasNo = m["esasNo"]?.toString().orEmpty(),
                kararNo = m["kararNo"]?.toString().orEmpty(),
                tarih = m["kararTarihiStr"]?.toString().orEmpty(),
                tur = ((m["itemType"] as? Map<*, *>)?.get("description"))?.toString().orEmpty(),
            )
        }
        return AramaSonucu(list, (root["total_records"] as? Number)?.toInt() ?: list.size)
    }

    private fun callTool(name: String, args: Map<String, Any?>): String {
        if (sessionId == null) initialize()
        val res = rpc("tools/call", mapOf("name" to name, "arguments" to args))
        val result = res["result"] as? Map<*, *> ?: throw IOException("Sunucu hatası: ${errorText(res)}")
        val content = (result["content"] as? List<*>).orEmpty()
        val text = content.mapNotNull { (it as? Map<*, *>)?.takeIf { c -> c["type"] == "text" }?.get("text")?.toString() }.joinToString("\n")
        if (result["isError"] == true) throw IOException("Sunucu aracı hata verdi: ${text.take(300)}")
        return text
    }

    private fun initialize() {
        val res = rpc(
            "initialize",
            mapOf(
                "protocolVersion" to "2025-06-18",
                "capabilities" to emptyMap<String, Any>(),
                "clientInfo" to mapOf("name" to "avukat-asistan", "version" to "0.1"),
            ),
        )
        if (res["result"] == null) throw IOException("Sunucuya bağlanılamadı: ${errorText(res)}")
        notify("notifications/initialized")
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

    companion object {
        val MAHKEMELER = listOf("hepsi", "yargitay", "danistay", "yerel", "istinaf", "kyb")
    }
}

/** java.net ile POST. Yönlendirme izlemez, önbellek kullanmaz, yalnızca HTTPS. */
object UrlConnectionPost : HttpPost {
    override fun post(url: URL, headers: Map<String, String>, body: String): Triple<Int, Map<String, String>, String> {
        require(url.protocol == "https") { "Yalnızca HTTPS" }
        val c = url.openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000
            c.readTimeout = 180_000
            c.requestMethod = "POST"
            c.doOutput = true
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.use { readLimited(it, 8 * 1024 * 1024) }.orEmpty()
            val h = c.headerFields.filterKeys { it != null }.mapValues { it.value.joinToString(",") }
            return Triple(code, h, text)
        } finally {
            c.disconnect()
        }
    }

    // InputStream.readNBytes Android 13 öncesinde yok; elle ve sınırlı okunur.
    private fun readLimited(input: java.io.InputStream, limit: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > limit) throw IOException("Sunucu yanıtı çok büyük")
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }
}
