package tr.avukatasistan.sure

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Usul süreleri hesaplayıcı. Tarih hesabı dil modeline BIRAKILMAZ; burada kanundaki kurallarla yapılır.
 *
 * Dayanaklar (metinler 2026-12-16'da Kendi Yargı'dan kontrol edildi):
 *  - HMK 92: gün olarak süre, tebliğ günü sayılmaz; hafta/ay süresi başladığı güne karşılık gelen günde biter,
 *    o ayda karşılık gelen gün yoksa ayın son günü biter. İİK 19 ve İYUK 8/1 aynı esası koyar.
 *  - HMK 93, İİK 19, İYUK 8/2: son gün resmî tatile rastlarsa izleyen ilk iş günü biter.
 *  - HMK 102-104: adli tatil 20 Temmuz - 31 Ağustos; adli tatile tabi işlerde süre tatilde biterse
 *    tatilin bittiği günden itibaren bir hafta uzar. HMK 103'teki işler (ör. işçinin açtığı davalar,
 *    nafaka, ihtiyati tedbir) tatile tabi değildir.
 *  - İYUK 8/3: süre çalışmaya ara vermede biterse ara vermenin bittiği günü izleyen tarihten itibaren 7 gün uzar.
 *  - CMK 331/4: adli tatile rastlayan süreler tatilin bittiği günden itibaren üç gün uzatılmış sayılır
 *    (tutuklu işler hariç).
 *  - 2429 s. Kanun m.2: genel tatiller; dini bayramlarda arife 13.00'ten itibaren tatildir.
 */
object SureHesaplayici {

    enum class Birim { GUN, HAFTA, AY }

    /** Adli tatil kuralı hangi kanuna göre uygulanır. */
    enum class Rejim(val ad: String) {
        HMK("HMK"), IIK("İİK"), CMK("CMK"), IYUK("İYUK"), DIGER("Diğer")
    }

    data class SureTuru(
        val id: String,
        val ad: String,
        val miktar: Int,
        val birim: Birim,
        val rejim: Rejim,
        val dayanak: String,
        /** Sürenin hangi olaydan başladığı (ekranda tarih alanının etiketi). */
        val baslangic: String,
        val not: String = "",
    )

    val TURLER = listOf(
        SureTuru("hmk-cevap", "Cevap dilekçesi (hukuk)", 2, Birim.HAFTA, Rejim.HMK, "HMK m.127", "Dava dilekçesinin tebliğ tarihi",
            "Bir defaya mahsus, en çok bir aylık ek süre istenebilir (süre içinde başvurulmalı)."),
        SureTuru("hmk-istinaf", "İstinaf (hukuk)", 2, Birim.HAFTA, Rejim.HMK, "HMK m.345", "Gerekçeli kararın tebliğ tarihi",
            "Özel kanunlardaki farklı süreler saklıdır."),
        SureTuru("hmk-temyiz", "Temyiz (hukuk)", 2, Birim.HAFTA, Rejim.HMK, "HMK m.361", "BAM kararının tebliğ tarihi"),
        SureTuru("is-arabulucu", "İşe iade: arabulucuya başvuru", 1, Birim.AY, Rejim.DIGER, "İş K. m.20", "Fesih bildiriminin tebliğ tarihi",
            "Arabuluculukta anlaşma olmazsa son tutanaktan itibaren iki hafta içinde dava açılır."),
        SureTuru("tbk-iki-ihtar", "Kira: iki haklı ihtar davası", 1, Birim.AY, Rejim.DIGER, "TBK m.352/2", "Kira yılının bitiş tarihi",
            "Bir yıldan kısa sözleşmelerde kira süresinin bitiminden başlar."),
        SureTuru("iik-itiraz", "Ödeme emrine itiraz", 7, Birim.GUN, Rejim.IIK, "İİK m.62", "Ödeme emrinin tebliğ tarihi"),
        SureTuru("iik-sikayet", "İcra şikâyeti", 7, Birim.GUN, Rejim.IIK, "İİK m.16", "İşlemin öğrenildiği tarih"),
        SureTuru("cmk-istinaf", "İstinaf (ceza)", 2, Birim.HAFTA, Rejim.CMK, "CMK m.273", "Gerekçeli hükmün tebliğ tarihi"),
        SureTuru("cmk-temyiz", "Temyiz (ceza)", 2, Birim.HAFTA, Rejim.CMK, "CMK m.291", "Gerekçeli hükmün tebliğ tarihi"),
        SureTuru("cmk-itiraz", "Karara itiraz (ceza)", 2, Birim.HAFTA, Rejim.CMK, "CMK m.268", "Kararın öğrenildiği tarih"),
        SureTuru("iyuk-iptal", "İptal / tam yargı davası", 60, Birim.GUN, Rejim.IYUK, "İYUK m.7", "Yazılı bildirim tarihi",
            "Özel kanunlarda ayrı süre olabilir."),
        SureTuru("iyuk-vergi", "Vergi davası", 30, Birim.GUN, Rejim.IYUK, "İYUK m.7", "Tebliğ tarihi"),
        SureTuru("iyuk-istinaf", "İstinaf (idari yargı)", 30, Birim.GUN, Rejim.IYUK, "İYUK m.45", "Kararın tebliğ tarihi"),
        SureTuru("iyuk-temyiz", "Temyiz (idari yargı)", 30, Birim.GUN, Rejim.IYUK, "İYUK m.46", "Kararın tebliğ tarihi"),
    )

