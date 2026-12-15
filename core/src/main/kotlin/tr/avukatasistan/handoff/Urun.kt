package tr.avukatasistan.handoff

/** Yargı kolu. [skill] Claude'da bu koldaki ürünleri yazan becerinin adıdır. */
enum class YargiKolu(val ad: String) {
    IDARI("İdari yargı"),
    HUKUK("Hukuk (özel hukuk) yargısı"),
    CEZA("Ceza yargısı"),
    GENEL("Yargı kolundan bağımsız"),
}

/**
 * Devir notunun "İSTENEN ÜRÜN" satırı için gereken en az bilgi. Uygulamanın ürün kataloğu
 * (dilekçe şablonları) bu arayüzü uygulayabilir; [Urun] varsayılan listedir.
 */
interface HukukiUrun {
    val ad: String
    val kol: YargiKolu
    /** Claude'da yüklenecek beceri (skill) adı. */
    val skill: String
    /**
     * Bu ürünün bağlı olduğu ana ürün (skill tablosundaki satır). Alt tür şablonlar ("Boşanma davası")
     * burada ana ürünü ("Dava dilekçesi") döndürmelidir; devir notu ikisini birlikte yazar.
     */
    val anaUrun: Urun? get() = this as? Urun
}

/**
 * Avukatın Claude'dan istediği hukuki ürün. Devir notunun "İSTENEN ÜRÜN" satırı buradan yazılır;
 * [skill] Claude'un yükleyeceği beceridir (claude.ai'deki skill adlarıyla aynı tutulmalıdır).
 */
