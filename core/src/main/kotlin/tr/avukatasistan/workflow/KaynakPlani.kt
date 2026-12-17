package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.net.IctihatKaynagi
import java.util.Locale

/**
 * "Kaynaklı soru": Gemma sorudan bir içtihat arama ifadesi ve ilgili kanun maddelerini çıkarır, uygulama bunları
 * Kendi Yargı'da arar ve bulunan karar ve madde metinleriyle cevaplatır. Bu nesne yalnızca istemi kurar ve
 * modelin çıktısını güvenli biçimde ayrıştırır; ağa çıkmaz.
 */
object KaynakPlani {
    data class Plan(val arama: String, val maddeler: List<Pair<String, String>>)

    private val TR = Locale.forLanguageTag("tr")

    fun istem(maskedQuestion: String): String = buildString {
        append("Bir Türk avukatının sorusu için Yargıtay kararı aranacak ve ilgili kanun maddesinin metni getirilecek.\n")
        append("Yalnızca şu iki satırı yaz, başka bir şey yazma:\n")
        append("ARAMA: soruyu anlatan 2-4 kelimelik Türkçe hukuki terim (kişi adı, tarih, tutar, numara yazma)\n")
        append("MADDE: ilgili kanun maddeleri \"kanun numarası/madde numarası\" biçiminde, en çok 2 tane, virgülle; emin değilsen boş bırak\n\n")
        append("Soru: ").append(maskedQuestion.take(1200)).append('\n')
    }

    fun coz(cikti: String): Plan {
        val satirlar = cikti.lines().map { it.trim().trimStart('*', '-', ' ') }
        val aramaHam = satirlar.firstOrNull { it.startsWith("ARAMA", ignoreCase = true) }?.substringAfter(':').orEmpty()
        val arama = temizle(aramaHam)
        val maddeHam = satirlar.firstOrNull { it.startsWith("MADDE", ignoreCase = true) }?.substringAfter(':').orEmpty()
        val maddeler = Regex("(\\d{3,5})\\s*(?:sayılı[^/,]*?)?/\\s*((?:ek |geçici )?\\d{1,4})", RegexOption.IGNORE_CASE)
            .findAll(maddeHam).map { it.groupValues[1] to it.groupValues[2].lowercase(TR) }.distinct().take(2).toList()
        return Plan(arama, maddeler)
    }

    /** Arama ifadesinden etiket, rakam ve noktalama atılır; en çok 5 kelime kalır. Kişisel veri bu yoldan sızmaz. */
    fun temizle(s: String): String = s
        .replace(MaskingVault.PLACEHOLDER, " ")
        .replace(Regex("\\[[^\\]]*]"), " ")
        .replace(Regex("[\\d\"'“”()\\[\\]{}.,;:!?/\\\\-]"), " ")
        .split(Regex("\\s+")).filter { it.length >= 3 }.take(5).joinToString(" ")

    /** Arama sonuç vermezse kullanılacak, giderek kısalan sorgular (tırnaklı ifade tek parça sayılır). */
    fun genisletmeler(arama: String): List<String> {
        val k = Regex("\"[^\"]+\"|\\S+").findAll(arama).map { it.value }.toList()
        return (k.size downTo 1).map { n -> k.take(n).joinToString(" ") }.ifEmpty { listOfNotNull(arama.takeIf { it.isNotBlank() }) }
    }

    /**
     * Sık sorulan konular için elle hazırlanmış arama ifadesi ve kanun maddeleri. Telefonda Gemma'nın kendi ürettiği
     * arama kelimeleri çok genel kaldı ("işten ayrılma tazminatları") ve alakasız karar getirdi; madde numarası da
     * önermedi. Eşleşen konu varsa model çağrılmaz. Her grup "bunlardan biri geçsin", tüm gruplar "hepsi geçsin" demektir.
     */
    data class Konu(
        val ad: String, val gruplar: List<List<String>>, val arama: String, val maddeler: List<Pair<String, String>>,
        val odak: String = "", val mahkeme: String = "yargitay",
    )

    /** Uzun kararda hangi pasajların alınacağı: konunun odak ifadesi ya da arama parçalarının "OR" ile bağlanmışı. */
    fun odak(arama: String, konu: Konu?): String = konu?.odak?.takeIf { it.isNotBlank() }
        ?: Regex("\"[^\"]+\"|\\S+").findAll(arama).map { it.value }.filter { it.length >= 4 }.joinToString(" OR ")

