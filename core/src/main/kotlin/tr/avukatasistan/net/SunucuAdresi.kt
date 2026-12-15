package tr.avukatasistan.net

import java.net.URI
import java.util.Locale

/**
 * Kullanıcının telefona yazdığı sunucu adresini temizler ve sık yapılan hataları açıklar.
 * Telefon klavyesi baş harfi büyütür, sona boşluk ekler, Türkçe klavye "i" yerine "ı" yazdırabilir;
 * bunların hepsi "sunucu bulunamadı" (DNS) hatasına yol açar.
 */
object SunucuAdresi {

    data class Sonuc(val adres: String?, val hata: String?, val uyarilar: List<String>)

    private val gorunmez = Regex("[\\s\\u200B-\\u200D\\u2060\\uFEFF\\u00A0]")
    private val turkce = mapOf('ı' to 'i', 'İ' to 'i', 'ş' to 's', 'Ş' to 's', 'ğ' to 'g', 'Ğ' to 'g', 'ü' to 'u', 'Ü' to 'u', 'ö' to 'o', 'Ö' to 'o', 'ç' to 'c', 'Ç' to 'c')

    fun duzelt(ham: String): Sonuc {
        var s = ham.replace(gorunmez, "")
        if (s.isEmpty()) return Sonuc(null, "Adres boş", emptyList())
        // Şema yoksa https ekle; büyük harfli şemayı küçült.
        val semaSonu = s.indexOf("://")
        s = if (semaSonu < 0) "https://$s" else s.substring(0, semaSonu).lowercase(Locale.ROOT) + s.substring(semaSonu)
        if (s.startsWith("http://")) return Sonuc(null, "Adres http:// ile başlıyor. Güvenlik için yalnızca https:// kabul edilir.", emptyList())
        if (!s.startsWith("https://")) return Sonuc(null, "Adres https:// ile başlamalı", emptyList())

        val gövde = s.removePrefix("https://")
        val hostSonu = gövde.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) gövde.length else it }
        val hostPort = gövde.substring(0, hostSonu)
        val yol = gövde.substring(hostSonu)
        if ('@' in hostPort) return Sonuc(null, "Adreste kullanıcı adı/parola olmamalı; anahtarı ayrı alana yazın.", emptyList())
        val host = hostPort.substringBefore(':').lowercase(Locale.ROOT)
        val port = hostPort.substringAfter(':', "")
        if (host.isEmpty()) return Sonuc(null, "Adreste sunucu adı yok", emptyList())
        if (host.any { it in turkce }) {
            val oneri = host.map { turkce[it] ?: it }.joinToString("")
            return Sonuc(null, "Sunucu adında Türkçe harf var (\"$host\"). Muhtemelen \"$oneri\" olmalı; klavye ı/ş/ğ yazdırmış olabilir.", emptyList())
        }
        if (host.any { it.code > 127 }) return Sonuc(null, "Sunucu adında İngilizce dışı karakter var (\"$host\").", emptyList())
        if (!host.matches(Regex("[a-z0-9.-]+")) || host.startsWith(".") || host.endsWith(".") || ".." in host)
            return Sonuc(null, "Sunucu adı geçersiz: \"$host\"", emptyList())
        if (port.isNotEmpty() && port.toIntOrNull()?.let { it in 1..65535 } != true) return Sonuc(null, "Port numarası geçersiz: \"$port\"", emptyList())

        val adres = "https://$host${if (port.isNotEmpty()) ":$port" else ""}$yol"
        runCatching { URI(adres).toURL() }.onFailure { return Sonuc(null, "Adres geçersiz: ${it.message}", emptyList()) }
        return Sonuc(adres, null, uyarilar(host, yol))
    }

    private fun uyarilar(host: String, yol: String): List<String> = buildList {
        val ip = Regex("\\d{1,3}(\\.\\d{1,3}){3}").matches(host)
        when {
            host == "localhost" || host.startsWith("127.") ->
                add("\"$host\" telefonun kendisini gösterir; bilgisayardaki sunucuya bu adresle ulaşılamaz.")
            host.startsWith("10.") || host.startsWith("192.168.") || Regex("172\\.(1[6-9]|2\\d|3[01])\\..*").matches(host) ->
                add("Bu bir ev/ofis içi ağ adresi. Telefon aynı Wi-Fi'da değilse ulaşamaz; ayrıca IP adresine geçerli https sertifikası olmaz.")
            ip -> add("IP adresine genellikle geçerli https sertifikası olmaz; alan adı kullanın.")
            host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") || '.' !in host ->
                add("\"$host\" yalnızca yerel ağda çözülen bir ad gibi görünüyor; telefon mobil veride bulamaz.")
            host.endsWith(".ts.net") ->
                add("Bu bir Tailscale adresi: telefonda Tailscale uygulaması açık ve bağlı olmalı.")
        }
        if (yol.isEmpty() || yol == "/") add("Adreste yol yok. MCP sunucuları genelde \"/mcp\" ile biter (ör. https://$host/mcp).")
        if ("claude.ai" in host || "anthropic.com" in host) add("Bu Claude'un adresi, Kendi Yargı sunucunuzun değil.")
    }
}