    data class Sonuc(
        val sonGun: LocalDate,
        val adimlar: List<String>,
        val uyarilar: List<String>,
        val dayanak: String,
    )

    private val ADLI_TATIL_BASI = MonthDay.of(7, 20)
    private val ADLI_TATIL_SONU = MonthDay.of(8, 31)

    private val SABIT_TATILLER = mapOf(
        MonthDay.of(1, 1) to "Yılbaşı", MonthDay.of(4, 23) to "Ulusal Egemenlik ve Çocuk Bayramı",
        MonthDay.of(5, 1) to "Emek ve Dayanışma Günü", MonthDay.of(5, 19) to "Atatürk'ü Anma, Gençlik ve Spor Bayramı",
        MonthDay.of(7, 15) to "Demokrasi ve Milli Birlik Günü", MonthDay.of(8, 30) to "Zafer Bayramı",
        MonthDay.of(10, 29) to "Cumhuriyet Bayramı",
    )

    /** Dini bayramlar (Diyanet takvimi): arife ve bayram günleri. Tabloda olmayan yıl için uyarı verilir. */
    private data class Bayram(val ad: String, val arife: LocalDate, val gunSayisi: Int)

    private val BAYRAMLAR = listOf(
        Bayram("Ramazan Bayramı", LocalDate.of(2025, 3, 29), 3), Bayram("Kurban Bayramı", LocalDate.of(2025, 6, 5), 4),
        Bayram("Ramazan Bayramı", LocalDate.of(2026, 3, 19), 3), Bayram("Kurban Bayramı", LocalDate.of(2026, 5, 26), 4),
        Bayram("Ramazan Bayramı", LocalDate.of(2027, 3, 8), 3), Bayram("Kurban Bayramı", LocalDate.of(2027, 5, 15), 4),
    )
    val BAYRAM_TABLOSU_YILLARI = BAYRAMLAR.map { it.arife.year }.toSortedSet()

    private val TARIH = DateTimeFormatter.ofPattern("d MMMM yyyy EEEE", Locale.forLanguageTag("tr"))
    fun yaz(d: LocalDate): String = TARIH.format(d)

    /** Tam gün tatil mi? Açıklaması ya da null. Hafta sonu yargı uygulamasında tatil sayılır. */
    fun tatil(d: LocalDate): String? {
        if (d.dayOfWeek == DayOfWeek.SATURDAY) return "Cumartesi"
        if (d.dayOfWeek == DayOfWeek.SUNDAY) return "Pazar"
        SABIT_TATILLER[MonthDay.from(d)]?.let { return it }
        BAYRAMLAR.forEach { b -> if (d.isAfter(b.arife) && !d.isAfter(b.arife.plusDays(b.gunSayisi.toLong()))) return b.ad }
        return null
    }

    /** Yarım gün (13.00'ten sonra tatil) mi? */
    fun yarimGun(d: LocalDate): String? {
        if (MonthDay.from(d) == MonthDay.of(10, 28)) return "Cumhuriyet Bayramı arifesi"
        return BAYRAMLAR.firstOrNull { it.arife == d }?.let { "${it.ad} arifesi" }
    }

    fun adliTatilde(d: LocalDate): Boolean {
        val md = MonthDay.from(d)
        return !md.isBefore(ADLI_TATIL_BASI) && !md.isAfter(ADLI_TATIL_SONU)
    }

