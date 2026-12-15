package tr.avukatasistan.draft

/**
 * Dilekçe şablonu. Başlık, taraflar, konu ve imza bölümü KODLA (gerçek değerlerle) yazılır;
 * model yalnızca AÇIKLAMALAR ve SONUÇ VE İSTEM bölümlerini maskeli bilgilerle taslak olarak yazar.
 */
data class PetitionTemplate(
    val id: String,
    val ad: String,
    /** Mahkeme adından sonra gelen hitap: "HAKİMLİĞİNE", "BAŞKANLIĞINA", "MÜDÜRLÜĞÜNE". */
    val hitap: String,
    /** Dilekçeyi veren ve karşı tarafın rol adları. */
    val bizimRol: String,
    val karsiRol: String,
    val mahkemeOrnek: String,
    val dosyaNoGerekli: Boolean,
    val konuOrnek: String,
    val hukukiNedenler: String,
    val deliller: String,
    /** Modele verilecek şablona özgü yönlendirme. */
    val yonlendirme: String,
)

object PetitionTemplates {
    val all: List<PetitionTemplate> = listOf(
        PetitionTemplate(
            id = "dava",
            ad = "Dava dilekçesi (genel)",
            hitap = "HAKİMLİĞİNE",
            bizimRol = "DAVACI",
            karsiRol = "DAVALI",
            mahkemeOrnek = "İSTANBUL ANADOLU ( ). ASLİYE HUKUK MAHKEMESİ",
            dosyaNoGerekli = false,
            konuOrnek = "Alacak talebimizin kabulü ile ... TL'nin davalıdan tahsili istemidir.",
            hukukiNedenler = "HMK, TBK ve ilgili mevzuat.",
            deliller = "Sözleşme, yazışmalar, banka kayıtları, tanık, bilirkişi incelemesi, yemin ve her türlü yasal delil.",
            yonlendirme = "Olayları numaralı paragraflarla, tarih sırasıyla anlat. Her paragrafta bir olgu olsun. Davalının sorumluluğunu açıkla.",
        ),
        PetitionTemplate(
            id = "cevap",
            ad = "Cevap dilekçesi",
            hitap = "HAKİMLİĞİNE",
            bizimRol = "DAVALI",
            karsiRol = "DAVACI",
            mahkemeOrnek = "İSTANBUL ( ). ASLİYE HUKUK MAHKEMESİ",
            dosyaNoGerekli = true,
            konuOrnek = "Dava dilekçesine karşı cevaplarımızın sunulmasıdır.",
            hukukiNedenler = "HMK m.127 vd., TBK ve ilgili mevzuat.",
            deliller = "Dosya kapsamı, yazışmalar, tanık, bilirkişi incelemesi, yemin ve her türlü yasal delil.",
            yonlendirme = "Önce usule ilişkin itirazları (varsa), sonra esasa ilişkin cevapları numaralı paragraflarla yaz. Davacının iddialarını tek tek karşıla.",
        ),
        PetitionTemplate(
            id = "icra-itiraz",
            ad = "İcra takibine itiraz",
            hitap = "MÜDÜRLÜĞÜNE",
            bizimRol = "BORÇLU",
            karsiRol = "ALACAKLI",
            mahkemeOrnek = "İSTANBUL ( ). İCRA DAİRESİ",
            dosyaNoGerekli = true,
            konuOrnek = "Ödeme emrine itirazlarımızın sunulmasıdır.",
            hukukiNedenler = "İİK m.62 vd. ve ilgili mevzuat.",
            deliller = "İcra dosyası, ödeme belgeleri ve her türlü yasal delil.",
            yonlendirme = "Borca, faize, ferilere ve imzaya itirazı (hangisi uygunsa) açıkça yaz. Kısa ve net ol.",
        ),
        PetitionTemplate(
            id = "istinaf",
            ad = "İstinaf başvuru dilekçesi",
            hitap = "BAŞKANLIĞINA",
            bizimRol = "İSTİNAF EDEN",
            karsiRol = "KARŞI TARAF",
            mahkemeOrnek = "İSTANBUL BÖLGE ADLİYE MAHKEMESİ İLGİLİ HUKUK DAİRESİ",
            dosyaNoGerekli = true,
            konuOrnek = "İlk derece mahkemesi kararının kaldırılması istemidir.",
            hukukiNedenler = "HMK m.341 vd. ve ilgili mevzuat.",
            deliller = "İlk derece dosyası ve her türlü yasal delil.",
            yonlendirme = "Kararın usul ve esas yönünden hukuka aykırılık nedenlerini numaralı paragraflarla yaz.",
        ),
        PetitionTemplate(
            id = "beyan",
            ad = "Beyan / talep dilekçesi",
            hitap = "HAKİMLİĞİNE",
            bizimRol = "DAVACI",
            karsiRol = "DAVALI",
            mahkemeOrnek = "İSTANBUL ( ). ASLİYE HUKUK MAHKEMESİ",
            dosyaNoGerekli = true,
            konuOrnek = "Beyanlarımızın ve taleplerimizin sunulmasıdır.",
            hukukiNedenler = "HMK ve ilgili mevzuat.",
            deliller = "Dosya kapsamı.",
            yonlendirme = "Beyanı ve talebi kısa, numaralı paragraflarla yaz.",
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}
