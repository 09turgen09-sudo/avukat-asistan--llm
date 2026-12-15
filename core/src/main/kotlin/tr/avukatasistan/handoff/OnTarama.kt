package tr.avukatasistan.handoff

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.net.AramaSonucu
import tr.avukatasistan.net.KararOzet

/** Bir ön tarama sorgusunun sonucu. [hata] doluysa sorgu çalışmadı (ağ, sunucu ya da sızıntı engeli). */
data class OnTaramaSonucu(val sorgu: String, val kararlar: List<KararOzet>, val toplam: Int, val hata: String? = null)

/**
 * Devir notundaki "karar_ara" önerilerini telefonda, kullanıcının kendi Kendi Yargı sunucusunda çalıştırır ve
 * bulunan kararların künyelerini nota ekler. Amaç Claude'a hazır bir başlangıç vermektir; Claude'un kendi
 * araştırmasının yerini TUTMAZ (not bunu açıkça yazar).
 *
 * Sızıntı: sorgular [tr.avukatasistan.net.KendiYargiClient.kararAra] içinde zaten denetlenir. Nota eklenen her
 * künye satırı ayrıca [OutboundGuard] ile denetlenir; geçmeyen satır nota girmez. Karar metni (özet/pasaj)
 * eklenmez, yalnızca kurum, daire, esas, karar ve tarih.
 */
object OnTarama {
    const val BASLIK = "## TELEFONDA BULUNAN KARARLAR (Kendi Yargı ön taraması)"
    private val kararAraSatiri = Regex("(?m)^- karar_ara: \"([^\"\\n]{2,80})\"\\s*$")

    /** Nottaki önerilen karar_ara sorguları (sırayla, tekrarsız). */
    fun sorgular(notMetni: String): List<String> = kararAraSatiri.findAll(notMetni).map { it.groupValues[1].trim() }.distinct().toList()

    /** [ara] her sorgu için Kendi Yargı aramasıdır (uygulamada `client.kararAra(q, vault = vault)`). */
    fun calistir(sorgular: List<String>, maxSorgu: Int = 4, ara: (String) -> AramaSonucu): List<OnTaramaSonucu> =
        sorgular.take(maxSorgu).map { q ->
            try {
                val r = ara(q)
                OnTaramaSonucu(q, r.kararlar, r.toplam)
            } catch (e: Exception) {
                OnTaramaSonucu(q, emptyList(), 0, e.message ?: e.javaClass.simpleName)
            }
        }

    /** Künye satırı: "Yargıtay 9. Hukuk Dairesi · E.2021/123 · K.2022/45 · 12.03.2022". */
    internal fun kunye(k: KararOzet): String {
        val kurum = when {
            k.tur.contains("DANI", ignoreCase = true) || k.tur.contains("Danıştay", ignoreCase = true) -> "Danıştay"
            k.tur.contains("YARGITAY", ignoreCase = true) || k.tur.contains("Yargıtay", ignoreCase = true) -> "Yargıtay"
            else -> ""
        }
        val daire = k.daire.trim().let { d -> if (kurum.isNotEmpty() && !d.contains(kurum, ignoreCase = true)) "$kurum $d" else d }
        return listOf(daire, k.esasNo.takeIf { it.isNotBlank() }?.let { "E.$it" }, k.kararNo.takeIf { it.isNotBlank() }?.let { "K.$it" }, k.tarih.takeIf { it.isNotBlank() })
            .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** Ön tarama sonuçlarını nota ekler ve notu yeniden sızıntı kontrolünden geçirir. */
    fun ekle(not: DevirNotu, sonuclar: List<OnTaramaSonucu>, vault: MaskingVault, kararBasina: Int = 3, guard: OutboundGuard = OutboundGuard()): DevirNotu {
        if (sonuclar.isEmpty()) return not
        val sb = StringBuilder()
        sb.appendLine(BASLIK)
        sb.appendLine("Telefondaki küçük modelin sorgularıyla yapılmış dar bir ön taramadır; araştırmanın yerini tutmaz. Claude kendi bağımsız araştırmasını her durumda yapmalı, bu kararları da karar_dogrula / karar_getir ile doğrulamadan kullanmamalıdır.")
        var elenen = 0
        for (s in sonuclar) {
            sb.appendLine()
            if (s.hata != null) {
                sb.appendLine("### \"${s.sorgu}\": sorgu çalışmadı")
                continue
            }
            val satirlar = s.kararlar.asSequence().map(::kunye).filter { it.isNotBlank() }
                .filter { l -> guard.check(l, vault).isEmpty().also { ok -> if (!ok) elenen++ } }
                .take(kararBasina).toList()
            sb.appendLine("### \"${s.sorgu}\" (toplam ${s.toplam} karar; ilk ${satirlar.size})")
            if (satirlar.isEmpty()) sb.appendLine("- sonuç yok") else satirlar.forEach { sb.appendLine("- $it") }
        }
        if (elenen > 0) sb.appendLine("\n($elenen künye kişisel veri kontrolünü geçmediği için eklenmedi.)")

        // Bölümü "## MASKELEME" satırından önce yerleştir, sızıntı satırını yeniden hesapla.
        val govde = not.metin.substringBefore("## SIZINTI KONTROLÜ:").trimEnd()
        val i = govde.indexOf("\n## MASKELEME:")
        val yeni = (if (i >= 0) govde.substring(0, i).trimEnd() + "\n\n" + sb.toString().trimEnd() + "\n" + govde.substring(i) else govde + "\n\n" + sb.toString().trimEnd()) + "\n"
        val sizinti = guard.check(yeni, vault).map { "${it.reason}: ${it.sample}" }
        val son = yeni + if (sizinti.isEmpty()) "## SIZINTI KONTROLÜ: geçti\n" else "## SIZINTI KONTROLÜ: KALDI (${sizinti.size})\n"
        return DevirNotu(son, sizinti, not.uyarilar)
    }
}
