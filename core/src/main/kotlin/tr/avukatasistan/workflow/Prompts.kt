package tr.avukatasistan.workflow

/**
 * Gemma 4 E2B için Türkçe istemler. Küçük model olduğundan talimatlar kısa ve net tutuldu.
 * Tüm istemler maskeli metinle çalışır; etiketlerin aynen korunması istenir.
 */
object Prompts {
    private const val ETIKET_KURALI =
        "Metinde [KISI_1], [ADRES_2], [DOSYA_NO_1] gibi köşeli parantezli etiketler var. Bunlar gizlenmiş kişisel verilerdir. " +
            "Etiketleri AYNEN, köşeli parantezleriyle birlikte kullan; değiştirme, tahmin etme, yeni etiket uydurma."

    private const val TARIH_KURALI =
        "Tarih, tutar ve sayıları belgedeki gibi AYNEN yaz. [Yıl], [Tarih] gibi köşeli parantezli boşluk AÇMA; bilmiyorsan o bilgiyi yazma."

    private const val DOGRUDAN = "Giriş cümlesi yazma (\"Elbette\" vb. yok); doğrudan özetle başla."

    fun summary(maskedText: String, style: SummaryStyle): String = """
Sen deneyimli bir Türk avukatının yardımcısısın. Aşağıdaki hukuki belgeyi Türkçe özetle.
$DOGRUDAN
$ETIKET_KURALI
$TARIH_KURALI
${styleRules(style)}
Belgede olmayan bilgi ekleme. Emin olmadığın yerde "belgede belirtilmemiş" yaz.

BELGE:
<<<
$maskedText
>>>
""".trim()

    fun partialSummary(maskedChunk: String, part: Int, total: Int): String = """
Sen deneyimli bir Türk avukatının yardımcısısın. Aşağıda uzun bir hukuki belgenin ${if (total > 0) "$total bölümünden $part. bölümü" else "bölüm özetleri"} var.
$ETIKET_KURALI
$TARIH_KURALI
Bu bölümdeki önemli bilgileri kısa maddeler hâlinde yaz: taraflar, olaylar ve tarihleri, talepler, deliller, tutarlar, süreler, mahkeme/dosya bilgisi.
Yorum yapma, belgede olmayan bilgi ekleme.

BÖLÜM:
<<<
$maskedChunk
>>>
""".trim()

    fun mergeSummaries(partials: String, style: SummaryStyle): String = """
Sen deneyimli bir Türk avukatının yardımcısısın. Aşağıda bir hukuki belgenin bölüm bölüm çıkarılmış notları var. Bunları tek ve tutarlı bir özette birleştir.
$DOGRUDAN
$ETIKET_KURALI
$TARIH_KURALI
${styleRules(style)}
Tekrarları çıkar. Notlarda olmayan bilgi ekleme.

NOTLAR:
<<<
$partials
>>>
""".trim()

    private fun styleRules(style: SummaryStyle) = when (style) {
        SummaryStyle.KISA -> "Biçim: en fazla 8 kısa madde. İlk madde belgenin türü ve konusu olsun."
        SummaryStyle.DETAYLI -> """Biçim (başlıkları aynen kullan, boş kalanı atla):
BELGE TÜRÜ VE KONUSU:
TARAFLAR:
OLAYLAR (tarih sırasıyla):
TALEPLER:
DELİLLER:
ÖNEMLİ TARİHLER VE SÜRELER:
DİKKAT EDİLECEK NOKTALAR:"""
    }
}