    val KONULAR = listOf(
        Konu("Ücreti ödenmeyen işçinin feshi", listOf(listOf("ücret", "maaş"), listOf("ödenm", "ödemiyor", "verilm")),
            "\"ücretin ödenmemesi\" \"ihbar tazminatına hak kazanamayacağı\"", listOf("4857" to "24", "1475" to "14"),
            odak = "\"ihbar tazminatına hak\" OR \"ücretin ödenmemesi\" OR \"kıdem tazminatına hak\""),
        Konu("İşe iade", listOf(listOf("işe iade")), "\"işe iade\" \"geçerli neden\"", listOf("4857" to "18", "4857" to "20")),
        Konu("Fazla çalışma", listOf(listOf("fazla mesai", "fazla çalışma")), "\"fazla çalışma\" ispat tanık", listOf("4857" to "41")),
        Konu("Mobbing", listOf(listOf("mobbing", "psikolojik taciz", "yıldırma")), "mobbing \"psikolojik taciz\"", listOf("6098" to "417", "4857" to "24")),
        Konu("Kıdem tazminatı", listOf(listOf("kıdem")), "\"kıdem tazminatı\" \"haklı nedenle\"", listOf("1475" to "14")),
        Konu("İhbar tazminatı", listOf(listOf("ihbar tazminat")), "\"ihbar tazminatı\" \"bildirim süresi\"", listOf("4857" to "17")),
        Konu("İki haklı ihtar", listOf(listOf("kira"), listOf("ihtar")), "\"iki haklı ihtar\" tahliye \"kira yılı\"", listOf("6098" to "352")),
        Konu("Kira tespiti", listOf(listOf("kira"), listOf("tespit", "artış", "artır")), "\"kira tespiti\" \"hak ve nesafet\"", listOf("6098" to "344")),
        // Yeni malik "ihtiyaç" dese de TBK 351 uygulanır: İhtiyaç nedeniyle tahliye'den önce gelmeli.
        Konu("Kiralananı yeni edinen", listOf(listOf("yeni malik", "yeni aldım", "satın aldığım", "satın aldım", "evi aldım", "yeni sahib", "yeni aldığım"), listOf("kiracı", "tahliye", "çıkar")),
            "\"yeni malik\" \"gereksinim\" tahliye \"altı ay\"", listOf("6098" to "351")),
        Konu("Kira depozitosu", listOf(listOf("depozito", "güvence bedel", "teminat bedel", "güvence parası")), "depozito \"güvence\" kiracı iade", listOf("6098" to "342")),
        Konu("İhtiyaç nedeniyle tahliye", listOf(listOf("ihtiyaç"), listOf("tahliye", "çıkar")), "\"ihtiyaç nedeniyle\" tahliye samimi", listOf("6098" to "350")),
        Konu("Kira bedelinin ödenmemesi", listOf(listOf("kira"), listOf("ödem", "ödenm")), "\"kira bedelinin ödenmemesi\" temerrüt tahliye", listOf("6098" to "315")),
        Konu("Ayıplı araç", listOf(listOf("araç", "araba", "otomobil", "sıfır km", "sıfır kilometre"), listOf("ayıp", "arıza", "servis")),
            "\"sıfır kilometre\" ayıplı \"misli ile\"", listOf("6502" to "11")),
        Konu("Ayıplı mal", listOf(listOf("ayıplı", "ayıp")), "\"ayıplı mal\" \"seçimlik hak\"", listOf("6502" to "11")),
        Konu("Zina nedeniyle boşanma", listOf(listOf("zina", "aldatt", "aldatıyor", "aldatma", "aldatıl")), "zina boşanma \"altı ay\"", listOf("4721" to "161", "4721" to "174")),
        Konu("Edinilmiş mallara katılma", listOf(listOf("mal paylaş", "mal rejimi", "edinilmiş mal", "katılma alacağı", "katkı payı", "mallar nasıl bölün", "malları bölüş")),
            "\"katılma alacağı\" \"edinilmiş mal\"", listOf("4721" to "236", "4721" to "225")),
        Konu("Ziynet eşyası", listOf(listOf("ziynet", "düğün takı", "takılar", "düğünde takılan", "bilezik")), "\"ziynet eşyası\" \"kadına ait\" ispat", emptyList()),
        Konu("Boşanmada tazminat", listOf(listOf("boşan"), listOf("tazminat")), "boşanma \"manevi tazminat\" kusur", listOf("4721" to "174")),
        Konu("Nafaka", listOf(listOf("nafaka")), "\"yoksulluk nafakası\" \"ekonomik durum\"", listOf("4721" to "175")),
        Konu("Velayet", listOf(listOf("velayet")), "velayet \"çocuğun üstün yararı\"", listOf("4721" to "182")),
        // Telefon testi (2026-12-17): zamanaşımı sorusunda 85. madde geldi, zamanaşımını düzenleyen 109. madde gelmedi.
        Konu("Trafik kazasında zamanaşımı", listOf(listOf("trafik", "değer kaybı", "araç hasar", "aracımda"), listOf("zamanaşım", "zaman aşım", "hangi süre", "ne kadar süre")),
            "\"değer kaybı\" zamanaşımı", listOf("2918" to "109", "2918" to "97"), odak = "zamanaşımı OR \"iki yıl\" OR \"zarar görenin\""),
        Konu("Trafik kazası değer kaybı", listOf(listOf("değer kaybı")), "\"değer kaybı\" trafik kaza", listOf("2918" to "85", "2918" to "97")),
        Konu("İtirazın iptali", listOf(listOf("itirazın iptali")), "\"itirazın iptali\" \"icra inkar tazminatı\"", listOf("2004" to "67")),
        Konu("Menfi tespit", listOf(listOf("menfi tespit")), "\"menfi tespit\" icra", listOf("2004" to "72")),
        Konu("Destekten yoksun kalma", listOf(listOf("destekten yoksun", "destek tazminat", "öldü", "vefat", "hayatını kaybet"), listOf("tazminat", "kaza")),
            "\"destekten yoksun kalma\" tazminat", listOf("6098" to "53", "2918" to "97")),
        Konu("Manevi tazminat", listOf(listOf("manevi tazminat")), "\"manevi tazminat\" \"kişilik hakkı\"", listOf("6098" to "56")),
        Konu("Ortaklıktan çıkma", listOf(listOf("limited", "ltd"), listOf("çıkma", "çıkmak", "ayrılma", "ayrılmak")), "\"limited şirket\" \"haklı sebeple çıkma\"", listOf("6102" to "638")),
        Konu("Limited şirketin kamu borcu", listOf(listOf("limited", "ltd", "şirket müdür"), listOf("vergi", "amme", "sgk", "prim borc", "kamu borc", "kamu alaca")),
            "\"kanuni temsilci\" \"amme alacağı\" limited", listOf("6183" to "35"), mahkeme = "danistay"),
        Konu("Limited şirket müdürünün sorumluluğu", listOf(listOf("limited", "ltd", "şirket müdür"), listOf("müdür", "yönetici"), listOf("sorumlu", "zarar", "tazminat", "borç")),
            "\"müdürün sorumluluğu\" \"limited şirket\" zarar", listOf("6102" to "553", "6102" to "644")),
        Konu("Komşu ağacının dalları", listOf(listOf("ağaç", "dal", "kök"), listOf("komşu")), "komşu ağaç dal taşma", listOf("4721" to "740", "4721" to "737")),
        Konu("Komşuluk hukuku", listOf(listOf("komşu"), listOf("gürültü", "koku", "duman", "rahatsız", "taşkın", "sarsıntı", "zarar")), "\"komşuluk hukuku\" taşkınlık", listOf("4721" to "737", "4721" to "730")),
        Konu("Kötü niyet tazminatı", listOf(listOf("kötü niyet tazminat", "kötüniyet tazminat")), "\"kötüniyet tazminatı\" \"fesih hakkının kötüye\"", listOf("4857" to "17")),
        Konu("Hizmet tespiti", listOf(listOf("hizmet tespit", "sigortasız", "sigortamı yatırma", "sigortam yatırıl", "kayıt dışı", "sgk'ya bildir", "sigorta girişi")),
            "\"hizmet tespiti\" \"beş yıl\" sigortalı", listOf("5510" to "86")),
        Konu("Şikayet süresi", listOf(listOf("şikayet", "şikâyet"), listOf("suç", "savcı", "hakaret", "tehdit", "şikayete bağlı", "şikâyete bağlı"), listOf("süre", "altı ay", "gün", "ne zaman", "geç", "kaç")),
            "\"şikayet süresi\" \"altı ay\"", listOf("5237" to "73")),
        Konu("Tutuklamaya itiraz", listOf(listOf("tutuklama", "tutuklandı", "tutuklu", "adli kontrol"), listOf("itiraz", "tahliye", "salıver")),
            "tutuklama itiraz \"sulh ceza\"", listOf("5271" to "268", "5271" to "104")),
        Konu("Karşılıksız çek", listOf(listOf("karşılıksız"), listOf("çek")), "\"karşılıksız çek\" \"adli para cezası\"", listOf("5941" to "5")),
        Konu("Ecrimisil", listOf(listOf("ecrimisil", "haksız işgal")), "ecrimisil \"haksız işgal\" paydaş", listOf("4721" to "995")),
        Konu("Muris muvazaası", listOf(listOf("muvazaa", "danışık")), "\"muris muvazaası\" \"tapu iptali\"", listOf("6098" to "19")),
        // Kullanıcı "muvazaa" demeden anlatabiliyor (telefon testi: "mal kaçırmak için satış gibi gösterip devretti").
        Konu("Muris muvazaası", listOf(listOf("miras", "muris", "babam", "annem", "ölen", "vefat"), listOf("mal kaçır", "satış gibi", "satmış gibi", "göstermelik", "bağış", "gizle", "aslında")),
            "\"muris muvazaası\" \"tapu iptali\"", listOf("6098" to "19"), odak = "\"muris muvazaası\" OR \"mal kaçırma\" OR \"1.4.1974\""),
        Konu("Kat mülkiyeti aidat", listOf(listOf("aidat", "ortak gider")), "\"ortak gider\" aidat \"kat mülkiyeti\"", listOf("634" to "20")),
        Konu("Ortaklığın giderilmesi", listOf(listOf("ortaklığın giderilmesi", "izale", "şuyuu", "hisseli tapu", "hisseli taşınmaz", "paydaş")),
            "\"ortaklığın giderilmesi\" \"aynen taksim\"", listOf("4721" to "699")),
        Konu("Tenkis", listOf(listOf("tenkis", "saklı pay")), "tenkis \"saklı pay\"", listOf("4721" to "560", "4721" to "571")),
        Konu("Mirasın reddi", listOf(listOf("mirasın reddi", "mirası reddet", "reddi miras", "mirası red", "borçlu öldü", "borçlarıyla miras")),
            "\"mirasın reddi\" \"üç ay\"", listOf("4721" to "606", "4721" to "605")),
        Konu("Vasiyetnamenin iptali", listOf(listOf("vasiyetname")), "\"vasiyetnamenin iptali\" ehliyet", listOf("4721" to "557", "4721" to "559")),
        Konu("HAGB", listOf(listOf("hükmün açıklanmasının geri bırakılması", "hagb")), "\"hükmün açıklanmasının geri bırakılması\" \"denetim süresi\"", listOf("5271" to "231")),
        Konu("İdari dava süresi", listOf(listOf("idari dava", "iptal davası", "tam yargı", "idare mahkemesi", "idareye başvur"), listOf("süre", "gün", "zamanaşım", "ne zaman")),
            "\"dava açma süresi\" \"idari işlem\"", listOf("2577" to "7", "2577" to "11"), mahkeme = "danistay"),
        // 12 soruluk telefon testinde tablo dışı kalıp yanlış/ilgisiz cevaplanan konular ve sık sorulan süreler.
        Konu("İzinsiz alt kira", listOf(listOf("kiracı", "kiralanan", "kiraladığım", "evimi", "kirada"), listOf("başkasına kirala", "başkasına kiraya", "alt kira", "devretmiş", "başkasına devret", "izinsiz")),
            "\"alt kira\" \"yazılı rıza\" tahliye", listOf("6098" to "322", "6098" to "316")),
        Konu("Yıllık izin ücreti", listOf(listOf("yıllık izin", "izinlerimi", "izin ücreti", "kullanılmayan izin")), "\"yıllık izin ücreti\" \"kullanılmayan\"", listOf("4857" to "59", "4857" to "53")),
        Konu("Tahliye taahhüdü", listOf(listOf("tahliye taahhüd", "tahliye taahhüt")), "\"tahliye taahhüdü\" \"bir ay\"", listOf("6098" to "352")),
        Konu("Anlaşmalı boşanma", listOf(listOf("anlaşmalı boşan", "anlaşarak boşan")), "\"anlaşmalı boşanma\" protokol", listOf("4721" to "166")),
        Konu("Kanun yolu süresi", listOf(listOf("istinaf", "temyiz"), listOf("süre", "gün", "hafta", "ne zaman", "kaç")), "istinaf \"başvuru süresi\" tebliğ", listOf("6100" to "345", "5271" to "273")),
        Konu("Bilirkişi raporuna itiraz", listOf(listOf("bilirkişi"), listOf("itiraz", "karşı")), "\"bilirkişi raporuna itiraz\" \"iki hafta\"", listOf("6100" to "281")),
        Konu("Ödeme emrine itiraz", listOf(listOf("ödeme emri", "icra takibi", "icra takibine", "takibe itiraz"), listOf("itiraz", "süre", "gün")),
            "\"ödeme emrine itiraz\" süre", listOf("2004" to "62", "2004" to "168")),
        Konu("Haksız fiil tazminatı", listOf(listOf("haksız fiil")), "\"haksız fiil\" \"maddi tazminat\" kusur", listOf("6098" to "49")),
    )

