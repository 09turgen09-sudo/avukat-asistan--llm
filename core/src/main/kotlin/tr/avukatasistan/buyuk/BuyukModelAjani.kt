package tr.avukatasistan.buyuk

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard

/** Ajanın bir çalışmasının sonucu. [metin] MASKELİDİR; telefonda kasa ile açılır. */
data class AjanSonucu(
    val metin: String,
    /** Modelin yaptığı araç çağrıları (avukat görsün diye): "semantik_karar_ara: kefalet sınırı". */
    val adimlar: List<String>,
    val girdiToken: Int,
    val ciktiToken: Int,
    val maliyet: Double?,
    val uyarilar: List<String>,
)

/**
 * Büyük model ile araştırma döngüsü: model araç ister, telefon [AracKoprusu] ile çalıştırır, sonucu verir;
 * model araç istemeyince cevap hazırdır. Tur sınırına gelinirse araçlar kapatılıp cevap yazdırılır.
 *
 * Giden ilk mesaj (maskeli not) gönderilmeden önce [OutboundGuard] ile denetlenir; sızıntı varsa HİÇ gönderilmez.
 */
class BuyukModelAjani(
    private val istemci: OpenRouterIstemci,
    private val kopru: AracKoprusu,
    private val azamiTur: Int = 12,
    /** Toplam araç çağrısı tavanı. Telefon testinde 27 çağrılık dilekçe 1,15 $ tuttu; tavan dolunca model yazmaya geçirilir. */
    private val azamiArac: Int = 14,
    private val guard: OutboundGuard = OutboundGuard(),
) {
    fun calistir(
        sistem: String,
        maskeliIstek: String,
        vault: MaskingVault?,
        ilerleme: (String) -> Unit = {},
        iptalMi: () -> Boolean = { false },
        /** Dilekçe gibi uzun ürünlerde yüksek tutulur; kesilirse en çok [DEVAM_SAYISI] kez devam yazdırılır. */
        azamiToken: Int = 4000,
        /** true: model araç varken hiç araştırmadan yazarsa bir kez geri çevrilir (telefon testi: dilekçe araştırmasız yazıldı). */
        arastirmaZorunlu: Boolean = false,
    ): AjanSonucu {
        val sizinti = guard.check(maskeliIstek, vault)
        if (sizinti.isNotEmpty()) throw OutboundGuard.LeakException(sizinti)

        ilerleme("Araçlar hazırlanıyor")
        val araclar = kopru.tanimlar()
        val uyarilar = ArrayList<String>()
        if (kopru.ulasilamayan.isNotEmpty()) uyarilar += "Ulaşılamayan sunucu: ${kopru.ulasilamayan.joinToString()}. Araştırma onsuz yapıldı."
        val mesajlar = ArrayList<Map<String, Any?>>()
        mesajlar += mapOf("role" to "system", "content" to sistem)
        mesajlar += mapOf("role" to "user", "content" to maskeliIstek)
        val adimlar = ArrayList<String>()
        var girdi = 0; var cikti = 0; var maliyet: Double? = null
        var geriCevrildi = false
        fun say(y: ModelYaniti) { girdi += y.girdiToken; cikti += y.ciktiToken; y.maliyet?.let { maliyet = (maliyet ?: 0.0) + it } }

        for (tur in 1..azamiTur + 1) {
            if (iptalMi()) throw InterruptedException("Durduruldu")
            val son = tur > azamiTur || adimlar.size >= azamiArac
            if (son) mesajlar += mapOf("role" to "user", "content" to "Araç sınırına gelindi. Topladığın kaynaklarla cevabı şimdi yaz; doğrulayamadığın künyeyi yazma.")
            ilerleme(if (tur == 1) "Model soruyu inceliyor" else "Model kaynakları değerlendiriyor (tur $tur)")
            val y = istemci.tamamla(mesajlar, if (son) emptyList() else araclar, azamiToken)
            say(y)
            if (y.araclar.isEmpty() && arastirmaZorunlu && !geriCevrildi && adimlar.isEmpty() && araclar.isNotEmpty() && !son) {
                geriCevrildi = true
                mesajlar += mapOf("role" to "assistant", "content" to y.icerik.take(500))
                mesajlar += mapOf("role" to "user", "content" to ARASTIR)
                continue
            }
            if (y.araclar.isEmpty() || son) {
                // Uzun ürün kesildiyse kaldığı yerden devam ettirilir ve parçalar birleştirilir.
                val metin = StringBuilder(y.icerik)
                var bitis = y.bitisNedeni
                var devam = 0
                while (bitis == "length" && devam < DEVAM_SAYISI && !iptalMi()) {
                    devam++
                    ilerleme("Model yazmaya devam ediyor ($devam)")
                    mesajlar += mapOf("role" to "assistant", "content" to metin.toString())
                    mesajlar += mapOf("role" to "user", "content" to "Kaldığın yerden, önceki metni tekrar etmeden devam et.")
                    val d = istemci.tamamla(mesajlar, emptyList(), azamiToken)
                    say(d)
                    metin.append(d.icerik)
                    mesajlar.removeAt(mesajlar.lastIndex); mesajlar.removeAt(mesajlar.lastIndex)
                    bitis = d.bitisNedeni
                }
                if (bitis == "length") uyarilar += "Cevap uzunluk sınırında kesilmiş olabilir."
                if (arastirmaZorunlu && adimlar.isEmpty() && araclar.isNotEmpty()) uyarilar += "Model araştırma yapmadan yazdı; künyeleri mutlaka kontrol edin."
                return AjanSonucu(metin.toString().trim(), adimlar, girdi, cikti, maliyet, uyarilar)
            }
            mesajlar += mapOf(
                "role" to "assistant",
                "content" to y.icerik,
                "tool_calls" to y.araclar.map { mapOf("id" to it.id, "type" to "function", "function" to mapOf("name" to it.ad, "arguments" to it.argumanlar)) },
            )
            for (c in y.araclar) {
                if (iptalMi()) throw InterruptedException("Durduruldu")
                if (adimlar.size >= azamiArac) {
                    // Her tool_call'a cevap verilmeli; tavanı aşanlar çalıştırılmaz.
                    mesajlar += mapOf("role" to "tool", "tool_call_id" to c.id, "content" to "ATLANDI: araç bütçesi doldu. Topladığın kaynaklarla yaz.")
                    continue
                }
                val ozet = "${c.ad}: ${c.argumanlar.take(160)}"
                adimlar += ozet
                ilerleme("Araç: $ozet")
                mesajlar += mapOf("role" to "tool", "tool_call_id" to c.id, "content" to kopru.calistir(c))
            }
        }
        error("ulaşılamaz")
    }

    companion object {
        const val DEVAM_SAYISI = 3
        const val ARASTIR = "Yazmadan önce araştır: uygulanacak kanun maddelerinin yürürlükteki metnini mevzuat_madde_getir ile al, " +
            "uyuşmazlık noktaları için içtihat ara (semantik_karar_ara) ve kullanacağın künyeleri karar_dogrula ile doğrula. Sonra ürünü yaz."
    }
}