enum class Urun(override val kol: YargiKolu, override val ad: String, override val skill: String) : HukukiUrun {
    IDARI_BASVURU(YargiKolu.IDARI, "İdareye başvuru / üst makama itiraz (İYUK 10-11)", "idari-yargi-dilekceleri"),
    IDARI_IPTAL(YargiKolu.IDARI, "İptal davası dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_TAM_YARGI(YargiKolu.IDARI, "Tam yargı davası dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_IPTAL_TAM_YARGI(YargiKolu.IDARI, "İptal ve tam yargı (birlikte) dava dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_VERGI(YargiKolu.IDARI, "Vergi davası dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_YD_TALEP(YargiKolu.IDARI, "Yürütmenin durdurulması talebi (ayrı dilekçe)", "idari-yargi-dilekceleri"),
    IDARI_YD_ITIRAZ(YargiKolu.IDARI, "Yürütmeyi durdurma kararına itiraz", "idari-yargi-dilekceleri"),
    IDARI_SAVUNMA(YargiKolu.IDARI, "Savunma dilekçesi (idare adına)", "idari-yargi-dilekceleri"),
    IDARI_CEVABA_CEVAP(YargiKolu.IDARI, "Savunmaya cevap (davacı ikinci dilekçesi)", "idari-yargi-dilekceleri"),
    IDARI_IKINCI_SAVUNMA(YargiKolu.IDARI, "İkinci savunma (idare)", "idari-yargi-dilekceleri"),
    IDARI_BEYAN(YargiKolu.IDARI, "Ara karar cevabı / beyan dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_BILIRKISI_ITIRAZ(YargiKolu.IDARI, "Bilirkişi / keşif raporuna itiraz", "idari-yargi-dilekceleri"),
    IDARI_ISTINAF(YargiKolu.IDARI, "İstinaf dilekçesi (Bölge İdare)", "idari-yargi-dilekceleri"),
    IDARI_ISTINAF_CEVAP(YargiKolu.IDARI, "İstinafa cevap dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_TEMYIZ(YargiKolu.IDARI, "Temyiz dilekçesi (Danıştay)", "idari-yargi-dilekceleri"),
    IDARI_TEMYIZ_CEVAP(YargiKolu.IDARI, "Temyize cevap dilekçesi", "idari-yargi-dilekceleri"),
    IDARI_YARGILAMANIN_YENILENMESI(YargiKolu.IDARI, "Yargılamanın yenilenmesi", "idari-yargi-dilekceleri"),
    IDARI_TAVZIH(YargiKolu.IDARI, "Kararın tavzihi / yazım hatası düzeltme", "idari-yargi-dilekceleri"),

    HUKUK_DAVA(YargiKolu.HUKUK, "Dava dilekçesi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_CEVAP(YargiKolu.HUKUK, "Cevap dilekçesi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_KARSI_DAVA(YargiKolu.HUKUK, "Karşı dava (cevapla birlikte)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_REPLIK(YargiKolu.HUKUK, "Cevaba cevap (replik)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_DUPLIK(YargiKolu.HUKUK, "İkinci cevap (düplik)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_BEYAN(YargiKolu.HUKUK, "Beyan dilekçesi (ön inceleme, delil / tanık listesi)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_ISLAH(YargiKolu.HUKUK, "Islah dilekçesi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_BILIRKISI_ITIRAZ(YargiKolu.HUKUK, "Bilirkişi raporuna itiraz", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_TEDBIR(YargiKolu.HUKUK, "İhtiyati tedbir talebi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_HACIZ(YargiKolu.HUKUK, "İhtiyati haciz talebi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_TEDBIR_ITIRAZ(YargiKolu.HUKUK, "İhtiyati tedbir / hacze itiraz", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_MUDAHALE(YargiKolu.HUKUK, "Davaya müdahale talebi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_ISTINAF(YargiKolu.HUKUK, "İstinaf dilekçesi (BAM)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_ISTINAF_CEVAP(YargiKolu.HUKUK, "İstinafa cevap / katılma yoluyla istinaf", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_TEMYIZ(YargiKolu.HUKUK, "Temyiz dilekçesi (Yargıtay)", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_TEMYIZ_CEVAP(YargiKolu.HUKUK, "Temyize cevap dilekçesi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_YARGILAMANIN_IADESI(YargiKolu.HUKUK, "Yargılamanın iadesi", "hukuk-yargilamasi-dilekceleri"),
    HUKUK_TAVZIH(YargiKolu.HUKUK, "Hükmün tavzihi / tashihi", "hukuk-yargilamasi-dilekceleri"),
    ICRA_ODEME_EMRI_ITIRAZ(YargiKolu.HUKUK, "İcra: ödeme emrine / borca itiraz", "hukuk-yargilamasi-dilekceleri"),
    ICRA_ITIRAZIN_KALDIRILMASI(YargiKolu.HUKUK, "İcra: itirazın kaldırılması talebi", "hukuk-yargilamasi-dilekceleri"),
    ICRA_ITIRAZIN_IPTALI(YargiKolu.HUKUK, "İcra: itirazın iptali davası", "hukuk-yargilamasi-dilekceleri"),
    ICRA_MENFI_TESPIT(YargiKolu.HUKUK, "İcra: menfi tespit / istirdat davası", "hukuk-yargilamasi-dilekceleri"),
    ICRA_SIKAYET(YargiKolu.HUKUK, "İcra: şikâyet (İİK 16)", "hukuk-yargilamasi-dilekceleri"),
    ICRA_ISTIHKAK(YargiKolu.HUKUK, "İcra: istihkak davası / beyanı", "hukuk-yargilamasi-dilekceleri"),

    CEZA_SIKAYET(YargiKolu.CEZA, "Suç duyurusu / şikâyet dilekçesi", "ceza-yargilamasi-dilekceleri"),
    CEZA_UZLASMA(YargiKolu.CEZA, "Uzlaşma / şikâyetten vazgeçme beyanı", "ceza-yargilamasi-dilekceleri"),
    CEZA_SORUSTURMA_SAVUNMA(YargiKolu.CEZA, "Soruşturma aşaması savunma / beyan", "ceza-yargilamasi-dilekceleri"),
    CEZA_KYOK_ITIRAZ(YargiKolu.CEZA, "Kovuşturmaya yer olmadığına itiraz (CMK 173)", "ceza-yargilamasi-dilekceleri"),
    CEZA_TUTUKLAMA_ITIRAZ(YargiKolu.CEZA, "Tutuklama / adli kontrole itiraz, tahliye talebi", "ceza-yargilamasi-dilekceleri"),
    CEZA_HAKIMLIK_ITIRAZ(YargiKolu.CEZA, "Sulh ceza hakimliği kararına itiraz (CMK 267)", "ceza-yargilamasi-dilekceleri"),
    CEZA_KATILMA(YargiKolu.CEZA, "Katılma (müdahil olma) talebi", "ceza-yargilamasi-dilekceleri"),
    CEZA_IDDIANAME_SAVUNMA(YargiKolu.CEZA, "İddianameye karşı savunma", "ceza-yargilamasi-dilekceleri"),
    CEZA_ESAS_SAVUNMA(YargiKolu.CEZA, "Esas hakkında mütalaaya karşı savunma", "ceza-yargilamasi-dilekceleri"),
    CEZA_BEYAN(YargiKolu.CEZA, "Delil / tanık talebi, beyan dilekçesi", "ceza-yargilamasi-dilekceleri"),
    CEZA_HAGB_ITIRAZ(YargiKolu.CEZA, "HAGB kararına itiraz", "ceza-yargilamasi-dilekceleri"),
    CEZA_ISTINAF(YargiKolu.CEZA, "İstinaf dilekçesi (BAM ceza dairesi)", "ceza-yargilamasi-dilekceleri"),
    CEZA_TEMYIZ(YargiKolu.CEZA, "Temyiz dilekçesi (Yargıtay)", "ceza-yargilamasi-dilekceleri"),
    CEZA_KANUN_YOLU_CEVAP(YargiKolu.CEZA, "İstinaf / temyiz başvurusuna cevap", "ceza-yargilamasi-dilekceleri"),
    CEZA_YARGILAMANIN_YENILENMESI(YargiKolu.CEZA, "Yargılamanın yenilenmesi (CMK 311)", "ceza-yargilamasi-dilekceleri"),
    CEZA_KANUN_YARARINA_BOZMA(YargiKolu.CEZA, "Kanun yararına bozma talebi (CMK 309)", "ceza-yargilamasi-dilekceleri"),
    CEZA_INFAZ(YargiKolu.CEZA, "İnfaz hakimliğine şikâyet / infaz itirazı", "ceza-yargilamasi-dilekceleri"),
    CEZA_TAZMINAT(YargiKolu.CEZA, "Koruma tedbirleri nedeniyle tazminat (CMK 141)", "ceza-yargilamasi-dilekceleri"),

    MUTALAA(YargiKolu.GENEL, "Hukuki mütalaa", "hukuki-mutalaa"),
    BILGI_NOTU(YargiKolu.GENEL, "Bilgi notu (müvekkil / yönetim için)", "bilgi-notu"),
    AYM_BIREYSEL_BASVURU(YargiKolu.GENEL, "AYM bireysel başvuru", "bireysel-basvuru"),
    AIHM_BASVURU(YargiKolu.GENEL, "AİHM başvurusu", "bireysel-basvuru"),
    IHTARNAME(YargiKolu.GENEL, "İhtarname / cevabi ihtarname", "diger-hukuki-belgeler"),
    ARABULUCULUK(YargiKolu.GENEL, "Arabuluculuk başvurusu / anlaşma metni", "diger-hukuki-belgeler"),
    SOZLESME_INCELEME(YargiKolu.GENEL, "Sözleşme inceleme notu", "diger-hukuki-belgeler"),
    DIGER(YargiKolu.GENEL, "Diğer (avukatın notunda yazılı)", "turkish-legal-research");

    /** Ekranda listede görünen ad. */
    val etiket: String get() = if (kol == YargiKolu.GENEL) ad else "${kol.ad} · $ad"

    companion object {
        /** Menü için: yargı koluna göre gruplanmış liste (İdari, Hukuk, Ceza, Genel sırasıyla). */
        fun grupla(): Map<YargiKolu, List<Urun>> = entries.groupBy { it.kol }

        /** Claude'daki beceri adları (her biri claude.ai'de ayrı skill). */
        val BECERILER: List<String> get() = entries.map { it.skill }.distinct()
    }
}

/** Müvekkilin dosyadaki sıfatı. */
enum class Sifat(val ad: String) {
    DAVACI("davacı"), DAVALI("davalı"), DAVALI_IDARE("davalı idare"),
    MUSTEKI("müşteki / katılan"), SUPHELI("şüpheli / sanık"),
    ALACAKLI("alacaklı"), BORCLU("borçlu"), DANISAN("danışan (dava yok)"),
}
