package tr.avukatasistan.workflow

/**
 * Telefondaki modelle sohbet istemi. Bütün girdiler MASKELİDİR (soru da oturum kasasıyla maskelenir).
 * Bağlam 4.096 token: belge bağlamı, geçmiş ve soru karakter bütçeleriyle kısaltılır.
 */
object ChatPrompt {
    const val BELGE_BUTCESI = 6000
    const val GECMIS_BUTCESI = 2400
    const val MESAJ_BUTCESI = 700

    fun build(maskedContext: String, docName: String?, history: List<Pair<Boolean, String>>, maskedQuestion: String): String {
        val sb = StringBuilder()
        sb.append("Sen deneyimli bir Türk avukatının yardımcısısın. Avukatın sorusuna Türkçe, kısa ve doğru cevap ver.\n")
        sb.append("Köşeli parantezli etiketler ([KISI_1], [ADRES_2] gibi) gizlenmiş kişisel verilerdir; aynen kullan, yeni etiket uydurma, gerçek adı tahmin etme.\n")
        sb.append("Emin olmadığın kanun maddesi, karar numarası ya da tarih yazma; bilmiyorsan \"emin değilim\" de. Giriş cümlesi yazma.\n")
        if (maskedContext.isNotBlank()) {
            sb.append("Sorular aşağıdaki belgeyle ilgili olabilir. Belgede olmayan olguyu belgede varmış gibi yazma.\n\n")
            sb.append("BELGE").append(docName?.let { " ($it)" } ?: "").append(":\n<<<\n")
            sb.append(cut(maskedContext, BELGE_BUTCESI)).append("\n>>>\n")
        }
        val past = recent(history)
        if (past.isNotEmpty()) {
            sb.append("\nÖNCEKİ KONUŞMA:\n")
            past.forEach { (user, text) -> sb.append(if (user) "Avukat: " else "Yardımcı: ").append(cut(text, MESAJ_BUTCESI)).append('\n') }
        }
        sb.append("\nAvukat: ").append(cut(maskedQuestion, MESAJ_BUTCESI * 2)).append("\nYardımcı:")
        return sb.toString()
    }

    /** Sondan başlayarak bütçeye sığan son mesajlar (en fazla 6), sıralı. */
    private fun recent(history: List<Pair<Boolean, String>>): List<Pair<Boolean, String>> {
        val out = ArrayDeque<Pair<Boolean, String>>()
        var used = 0
        for (m in history.asReversed()) {
            val len = minOf(m.second.length, MESAJ_BUTCESI)
            if (out.size >= 6 || used + len > GECMIS_BUTCESI) break
            out.addFirst(m); used += len
        }
        return out.toList()
    }

    private fun cut(s: String, max: Int) = if (s.length <= max) s.trim() else s.take(max).trimEnd() + " …"
}
