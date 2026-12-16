package tr.avukatasistan.net

import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Kendi Yargı sunucusuna bağlantıyı adım adım sınar ve her adımı Türkçe açıklar:
 * adres → ad çözümleme (DNS) → TCP bağlantı → HTTPS sertifikası → MCP el sıkışma.
 * Sunucuya hiçbir kullanıcı metni gönderilmez; yalnızca "initialize" isteği gider.
 */
class BaglantiTesti(
    private val coz: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val tcp: (InetAddress, Int) -> Unit = { a, p -> Socket().use { it.connect(InetSocketAddress(a, p), 10_000) } },
    private val tls: (String, Int) -> Unit = { h, p ->
        (SSLSocketFactory.getDefault().createSocket() as SSLSocket).use { s ->
            s.connect(InetSocketAddress(h, p), 10_000); s.soTimeout = 10_000; s.startHandshake()
        }
    },
    private val mcp: (ServerConfig) -> String = { KendiYargiClient(it).selamlas() },
) {
    data class Rapor(val basarili: Boolean, val satirlar: List<String>) {
        val metin get() = satirlar.joinToString("\n")
    }

    fun calistir(hamAdres: String, anahtar: String): Rapor {
        val s = mutableListOf<String>()
        fun bitir(ok: Boolean) = Rapor(ok, s.toList())

        val a = SunucuAdresi.duzelt(hamAdres)
        if (a.adres == null) { s += "✗ Adres: ${a.hata}"; return bitir(false) }
        s += "✓ Adres: ${a.adres}"
        a.uyarilar.forEach { s += "  ! $it" }
        val url = ServerConfig(a.adres).url
        val host = url.host
        val port = if (url.port > 0) url.port else 443

        val ipler = try { coz(host) } catch (e: Exception) {
            s += "✗ Sunucu adı bulunamadı (DNS): \"$host\""
            s += "  Adresi harf harf kontrol edin. Tarayıcıda https://$host açılıyor mu bakın."
            s += "  Telefonda Özel DNS / reklam engelleyici / VPN açıksa kapatıp deneyin; Wi-Fi ve mobil veriyi ayrı ayrı deneyin."
            return bitir(false)
        }
        val yerel = ipler.firstOrNull { it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress }
        s += "✓ Ad çözüldü: ${ipler.joinToString { it.hostAddress ?: "?" }}"
        if (yerel != null) s += "  ! Bu iç ağ adresi; telefon aynı ağda (ya da VPN'de) değilse ulaşamaz."

        try { tcp(ipler.first(), port) } catch (e: Exception) {
            s += "✗ Sunucuya bağlanılamadı (${host}:$port): ${aciklama(e)}"
            s += "  Sunucu kapalı olabilir, port $port dışarıya açık olmayabilir ya da güvenlik duvarı engelliyor olabilir."
            return bitir(false)
        }
        s += "✓ Port $port açık"

        try { tls(host, port) } catch (e: Exception) {
            s += "✗ HTTPS sertifikası kabul edilmedi: ${aciklama(e)}"
            s += "  Telefon yalnızca geçerli (ör. Let's Encrypt) sertifikaya güvenir; kendinden imzalı sertifika ya da IP adresi çalışmaz."
            return bitir(false)
        }
        s += "✓ HTTPS sertifikası geçerli"

        return try {
            val ad = mcp(ServerConfig(a.adres, anahtar))
            s += "✓ Kendi Yargı yanıt verdi${if (ad.isNotBlank()) " ($ad)" else ""}"
            bitir(true)
        } catch (e: Exception) {
            s += "✗ Sunucu MCP isteğini kabul etmedi: ${aciklama(e)}"
            ipucu(e.message.orEmpty())?.let { s += "  $it" }
            bitir(false)
        }
    }

    companion object {
        /** Ağ hatalarını avukatın anlayacağı dile çevirir (belge içeriği içermez). */
        fun aciklama(e: Throwable): String = when (e) {
            is UnknownHostException -> "sunucu adı bulunamadı (DNS)"
            is SocketTimeoutException -> "zaman aşımı (sunucu yanıt vermedi)"
            is ConnectException -> "bağlantı reddedildi"
            is NoRouteToHostException -> "sunucuya yol yok (ağ erişimi yok)"
            is SSLHandshakeException -> "güvenli bağlantı kurulamadı (sertifika)" + (e.message?.let { " – ${it.take(120)}" } ?: "")
            is SSLException -> "güvenli bağlantı hatası" + (e.message?.let { " – ${it.take(120)}" } ?: "")
            is IOException -> e.message ?: e.javaClass.simpleName
            else -> e.message ?: e.javaClass.simpleName
        }

        fun ipucu(m: String): String? = when {
            "HTTP 401" in m || "HTTP 403" in m -> "Erişim anahtarı eksik ya da yanlış. Ayarlar'da anahtarı yeniden yazın."
            "HTTP 404" in m -> "Adresin yolu yanlış olabilir (çoğu sunucuda sonu /mcp)."
            "HTTP 405" in m || "HTTP 406" in m -> "Bu adres MCP uç noktası değil gibi; yolu kontrol edin (ör. /mcp)."
            "HTTP 30" in m -> "Sunucu başka adrese yönlendiriyor; tarayıcıda açılan son adresi yazın."
            "HTTP 5" in m -> "Sunucu tarafında hata; sunucu günlüklerine bakın."
            else -> null
        }
    }
}
