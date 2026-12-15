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

    data class Leak(val reason: String, val sample: String)

    class LeakException(val leaks: List<Leak>) :
        SecurityException("Metin cihazdan çıkamaz: ${leaks.size} olası kişisel veri bulundu (${leaks.map { it.reason }.distinct().joinToString()})")

    fun check(text: String, vault: MaskingVault? = null): List<Leak> {
        val leaks = mutableListOf<Leak>()
        if (vault != null) {
            val hay = squash(text)
            for ((ph, orig) in vault.entries()) {
                val needle = squash(orig)
                if (needle.length >= 3 && containsWord(hay, needle)) {
                    leaks += Leak("kasadaki değer metinde", mask(orig))
                } else if (ph.startsWith("[KISI_") && !KnownEntityDetector.looksLikeCompany(orig)) {
                    // Ad ya da soyad tek başına da sızıntıdır ("Topraklı kira tespiti").
                    KnownEntityDetector.personTokens(orig).map(::squash).firstOrNull { it.length >= 3 && containsWord(hay, it) }
                        ?.let { leaks += Leak("kasadaki kişi adının bir parçası metinde", mask(it)) }
                }
            }
        }
        for (d in engine.detect(text)) leaks += Leak("${d.type.aciklama} (${d.detector})", mask(d.text))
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

    /** Kayıtlarda/hata mesajlarında gerçek değer görünmesin diye kısaltır. */
    private fun mask(s: String): String = if (s.length <= 2) "**" else s.take(1) + "*".repeat(minOf(6, s.length - 2)) + s.last()
}
