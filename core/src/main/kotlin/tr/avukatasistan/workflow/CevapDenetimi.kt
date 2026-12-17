package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.net.IctihatKaynagi

/**
 * Gemma'nın sohbet cevabını gösterilmeden önce temizler ve denetler (telefonda, ağsız).
 *  - Kasada karşılığı olmayan etiketleri ("[KISI_4]", "[ADRES_2]") siler: model bunları uyduruyor.
 *  - Kaynaklarda geçmeyen esas/karar numarası ve kanun numarasını uyarı olarak bildirir.
 *  - Numaralı alt sorulardan cevapsız kalan varsa uyarır.
 */
object CevapDenetimi {
    data class Sonuc(val metin: String, val uyarilar: List<String>)

    private val NUMARA = Regex("\\b(19|20)\\d{2}/\\d{1,6}\\b")
    private val KANUN = Regex("\\b(\\d{3,5}) sayılı")

    fun denetle(cevap: String, vault: MaskingVault, kaynaklar: List<IctihatKaynagi>, soruSayisi: Int): Sonuc {
        val uyarilar = mutableListOf<String>()
        val sahte = PlaceholderCheck.unknown(cevap, vault)
        var metin = cevap
        sahte.forEach { t -> metin = metin.replace(Regex(Regex.escape(t) + "[ \\t]?"), "") }
        metin = metin.replace(Regex("[ \\t]{2,}"), " ").trim()
        // Küçük model bazen aynı cümleyi döngüye sokup tekrarlıyor (telefon testi, ayıplı araç sorusu): tekrarlar atılır.
        val satirlar = metin.lines()
        val goruldu = HashMap<String, Int>()
        val tekil = satirlar.filter { s ->
            val anahtar = s.trim().take(60).lowercase()
            if (anahtar.length < 20) return@filter true
            val n = (goruldu[anahtar] ?: 0) + 1
            goruldu[anahtar] = n
            n == 1
        }
        if (tekil.size < satirlar.size) {
            metin = tekil.joinToString("\n").trim()
            uyarilar += "Model kendini tekrar etti; ${satirlar.size - tekil.size} tekrar satır çıkarıldı. Cevap eksik kalmış olabilir."
        }
        // Model künye yerine kaynağın numarasını yazabiliyor ("[K1]", "KAYNAK 2"): gerçek künyeyle değiştirilir.
        if (kaynaklar.isNotEmpty()) {
            // "KAYNAK 1, 4" / "KAYNAK 1 ve 2" de olur (telefon testi: ", 4" artığı kaldı): her numara ayrı çevrilir.
            metin = Regex("\\[K(\\d)]|\\b(?:KAYNAK|KAYAK|KAYNK)(?:LAR|LARI)? (\\d(?:\\s*(?:,|ve|-|ile)\\s*\\d)*)\\b", RegexOption.IGNORE_CASE).replace(metin) { m ->
                val nolar = Regex("\\d").findAll(m.groupValues[1].ifEmpty { m.groupValues[2] }).map { it.value.toInt() }.distinct().toList()
                val kunyeler = nolar.mapNotNull { kaynaklar.getOrNull(it - 1)?.kunye }
                if (kunyeler.isEmpty()) m.value else kunyeler.joinToString("; ")
            }
        }

        // Künye kopyalanırken oluşan yinelemeler: "madde 14, Madde 14" ve "X, X" (aynı künye iki kez).
        metin = Regex("(madde (\\d+)), madde \\2\\b", RegexOption.IGNORE_CASE).replace(metin) { it.groupValues[1] }
        metin = Regex("(\\S.{14,}?), \\1(?=[\\s).;]|$)", RegexOption.MULTILINE).replace(metin) { it.groupValues[1] }

        val numaralar = NUMARA.findAll(metin).map { it.value }.distinct().toList()
        val kanunlar = KANUN.findAll(metin).map { it.groupValues[1] }.distinct().toList()
        if (kaynaklar.isEmpty()) {
            if (numaralar.isNotEmpty()) uyarilar += "Kaynak verilmeden yazılan karar numarası: ${numaralar.joinToString()}. İçtihat ekranından doğrulayın."
        } else {
            val havuz = kaynaklar.joinToString("\n") { it.kunye + "\n" + it.metin }
            val yabanci = numaralar.filter { it !in havuz }
            if (yabanci.isNotEmpty()) uyarilar += "Kaynaklarda olmayan numara: ${yabanci.joinToString()}. Uydurulmuş olabilir."
            val yabanciKanun = kanunlar.filter { "$it sayılı" !in havuz }
            if (yabanciKanun.isNotEmpty()) uyarilar += "Kaynaklarda olmayan kanun: ${yabanciKanun.joinToString { "$it sayılı" }}. Kontrol edin."
        }
        if (soruSayisi > 1) {
            val cevaplanan = (1..soruSayisi).count { n -> Regex("(^|\\n)\\s*\\**$n[).]").containsMatchIn(metin) }
            if (cevaplanan in 1 until soruSayisi) uyarilar += "$soruSayisi sorudan $cevaplanan tanesi numarayla cevaplanmış; atlanan olabilir."
        }
        return Sonuc(metin, uyarilar)
    }
}
