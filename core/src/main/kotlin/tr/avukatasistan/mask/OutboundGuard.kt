package tr.avukatasistan.mask

/**
 * Cihazdan çıkacak her metin için son kontrol ("sıfır sızıntı" kapısı).
 * Kendi Yargı sunucusuna gidecek sorgular dahil, ağa giden her metin önce [requireSafe] ile kontrol edilmelidir.
 *
 * İki kontrol yapar:
 *  1. Kasadaki gerçek değerlerden biri metinde geçiyor mu? (büyük/küçük harf ve boşluk duyarsız)
 *  2. Maskeleme motoru metinde hâlâ kişisel veri buluyor mu?
 */
class OutboundGuard(private val engine: MaskingEngine = MaskingEngine()) {

    /**
     * [yer]: yakalanan değerin metindeki çevresi (değerin kendisi kısaltılmış) ve bulunduğu bölüm; avukat
     * telefonda hangi satırın takıldığını görsün diye. Yalnızca ekranda gösterilir, hiçbir yere gönderilmez.
     */
    data class Leak(val reason: String, val sample: String, val yer: String = "") {
        fun aciklama(): String = "$reason: $sample" + if (yer.isNotEmpty()) " ($yer)" else ""
    }

    class LeakException(val leaks: List<Leak>) :
        SecurityException("Metin cihazdan çıkamaz: ${leaks.size} olası kişisel veri bulundu (${leaks.map { it.reason }.distinct().joinToString()})")

    fun check(text: String, vault: MaskingVault? = null): List<Leak> {
        val leaks = mutableListOf<Leak>()
        if (vault != null) {
            val hay = squash(text)
            for ((ph, orig) in vault.entries()) {
                val needle = squash(orig)
                if (needle.length >= 3 && containsWord(hay, needle)) {
                    leaks += Leak("kasadaki değer metinde", mask(orig), yer(text, orig))
                } else if (ph.startsWith("[KISI_") && !KnownEntityDetector.looksLikeCompany(orig)) {
                    // Ad ya da soyad tek başına da sızıntıdır ("Topraklı kira tespiti").
                    KnownEntityDetector.personTokens(orig).map(::squash).firstOrNull { it.length >= 3 && containsWord(hay, it) }
                        ?.let { leaks += Leak("kasadaki kişi adının bir parçası metinde", mask(it), yer(text, it)) }
                }
            }
        }
        for (d in engine.detect(text)) leaks += Leak("${d.type.aciklama} (${d.detector})", mask(d.text), cevre(text, d.start, d.end))
        return leaks
    }

    /** Sızıntı varsa [LeakException] fırlatır; yoksa metni aynen döndürür. */
    fun requireSafe(text: String, vault: MaskingVault? = null): String {
        val leaks = check(text, vault)
        if (leaks.isNotEmpty()) throw LeakException(leaks)
        return text
    }

    private fun squash(s: String) = Turkish.lower(s).replace(Regex("\\s+"), " ").trim()

    private fun containsWord(hay: String, needle: String): Boolean {
        var i = hay.indexOf(needle)
        while (i >= 0) {
            val beforeOk = i == 0 || !hay[i - 1].isLetterOrDigit()
            val after = i + needle.length
            val afterOk = after >= hay.length || !hay[after].isLetterOrDigit() || !needle.last().isLetterOrDigit()
            // Türkçe ekler ("Yılmaz'ın", "Yılmazın") de sızıntıdır: harf sonrası ekleri de yakala.
            if (beforeOk && (afterOk || needle.length >= 4)) return true
            i = hay.indexOf(needle, i + 1)
        }
        return false
    }

    private fun yer(text: String, deger: String): String {
        val i = Turkish.lower(text).indexOf(Turkish.lower(deger.trim()).substringBefore(' '))
        return if (i < 0) "" else cevre(text, i, minOf(text.length, i + deger.trim().length))
    }

    /** "bölüm › …önceki metin [d****r] sonraki…" */
    private fun cevre(text: String, start: Int, end: Int): String {
        val bolum = text.substring(0, start).lines().lastOrNull { it.startsWith("## ") || Regex("^[A-ZÇĞİÖŞÜ /]{4,}:").containsMatchIn(it) }
            ?.let { it.removePrefix("## ").substringBefore(':').trim().take(40) }
        val once = text.substring(maxOf(0, start - 30), start).replace(Regex("\\s+"), " ")
        val sonra = text.substring(end, minOf(text.length, end + 30)).replace(Regex("\\s+"), " ")
        return listOfNotNull(bolum, "…$once${mask(text.substring(start, end))}$sonra…").joinToString(" › ")
    }

    /** Kayıtlarda/hata mesajlarında gerçek değer görünmesin diye kısaltır. */
    private fun mask(s: String): String = if (s.length <= 2) "**" else s.take(1) + "*".repeat(minOf(6, s.length - 2)) + s.last()
}