    /**
     * @param baslangic tebliğ/öğrenme tarihi (süre bu tarihi izleyen günden işlemeye başlar)
     * @param adliTatileTabi false ise adli tatil uzatması uygulanmaz (ör. HMK 103 işleri, tutuklu ceza işleri)
     */
    fun hesapla(tur: SureTuru, baslangic: LocalDate, adliTatileTabi: Boolean = true): Sonuc =
        hesapla(tur.miktar, tur.birim, tur.rejim, baslangic, adliTatileTabi, tur.dayanak, tur.not)

    fun hesapla(
        miktar: Int, birim: Birim, rejim: Rejim, baslangic: LocalDate,
        adliTatileTabi: Boolean = true, dayanak: String = "", not: String = "",
    ): Sonuc {
        require(miktar > 0) { "Süre sıfırdan büyük olmalı" }
        val adimlar = mutableListOf<String>()
        val uyarilar = mutableListOf<String>()
        adimlar += "Başlangıç: ${yaz(baslangic)} (bu gün sayılmaz)"

        var son = when (birim) {
            Birim.GUN -> baslangic.plusDays(miktar.toLong())
            Birim.HAFTA -> baslangic.plusWeeks(miktar.toLong())
            Birim.AY -> baslangic.plusMonths(miktar.toLong())
        }
        val birimAdi = when (birim) { Birim.GUN -> "gün"; Birim.HAFTA -> "hafta"; Birim.AY -> "ay" }
        adimlar += "$miktar $birimAdi sonrası: ${yaz(son)}"

        // Adli tatil (çalışmaya ara verme)
        if (adliTatilde(son)) {
            val tatilSonu = LocalDate.of(son.year, 8, 31)
            val uzama = when {
                !adliTatileTabi -> null
                rejim == Rejim.HMK -> 7L to "HMK m.104: adli tatilin bittiği günden itibaren bir hafta uzar"
                rejim == Rejim.IYUK -> 7L to "İYUK m.8/3: ara vermenin bittiği günü izleyen tarihten itibaren yedi gün uzar"
                rejim == Rejim.CMK -> 3L to "CMK m.331/4: tatilin bittiği günden itibaren üç gün uzar"
                else -> null
            }
            if (uzama != null) {
                son = tatilSonu.plusDays(uzama.first)
                adimlar += "Son gün adli tatilde. ${uzama.second}: ${yaz(son)}"
            } else {
                uyarilar += when {
                    !adliTatileTabi -> "Son gün adli tatilde; bu iş adli tatile tabi değil diye seçildiği için uzatma yapılmadı."
                    rejim == Rejim.IIK -> "Son gün adli tatilde. İcra dairesi süreleri adli tatilde de işler; uzatma yapılmadı."
                    else -> "Son gün adli tatilde; bu süre için adli tatil uzatması uygulanmadı, özel hükmü kontrol edin."
                }
            }
        }

        // Son gün tatile rastlarsa izleyen ilk iş günü
        var kayma = 0
        while (true) {
            val neden = tatil(son) ?: break
            val sonraki = son.plusDays(1)
            if (kayma == 0) adimlar += "Son gün tatile rastlıyor ($neden); izleyen ilk iş gününe uzar"
            son = sonraki
            if (++kayma > 15) break
        }
        if (kayma > 0) adimlar += "Tatil sonrası ilk iş günü: ${yaz(son)}"

        yarimGun(son)?.let {
            uyarilar += "Son gün $it: resmî daireler 13.00'te kapanır. Uygulamada farklı görüşler var; dilekçeyi öğleden önce verin."
        }
        val yillar = (baslangic.year..son.year)
        if (yillar.any { it !in BAYRAM_TABLOSU_YILLARI }) {
            uyarilar += "Dini bayram tablosu ${BAYRAM_TABLOSU_YILLARI.first()}-${BAYRAM_TABLOSU_YILLARI.last()} yıllarını kapsıyor; bu hesapta bayramları elle kontrol edin."
        }
        if (not.isNotBlank()) uyarilar += not
        uyarilar += "Tebliğ tarihi, tebligatın usule uygunluğu ve özel kanun hükümleri avukat tarafından kontrol edilmelidir."
        adimlar += "SON GÜN: ${yaz(son)}, mesai bitimi"
        return Sonuc(son, adimlar, uyarilar, dayanak)
    }
}
