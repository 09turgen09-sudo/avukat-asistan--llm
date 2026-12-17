package tr.avukatasistan.buyuk

import tr.avukatasistan.net.HttpPost
import tr.avukatasistan.net.Json
import tr.avukatasistan.net.UrlConnectionPost
import java.io.IOException
import java.net.URL

/** OpenRouter ayarı. Anahtarı kullanıcı kendisi girer; telefonda şifreli saklanır, hiçbir rapora yazılmaz. */
data class OpenRouterAyari(val apiKey: String, val model: String) {
    init {
        require(apiKey.isNotBlank()) { "OpenRouter anahtarı girilmemiş" }
        require(MODEL.matches(model.trim())) { "Model adı geçersiz (ör. saglayici/model-adi)" }
    }
    override fun toString() = "OpenRouterAyari(model=$model)"

    companion object {
        const val ADRES = "https://openrouter.ai/api/v1/chat/completions"
        private val MODEL = Regex("[a-z0-9][a-z0-9._-]*/[A-Za-z0-9._:-]+")
    }
}

data class AracCagrisi(val id: String, val ad: String, val argumanlar: String)

data class ModelYaniti(
    val icerik: String,
    val araclar: List<AracCagrisi>,
    val girdiToken: Int,
    val ciktiToken: Int,
    /** OpenRouter'ın bildirdiği maliyet (ABD doları); bildirmezse null. */
    val maliyet: Double?,
    val bitisNedeni: String?,
)

/**
 * OpenRouter sohbet tamamlama istemcisi (OpenAI biçimi, araç çağrısı destekli).
 *
 * Gizlilik: her istekte yalnızca verileri saklamayan (ZDR) ve veriyi eğitimde kullanmayan sağlayıcılar
 * zorunlu tutulur ([saglayiciKurali]). Bu istemciye yalnızca MASKELİ ve sızıntı kontrolünden geçmiş metin verilir;
 * bunu [BuyukModelAjani] sağlar.
 */
class OpenRouterIstemci(private val ayar: OpenRouterAyari, private val http: HttpPost = UrlConnectionPost) {

    fun tamamla(mesajlar: List<Map<String, Any?>>, araclar: List<Map<String, Any?>>, azamiToken: Int = 4000): ModelYaniti {
        val govde = istekGovdesi(ayar.model.trim(), mesajlar, araclar, azamiToken)
        val (kod, _, yanit) = http.post(
            URL(OpenRouterAyari.ADRES),
            mapOf("Content-Type" to "application/json", "Authorization" to "Bearer ${ayar.apiKey.trim()}"),
            govde,
        )
        if (kod !in 200..299) throw IOException("OpenRouter HTTP $kod: ${hataMetni(yanit)}")
        return cozumle(yanit)
    }

    companion object {
        /** ZDR zorunlu, veri toplama kapalı. Bu sağlayıcı yoksa istek başarısız olur (gevşetilmez). */
        val saglayiciKurali: Map<String, Any?> = mapOf("zdr" to true, "data_collection" to "deny")

        internal fun istekGovdesi(model: String, mesajlar: List<Map<String, Any?>>, araclar: List<Map<String, Any?>>, azamiToken: Int): String =
            Json.write(
                buildMap {
                    put("model", model)
                    put("messages", if (model.startsWith("anthropic/")) onbellekli(mesajlar) else mesajlar)
                    if (araclar.isNotEmpty()) put("tools", araclar)
                    put("max_tokens", azamiToken)
                    put("temperature", 0.2)
                    put("provider", saglayiciKurali)
                    put("usage", mapOf("include" to true))
                },
            )

        /**
         * Anthropic modellerinde sistem talimatı (ve ondan önce gelen araç tanımları) önbelleğe alınır: telefon testinde
         * 14 turluk bir soruda aynı talimat ve araç listesi her turda yeniden faturalandı (332 bin token).
         */
        internal fun onbellekli(mesajlar: List<Map<String, Any?>>): List<Map<String, Any?>> = mesajlar.mapIndexed { i, m ->
            val son = i == mesajlar.lastIndex && (m["role"] == "user" || m["role"] == "tool")
            // Sistem talimatı + konuşmanın son mesajı: araç döngüsünde her tur bir öncekinin önbelleğini okur
            // (yeniden gönderilen geçmiş ~%90 ucuz faturalanır). Anthropic en çok 4 işaret kabul eder; burada 2.
            if ((m["role"] == "system" || son) && m["content"] is String && (m["content"] as String).isNotEmpty())
                m + ("content" to listOf(mapOf("type" to "text", "text" to m["content"], "cache_control" to mapOf("type" to "ephemeral"))))
            else m
        }

        internal fun cozumle(yanit: String): ModelYaniti {
            val kok = Json.parse(yanit) as? Map<*, *> ?: throw IOException("OpenRouter yanıtı anlaşılamadı")
            (kok["error"] as? Map<*, *>)?.let { throw IOException("OpenRouter hatası: ${it["message"]?.toString()?.take(300)}") }
            val secim = (kok["choices"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: throw IOException("OpenRouter boş yanıt döndürdü")
            val mesaj = secim["message"] as? Map<*, *> ?: emptyMap<String, Any?>()
            val araclar = (mesaj["tool_calls"] as? List<*>).orEmpty().mapNotNull { t ->
                val m = t as? Map<*, *> ?: return@mapNotNull null
                val f = m["function"] as? Map<*, *> ?: return@mapNotNull null
                AracCagrisi(m["id"]?.toString().orEmpty(), f["name"]?.toString().orEmpty(), f["arguments"]?.toString().orEmpty().ifBlank { "{}" })
            }
            val kullanim = kok["usage"] as? Map<*, *>
            return ModelYaniti(
                icerik = mesaj["content"]?.toString().orEmpty(),
                araclar = araclar,
                girdiToken = (kullanim?.get("prompt_tokens") as? Number)?.toInt() ?: 0,
                ciktiToken = (kullanim?.get("completion_tokens") as? Number)?.toInt() ?: 0,
                maliyet = (kullanim?.get("cost") as? Number)?.toDouble(),
                bitisNedeni = secim["finish_reason"]?.toString(),
            )
        }

        private fun hataMetni(yanit: String): String =
            runCatching { ((Json.parse(yanit) as? Map<*, *>)?.get("error") as? Map<*, *>)?.get("message")?.toString() }.getOrNull()
                ?.take(300) ?: yanit.take(200)
    }
}
