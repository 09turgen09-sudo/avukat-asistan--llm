package tr.avukatasistan.mask

/**
 * Maskelenen kişisel veri türleri. [tag] yer tutucuda görünür: `[KISI_1]`, `[TCKN_2]` ...
 */
enum class EntityType(val tag: String, val aciklama: String) {
    TCKN("TCKN", "T.C. kimlik numarası"),
    VKN("VKN", "Vergi kimlik numarası"),
    IBAN("IBAN", "IBAN"),
    KREDI_KARTI("KART", "Kredi/banka kartı numarası"),
    TELEFON("TELEFON", "Telefon numarası"),
    EPOSTA("EPOSTA", "E-posta adresi"),
    ADRES("ADRES", "Adres"),
    PLAKA("PLAKA", "Araç plakası"),
    DOSYA_NO("DOSYA_NO", "Esas/karar/soruşturma numarası"),
    DOGUM_TARIHI("DOGUM_TARIHI", "Doğum tarihi"),
    KISI("KISI", "Kişi adı"),
    SIRKET("SIRKET", "Şirket/ticari unvan"),
    NUMARA("NUMARA", "Diğer kimlik/hesap numarası"),
    DIGER("DIGER", "Diğer kişisel veri");

    companion object {
        private val byTag = entries.associateBy { it.tag }
        fun fromTag(tag: String): EntityType? = byTag[tag.uppercase(java.util.Locale.ROOT)]
    }
}

/**
 * Metinde bulunan bir kişisel veri. [start] dahil, [end] hariç karakter konumları.
 * [priority] çakışmalarda hangisinin kazanacağını belirler (yüksek olan kazanır).
 */
data class Detection(
    val start: Int,
    val end: Int,
    val type: EntityType,
    val text: String,
    val detector: String,
    val priority: Int,
) {
    val length: Int get() = end - start
    fun overlaps(o: Detection): Boolean = start < o.end && o.start < end
}

/** Bir dedektör: metni tarar, bulduklarını döndürür. Durumsuz ve iş parçacığı güvenli olmalıdır. */
fun interface Detector {
    fun detect(text: String): List<Detection>
}