    /**
     * Konu tablosunda olmayan sorularda, seçilen kararların kendi gerekçesinde en sık atıf yapılan kanun maddeleri
     * (ör. "TMK'nın 740. maddesi"). Telefon testinde (2026-12-17) tablo dışı sorularda Gemma'nın önerdiği madde
     * ilgisizdi (komşu ağacı sorusuna TCK 30); kararların dayandığı madde daha isabetli. Sıklığa göre, en çok [adet].
     */
    fun atifAdaylari(kararMetinleri: List<String>, haric: List<Pair<String, String>>, adet: Int = 3): List<Pair<String, String>> {
        val sayac = LinkedHashMap<Pair<String, String>, Int>()
        for (m in kararMetinleri) {
            tr.avukatasistan.handoff.KuralCikarim.mevzuat(m).forEach { a ->
                val no = a.kanunNo ?: return@forEach
                val md = Regex("^\\d{1,4}").find(a.madde)?.value ?: return@forEach
                val k = no to md
                if (k !in haric) sayac[k] = (sayac[k] ?: 0) + 1
            }
        }
        return sayac.entries.sortedByDescending { it.value }.take(adet).map { it.key }
    }

    fun konu(soru: String): Konu? {
        val s = soru.lowercase(TR)
        return KONULAR.firstOrNull { k -> k.gruplar.all { g -> g.any { it in s } } }
    }

    private val DOLGU = setOf("müvekkil", "müvekkilim", "müvekkilimin", "dayanak", "künyesini", "künyesiyle", "maddesini", "olarak", "kendisi", "isteyebilir")

    /** Kararın soruyla ilgisi: sorudaki kelime köklerinden (ilk 5 harf) kaçı karar metninde geçiyor. */
    fun puan(metin: String, soru: String): Int {
        val m = metin.lowercase(TR)
        return soru.lowercase(TR).split(Regex("[^\\p{L}]+")).filter { it.length >= 5 && it !in DOLGU }
            .map { it.take(5) }.distinct().count { it in m }
    }

    /**
     * Modelin önerdiği madde konuyla ilgili mi? Kanun numarası küçük modelde sık şaşıyor; maddenin metninde arama
     * kelimelerinden en az birinin kökü (ilk 5 harf) geçmiyorsa kaynak olarak kullanılmaz.
     */
    fun maddeIlgili(madde: IctihatKaynagi, arama: String): Boolean {
        val metin = madde.metin.lowercase(TR)
        val kokler = arama.lowercase(TR).split(' ').filter { it.length >= 5 }.map { it.take(5) }
        return kokler.isEmpty() || kokler.any { it in metin }
    }
}
