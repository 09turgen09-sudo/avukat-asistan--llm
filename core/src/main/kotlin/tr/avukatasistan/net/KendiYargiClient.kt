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
    /** Anlamsal aramada soruya en yakın pasajın kısa alıntısı (anahtar kelime aramasında boş). */
    val ozet: String = "",
    /** Anlamsal benzerlik puanı (0-1); anahtar kelime aramasında null. */
    val skor: Double? = null,
)

data class AramaSonucu(val kararlar: List<KararOzet>, val toplam: Int, val anlamsal: Boolean = false)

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
        val leaks = guard.check(operatorsuz(query), vault)
        return if (leaks.isEmpty()) null else "Sorguda kişisel veri olabilir: " + leaks.joinToString { "${it.reason}: ${it.sample}" }
    }

    @Synchronized
    fun kararAra(sorgu: String, mahkeme: String = "hepsi", sayfa: Int = 1, vault: MaskingVault? = null): AramaSonucu {
        val leaks = guard.check(operatorsuz(sorgu), vault)
        if (leaks.isNotEmpty()) throw BlockedQueryException("Sorgu cihazdan çıkamaz: kişisel veri içeriyor", leaks)
        require(mahkeme in MAHKEMELER) { "Geçersiz mahkeme" }
        val text = callTool("karar_ara", mapOf("sorgu" to sorgu, "mahkeme" to mahkeme, "sayfa" to sayfa))
        return parseArama(text).also { r -> r.kararlar.forEach { seenIds += it.documentId } }
    }

    /**
     * Anlamsal (semantik) arama: sunucu her anahtar ifadeyle aday kararları toplar, tam metinleri parçalara bölüp
     * [detayliSorgu]'ya en yakın olanları sıralar. Anahtar kelime aramasının "kelimesi geçen ama konusu başka"
     * kararlarını eler. Yavaştır (aday başına ~3.5 sn), bu yüzden aday sayısı düşük tutulur.
     * Anahtar ifadelerin ve sorgu cümlesinin HER biri gönderilmeden önce denetlenir.
     */
    @Synchronized
    fun semantikAra(
        anahtarlar: List<String>,
        detayliSorgu: String,
        mahkeme: String = "hepsi",
        sonucSayisi: Int = 10,
        adaySayisi: Int = 15,
        vault: MaskingVault? = null,
    ): AramaSonucu {
        val temiz = anahtarlar.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(6)
        require(temiz.isNotEmpty() && detayliSorgu.isNotBlank()) { "Arama ifadesi boş" }
        require(mahkeme in MAHKEMELER) { "Geçersiz mahkeme" }
        val leaks = (temiz + detayliSorgu).flatMap { guard.check(operatorsuz(it), vault) }
        if (leaks.isNotEmpty()) throw BlockedQueryException("Sorgu cihazdan çıkamaz: kişisel veri içeriyor", leaks)
        val text = callTool(
            "semantik_karar_ara",
            mapOf(
                "anahtar_kelimeler" to temiz, "detayli_sorgu" to detayliSorgu.trim().take(1000), "mahkeme" to mahkeme,
                "sonuc_sayisi" to sonucSayisi.coerceIn(1, 30), "aday_sayisi" to adaySayisi.coerceIn(5, 60),
            ),
        )
        return parseSemantik(text, mahkeme).also { r -> r.kararlar.forEach { seenIds += it.documentId } }
    }

    @Synchronized
    fun kararGetir(documentId: String, azamiKarakter: Int = 15000): String {
        // Kimlik kullanıcıdan değil sunucudan gelmeli; böylece bu alandan veri sızdırılamaz.
        require(documentId in seenIds && documentId.all { it.isLetterOrDigit() || it == '-' }) { "Bilinmeyen karar kimliği" }
        return callTool("karar_getir", mapOf("document_id" to documentId, "azami_karakter" to azamiKarakter))
    }

    /**
     * Sohbete kaynak olacak karar özeti: önce mahkemenin gerekçesi; gerekçe kısa ya da kalıp cümleden ibaretse
     * (Yargıtay onamalarında sık) alt derece kararının aktarımı da eklenir. Kimlik yine yalnızca sunucudan gelmiş olabilir.
     */
    @Synchronized
    fun kararKaynagi(k: KararOzet, azamiKarakter: Int = 1800, odak: String? = null): IctihatKaynagi {
        require(k.documentId in seenIds && k.documentId.all { it.isLetterOrDigit() || it == '-' }) { "Bilinmeyen karar kimliği" }
        fun bolum(b: String, azami: Int) = KaynakMetni.karar(
            callTool("karar_getir", mapOf("document_id" to k.documentId, "bolum" to b, "azami_karakter" to azami)),
        )
        val gerekce = bolum("gerekce", azamiKarakter)
        var metin = gerekce
        // Uzun gerekçede asıl hüküm sonlarda kalabiliyor (telefon testi: "ihbar tazminatına hak kazanması mümkün olmaz"
        // cümlesi gerekçenin %66'sındaydı). Odak verilmişse o ifadelerin geçtiği pasajlar alınır.
        if (!odak.isNullOrBlank() && gerekce.length >= azamiKarakter - 50) {
            val leaks = guard.check(operatorsuz(odak))
            if (leaks.isNotEmpty()) throw BlockedQueryException("Odak ifadesi cihazdan çıkamaz", leaks)
            val pasaj = KaynakMetni.karar(
                callTool("karar_getir", mapOf("document_id" to k.documentId, "aranan" to odak, "azami_karakter" to azamiKarakter)),
            )
            if (pasaj.isNotBlank()) metin = (gerekce.take(500).trimEnd() + " …\n" + pasaj).take(azamiKarakter)
        }
        if (KaynakMetni.kalipGerekce(gerekce)) {
            // Onama kararında asıl gerekçe alt derece kararının aktarımındadır; kalıp cümleler yer kaplamasın.
            val ozet = KaynakMetni.kalipsiz(gerekce)
            val alt = bolum("alt_derece", azamiKarakter - ozet.length)
            if (alt.isNotBlank()) metin = listOf(ozet, "Alt derece kararının aktarımı (Yargıtay onadı): $alt").filter { it.isNotBlank() }.joinToString("\n")
        }
        if (metin.isBlank()) metin = KaynakMetni.karar(callTool("karar_getir", mapOf("document_id" to k.documentId, "azami_karakter" to azamiKarakter)))
        return IctihatKaynagi(KaynakMetni.kunye(k), metin.take(azamiKarakter), IctihatKaynagi.Tur.KARAR)
    }

    /** Kanun maddesinin yürürlükteki metni. Yalnızca numara gider (kanun no ve madde no biçim denetiminden geçer). */
    @Synchronized
    fun kanunMaddesi(kanunNo: String, maddeNo: String, azamiKarakter: Int = 2500): IctihatKaynagi {
        val kn = kanunNo.trim()
        val mn = maddeNo.trim().lowercase().replace(Regex("\\s+"), " ")
        require(KANUN_NO.matches(kn)) { "Kanun numarası yalnızca rakam olmalı (ör. 6098)" }
        require(MADDE_NO.matches(mn)) { "Madde numarası geçersiz (ör. 352, ek 2, geçici 10)" }
        val metin = KaynakMetni.madde(callTool("mevzuat_madde_getir", mapOf("kanun_no" to kn, "madde_no" to mn)))
        if (metin.isBlank()) throw IOException("Madde bulunamadı: $kn sayılı kanun madde $mn")
        return IctihatKaynagi(KaynakMetni.maddeKunye(kn, mn), metin.take(azamiKarakter), IctihatKaynagi.Tur.MEVZUAT)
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

    internal fun parseSemantik(text: String, mahkeme: String): AramaSonucu {
        val root = Json.parse(text) as? Map<*, *> ?: throw IOException("Anlamsal arama yanıtı anlaşılamadı")
        val durum = root["status"]?.toString()
        if (durum != null && durum != "ok") throw IOException("Anlamsal arama yapılamadı: ${(root["message"] ?: root["error"] ?: durum).toString().take(200)}")
        val list = (root["results"] as? List<*>).orEmpty().mapNotNull { d ->
            val m = d as? Map<*, *> ?: return@mapNotNull null
            val id = (m["document_id"] ?: m["documentId"])?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val daire = (m["court"] ?: m["kaynak_turu"] ?: m["birimAdi"])?.toString().orEmpty()
            KararOzet(
                documentId = id,
                daire = daire,
                esasNo = (m["esasNo"] ?: m["reference"])?.toString().orEmpty(),
                kararNo = m["kararNo"]?.toString().orEmpty(),
                tarih = (m["karar_tarihi"] ?: m["tarih"] ?: m["kararTarihiStr"])?.toString().orEmpty(),
                tur = mahkemeTuru(mahkeme, daire),
                ozet = m["snippet"]?.toString().orEmpty().replace(Regex("\\s+"), " ").trim().take(400),
                skor = (m["score"] as? Number)?.toDouble(),
            )
        }
        return AramaSonucu(list, (root["candidate_count"] as? Number)?.toInt() ?: list.size, anlamsal = true)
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
        /** Anlamsal arama sonucunda mahkeme türü gelmiyor; künyede "Yargıtay"/"Danıştay" yazsın diye tahmin edilir. */
        internal fun mahkemeTuru(mahkeme: String, daire: String): String = when (mahkeme) {
            "yargitay" -> "Yargıtay"
            "danistay" -> "Danıştay"
            "istinaf", "yerel", "kyb" -> ""
            else -> when {
                Regex("^\\d+\\. (Hukuk|Ceza) Dairesi$|^(Hukuk|Ceza) Genel Kurulu$").containsMatchIn(daire.trim()) -> "Yargıtay"
                Regex("^\\d+\\. Daire$|Dava Daireleri Kurulu").containsMatchIn(daire.trim()) -> "Danıştay"
                else -> ""
            }
        }
        val MAHKEMELER = listOf("hepsi", "yargitay", "danistay", "yerel", "istinaf", "kyb")
        /** Arama işleçleri (AND/OR/NOT) kişi adı sanılmasın diye denetimden önce çıkarılır; kullanıcı metni aynen denetlenir. */
        internal fun operatorsuz(q: String) = q.replace(Regex("\\b(AND|OR|NOT)\\b"), " ")
        private val KANUN_NO = Regex("\\d{1,5}")
        private val MADDE_NO = Regex("((ek|geçici) )?\\d{1,4}(/[a-zçğıöşü])?")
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
