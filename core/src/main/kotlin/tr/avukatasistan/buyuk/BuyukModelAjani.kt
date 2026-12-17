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
    private val guard: OutboundGuard = OutboundGuard(),
) {
    fun calistir(
        sistem: String,
        maskeliIstek: String,
        vault: MaskingVault?,
        ilerleme: (String) -> Unit = {},
        iptalMi: () -> Boolean = { false },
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

        for (tur in 1..azamiTur + 1) {
            if (iptalMi()) throw InterruptedException("Durduruldu")
            val son = tur > azamiTur
            if (son) mesajlar += mapOf("role" to "user", "content" to "Araç sınırına gelindi. Topladığın kaynaklarla cevabı şimdi yaz; doğrulayamadığın künyeyi yazma.")
            ilerleme(if (tur == 1) "Model soruyu inceliyor" else "Model kaynakları değerlendiriyor (tur $tur)")
            val y = istemci.tamamla(mesajlar, if (son) emptyList() else araclar)
            girdi += y.girdiToken; cikti += y.ciktiToken
            y.maliyet?.let { maliyet = (maliyet ?: 0.0) + it }
            if (y.araclar.isEmpty() || son) {
                if (y.bitisNedeni == "length") uyarilar += "Cevap uzunluk sınırında kesilmiş olabilir."
                return AjanSonucu(y.icerik.trim(), adimlar, girdi, cikti, maliyet, uyarilar)
            }
            mesajlar += mapOf(
                "role" to "assistant",
                "content" to y.icerik,
                "tool_calls" to y.araclar.map { mapOf("id" to it.id, "type" to "function", "function" to mapOf("name" to it.ad, "arguments" to it.argumanlar)) },
            )
            for (c in y.araclar) {
                if (iptalMi()) throw InterruptedException("Durduruldu")
                val ozet = "${c.ad}: ${c.argumanlar.take(160)}"
                adimlar += ozet
                ilerleme("Araç: $ozet")
                mesajlar += mapOf("role" to "tool", "tool_call_id" to c.id, "content" to kopru.calistir(c))
            }
        }
        error("ulaşılamaz")
    }
}
