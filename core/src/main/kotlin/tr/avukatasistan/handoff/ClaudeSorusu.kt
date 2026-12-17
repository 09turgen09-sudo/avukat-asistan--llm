package tr.avukatasistan.handoff

/**
 * Sohbet ekranından Claude'a (claude.ai aboneliği) gidecek maskeli hukuki soru.
 *
 * Neden: telefon ölçümlerinde (2026-12-17) Gemma konu tablosu dışındaki sorularda zayıf kaldı; kullanıcı
 * bankacılık, ceza, idare ve ticaret sorularının araştırmasını Claude'un yapmasını istedi. Claude
 * turkish-legal-research becerisi ve Kendi Yargı ile bağımsız araştırır; cevap telefona yapıştırılınca
 * aynı kasa ile gerçek isimlere çevrilir. Claude API çağrısı yoktur: kullanıcı paylaşır, kendisi yapıştırır.
 * Girdiler MASKELİDİR; çıktı gönderilmeden önce sızıntı kontrolünden geçirilmelidir.
 */
object ClaudeSorusu {
    const val BASLIK = "=== CLAUDE'A HUKUKİ SORU (maskeli) ==="
    const val BAGLAM_SINIRI = 20_000

    fun yaz(maskedQuestion: String, maskedContext: String = "", docName: String? = null, oncekiSoru: String? = null): String = buildString {
        append(BASLIK).append('\n')
        append("Beceri: turkish-legal-research. Kendi Yargı araçlarıyla mevzuatı ve güncel içtihadı (Yargıtay, Danıştay, AYM; ")
        append("gerekirse BDDK, SPK, Rekabet, KİK kararları ve doktrin) bağımsız olarak araştır. Künyeleri doğrula, uydurma.\n")
        append("Köşeli parantez içindeki etiketler ([KISI_1] gibi) gizlenmiş kişisel verilerdir: aynen kullan, gerçek adı tahmin etme, yeni etiket uydurma.\n")
        append("Cevap biçimi: Sonuç (her istenen şey için açık hüküm) / Şartlar ve süreler (dava şartı, hak düşürücü süre, zamanaşımı, görevli mahkeme) / ")
        append("Dayanak (kanun maddeleri ve doğrulanmış karar künyeleri). Türkçe ve kısa yaz; cevap telefona yapıştırılacak.\n\n")
        if (!oncekiSoru.isNullOrBlank()) append("ÖNCEKİ SORU (bağlam için): ").append(oncekiSoru.trim().take(1500)).append("\n\n")
        append("SORU:\n").append(maskedQuestion.trim()).append('\n')
        if (maskedContext.isNotBlank()) {
            append("\nDOSYA").append(docName?.let { " ($it)" } ?: "").append(" — maskeli:\n<<<\n")
            val c = maskedContext.trim()
            append(if (c.length <= BAGLAM_SINIRI) c else c.take(BAGLAM_SINIRI).trimEnd() + "\n[… dosyanın devamı kısaltıldı]")
            append("\n>>>\n")
        }
    }
}
