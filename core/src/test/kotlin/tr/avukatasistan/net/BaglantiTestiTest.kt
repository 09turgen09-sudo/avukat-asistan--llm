package tr.avukatasistan.net

import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BaglantiTestiTest {
    private val ip = InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))

    @Test fun adresDuzeltilir() {
        assertEquals("https://yargi.example.org/mcp", SunucuAdresi.duzelt("  Https://Yargi.Example.org/mcp ​").adres)
        assertEquals("https://yargi.example.org/mcp", SunucuAdresi.duzelt("yargi.example.org/mcp").adres)
        assertEquals("https://yargi.example.org:8443/mcp", SunucuAdresi.duzelt("https://yargi.example.org:8443/mcp").adres)
    }

    @Test fun sikHatalarAciklanir() {
        val tr = SunucuAdresi.duzelt("https://kendiyargı.example.org/mcp")
        assertNull(tr.adres); assertTrue(tr.hata!!.contains("kendiyargi.example.org"))
        assertNull(SunucuAdresi.duzelt("http://yargi.example.org/mcp").adres)
        assertNull(SunucuAdresi.duzelt("https://u:p@yargi.example.org/mcp").adres)
        assertNull(SunucuAdresi.duzelt("https://yargi.example.org:99999/mcp").adres)
        assertTrue(SunucuAdresi.duzelt("https://localhost:8000/mcp").uyarilar.single().contains("telefonun kendisini"))
        assertTrue(SunucuAdresi.duzelt("https://192.168.1.20/mcp").uyarilar.single().contains("içi ağ"))
        assertTrue(SunucuAdresi.duzelt("https://yargi.example.org").uyarilar.single().contains("/mcp"))
        assertTrue(SunucuAdresi.duzelt("https://pc.tail1234.ts.net/mcp").uyarilar.single().contains("Tailscale"))
    }

    private fun test(
        coz: (String) -> List<InetAddress> = { listOf(ip) },
        tcp: (InetAddress, Int) -> Unit = { _, _ -> },
        tls: (String, Int) -> Unit = { _, _ -> },
        mcp: (ServerConfig) -> String = { "kendi-yargi" },
    ) = BaglantiTesti(coz, tcp, tls, mcp).calistir("yargi.example.org/mcp", "")

    @Test fun herAdimRaporlanir() {
        val ok = test()
        assertTrue(ok.basarili, ok.metin)
        assertEquals(5, ok.satirlar.count { it.startsWith("✓") })

        val dns = test(coz = { throw UnknownHostException(it) })
        assertFalse(dns.basarili); assertTrue(dns.metin.contains("DNS"))
        assertTrue(test(tcp = { _, _ -> throw ConnectException() }).metin.contains("bağlanılamadı"))
        assertTrue(test(tls = { _, _ -> throw SSLHandshakeException("x") }).metin.contains("sertifika"))
        val yetki = test(mcp = { throw IOException("Sunucu HTTP 401 döndürdü") })
        assertTrue(yetki.metin.contains("anahtar"), yetki.metin)
    }

    @Test fun selamlasmaKullaniciMetniGondermez() {
        val bodies = mutableListOf<String>()
        val c = KendiYargiClient(ServerConfig("https://yargi.example.org/mcp"), http = { _, _, b ->
            bodies += b
            val id = (Json.parse(b) as Map<*, *>)["id"] ?: return@KendiYargiClient Triple(202, emptyMap(), "")
            Triple(200, emptyMap(), Json.write(mapOf("jsonrpc" to "2.0", "id" to id, "result" to mapOf("serverInfo" to mapOf("name" to "kendi-yargi")))))
        })
        assertEquals("kendi-yargi", c.selamlas())
        assertTrue(bodies.none { "tools/call" in it })
    }
}
