package tr.avukatasistan.mask

/** Ad/soyad sözlükleri ve isim olmayan büyük harfli kelimeler. */
object NameLists {
    val firstNames: Set<String> by lazy { load("adlar.txt") }
    val surnames: Set<String> by lazy { load("soyadlar.txt") }

    /** Ardından isim gelmesi beklenen rol/unvan kelimeleri (küçük harf). */
    val roleWords: Set<String> = setOf(
        "davacı", "davacılar", "davalı", "davalılar", "müvekkil", "müvekkilim", "müvekkilimiz", "şüpheli", "şüpheliler",
        "sanık", "sanıklar", "mağdur", "mağdurlar", "müşteki", "müştekiler", "katılan", "katılanlar", "tanık", "tanıklar",
        "borçlu", "borçlular", "alacaklı", "alacaklılar", "vekili", "vekilleri", "av", "av.", "avukat", "sayın", "bay", "bayan",
        "hakim", "hâkim", "katip", "kâtip", "bilirkişi", "mirasçı", "mirasçılar", "muris", "murisi", "müteveffa", "eşi",
        "annesi", "babası", "temsilcisi", "veli", "velisi", "vasi", "vasisi", "kayyum", "kayyımı", "müdafi", "müdafii",
        "işçi", "kiracı", "malik", "maliki", "şikayetçi", "şikâyetçi", "ihbar", "savcı", "savcısı", "yetkilisi",
        "müdürü", "ortağı", "kefil", "keşideci", "lehtar", "hamil", "ciranta", "itiraz", "eden", "dr", "dr.", "prof", "prof.",
        "uzman", "doç", "doç.", "sn", "sn.", "zabıt", "üye", "başkan", "reis", "arabulucu",
        // 2026-12 eklenenler (trafik/iş/aile belgeleri): ardından çoğunlukla kişi adı gelir.
        "sürücü", "sürücüsü", "yolcu", "yaya", "maktul", "işveren", "işvereni", "çalışan", "yönetici", "yöneticisi",
        "kardeşi", "arkadaşı", "komşusu", "oğlu", "kızı", "amcası", "dayısı", "teyzesi", "halası", "yeğeni", "torunu",
        "damadı", "gelini", "nişanlısı", "ustabaşı", "memur", "memuru", "komiser", "doktor", "hemşire",
        "öğretmen", "öğretmeni", "öğrenci", "öğrencisi", "doğumlu", "çocuğu", "çocukları",
    )

    /** 81 il adı (küçük harf). Kişi adı sanılmasın diye ("murisi İzmir'e götürdü"); adres içindeyse adres dedektörü maskeler. */
    val provinces: Set<String> = setOf(
        "adana", "adıyaman", "afyonkarahisar", "afyon", "ağrı", "amasya", "ankara", "antalya", "artvin", "balıkesir",
        "bilecik", "bingöl", "bitlis", "bolu", "burdur", "bursa", "çanakkale", "çankırı", "çorum", "denizli", "diyarbakır",
        "edirne", "elazığ", "erzincan", "erzurum", "eskişehir", "gaziantep", "giresun", "gümüşhane", "hakkari", "hatay",
        "ısparta", "isparta", "mersin", "istanbul", "izmir", "kars", "kastamonu", "kayseri", "kırklareli", "kırşehir", "kocaeli",
        "konya", "kütahya", "malatya", "manisa", "kahramanmaraş", "mardin", "muğla", "muş", "nevşehir", "niğde", "ordu", "rize",
        "sakarya", "samsun", "siirt", "sinop", "sivas", "tekirdağ", "tokat", "trabzon", "tunceli", "şanlıurfa", "uşak", "van",
        "yozgat", "zonguldak", "aksaray", "bayburt", "karaman", "kırıkkale", "batman", "şırnak", "bartın", "ardahan", "iğdır",
        "yalova", "karabük", "kilis", "osmaniye", "düzce",
    )

    /** İsim dizisini kesen büyük harfli kurum/hukuk kelimeleri (küçük harf). */
    val stopWords: Set<String> = setOf(
        "mahkemesi", "mahkemesine", "mahkeme", "asliye", "hukuk", "ceza", "ağır", "sulh", "icra", "iflas", "dairesi", "dairesine",
        "daire", "başkanlığı", "başkanlığına", "müdürlüğü", "müdürlüğüne", "cumhuriyet", "başsavcılığı", "başsavcılığına",
        "savcılığı", "bakanlığı", "bakanlığına", "kurumu", "kurumuna", "bankası", "banka", "şirketi", "şirket", "a.ş.", "ltd.",
        "şti.", "mahallesi", "mah.", "mh.", "caddesi", "cad.", "cd.", "sokak", "sokağı", "sok.", "sk.", "bulvarı", "blv.",
        "apartmanı", "apt.", "sitesi", "belediyesi", "belediye", "valiliği", "kaymakamlığı", "üniversitesi", "hastanesi",
        "noterliği", "noter", "tapu", "sicil", "türkiye", "t.c.", "tc", "yargıtay", "danıştay", "anayasa", "bölge", "adliye",
        "adliyesi", "vekili", "vekilleri", "adına", "hakkında", "tarafından", "aleyhine", "aleyhe", "ile", "ve", "veya",
        "davacı", "davalı", "sanık", "şüpheli", "müdafii", "dilekçe", "dilekçesi", "konu", "açıklamalar", "sonuç", "talep",
        "istem", "deliller", "hukuki", "sebepler", "nedenler", "tarih", "esas", "karar", "no", "sayın", "hakimliğine",
        "hâkimliğine", "ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım",
        "aralık", "pazartesi", "salı", "çarşamba", "perşembe", "cuma", "cumartesi", "pazar", "idare", "idaresi", "hazine",
        "hazinesi", "sigorta", "sigortası", "kurum", "genel", "müdürlük", "türk", "milli", "devlet", "il", "ilçe", "köyü",
        "tl", "usd", "eur", "kdv", "sgk", "uyap", "kvkk", "hmk", "tmk", "tbk", "tck", "cmk", "iik", "ttk", "madde", "maddesi",
        "kanun", "kanunu", "kanunun", "yönetmelik", "yönetmeliği", "ek", "ekler", "ekleri", "vekaletname", "dava", "davası",
        "değeri", "harç", "tebliğ", "tebligat", "adresi", "adres", "tutanak", "tutanağı", "rapor", "raporu", "beyan",
        "dilekçemizin", "arz", "olunur", "saygılarımla", "saygılarımızla", "kimlik", "numarası", "nüfus", "müdürlüğünce",
        "polis", "jandarma", "karakolu", "komutanlığı", "merkez", "şube", "şubesi", "holding", "ticaret", "sanayi",
        "limited", "anonim", "kooperatifi", "derneği", "vakfı", "odası", "barosu", "baro", "birliği", "işbu", "yukarıda",
        "aşağıda", "ancak", "ayrıca", "bu", "şu", "o", "bir", "her", "tüm", "ilgili", "gereği", "gereğinin", "üzere",
        "dosya", "dosyası", "soruşturma", "kovuşturma", "iddianame", "ihtarname", "ihtar", "noterlik", "ödeme", "emri",
        "itirazın", "iptali", "tazminat", "alacak", "boşanma", "nafaka", "velayet", "tespit", "tespiti", "men'i", "müdahale",
        "bey", "hanım", "beyefendi", "hanımefendi", "efendi",
    )


    private fun load(name: String): Set<String> {
        val stream = NameLists::class.java.getResourceAsStream(name)
            ?: error("Sözlük bulunamadı: $name")
        return stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.filterNot { it.startsWith("#") }
                .flatMap { it.split(Regex("\\s+")) }
                .map { Turkish.lower(it.trim()) }
                .filter { it.isNotEmpty() }
                .toHashSet()
        }
    }
}

/**
 * Kişi adı dedektörü. Kurallar:
 *  1. Rol kelimesinden sonra gelen ad dizisi ("Davacı: Ahmet YILMAZ", "Av. Zerrin Kaya", "Sayın Kaya").
 *  2. Sözlükteki bir adla başlayan/içeren en az iki kelimelik dizi ("Mehmet Ali Öztürk").
 *  3. Soyadı sözlüğündeki kelimeden önce gelen büyük harfli kelime ("Gülizar Yılmaz").
 *  4. "... Bey/Hanım", "... oğlu/kızı" kalıpları.
 *  5. Yayılma: bulunan isimlerin her kelimesi metnin geri kalanında tek başına da maskelenir ("YILMAZ'ın").
 */
class NameDetector(
    private val firstNames: Set<String> = NameLists.firstNames,
    private val surnames: Set<String> = NameLists.surnames,
) : Detector {
    private data class Tok(val start: Int, val end: Int, val text: String) {
        val key: String = Turkish.lower(text)
    }

    private val roleBefore = Regex(
        "(?iu)(?:^|[^\\p{L}])(?:" + NameLists.roleWords.sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) } +
            ")\\s*(?:\\(?\\d+\\)?\\s*[-.)]?\\s*)?[:\\-–]?\\s*(?:(?:av|dr|prof|doç|sn|sayın)\\.?\\s*)?$",
    )
    private val institutionAfter = Regex(
        "(?iu)^\\s+(?:bakanlığı|bakanlığına|valiliği|valiliğine|kaymakamlığı|kaymakamlığına|belediyesi|belediye\\s+başkanlığı|" +
            "il\\s+müdürlüğü|genel\\s+müdürlüğü|müdürlüğü|müdürlüğüne|başkanlığı|başkanlığına|kurumu|kurumuna|idaresi|üniversitesi|rektörlüğü)(?![\\p{L}])",
    )
    private val honorificAfter = Regex("^\\s+(?:Bey|Hanım|Beyefendi|Hanımefendi|BEY|HANIM)(?![\\p{L}])")
    private val kinshipAfter = Regex("^\\s+(?:oğlu|kızı|OĞLU|KIZI)(?![\\p{L}])")
    /** Ardından kimlik/telefon bilgisi gelen ad: "Saniye Ocaklı (Tel: ...)", "Zeliha KARAKOÇ (T.C. Kimlik No: ...)". */
    /** "Ekin adında", "Defne isimli": ardından ad bildiren kelime gelir. */
    private val namedAfter = Regex("^\\s+(?:adında|adlı|isimli|ismindeki|adındaki|adlı)(?![\\p{L}])")
    private val idAfter = Regex("^\\s*[(,]\\s*(?:T\\.?\\s?C\\.?|TCKN|Kimlik|Tel|GSM|Cep|Telefon|Doğum|D\\.\\s?T)", RegexOption.IGNORE_CASE)

    override fun detect(text: String): List<Detection> {
        val tokens = NAME_WORD_RE.findAll(text).map { Tok(it.range.first, it.range.last + 1, it.value) }.toList()
        val runs = buildRuns(text, tokens)
        val found = mutableListOf<Detection>()

        for (run in runs) {
            if (run.isEmpty()) continue
            // Kural 1: rol kelimesi.
            val lineStart = text.lastIndexOf('\n', run[0].start - 1) + 1
            val before = text.substring(maxOf(lineStart, run[0].start - 40), run[0].start)
            if (roleBefore.containsMatchIn(before)) {
                // "murisi İzmir'e götürdü": rol kelimesinden sonra gelen il adı kişi adı değildir.
                // İl adı soyad olabilir ("Ahmet Bolu"), bu yüzden yalnızca dizinin başındaysa atlanır.
                val named = run.dropWhile { it.key in NameLists.provinces }
                // "DAVALI : Sağlık Bakanlığı", "Ankara Valiliği": ardından kamu kurumu gelen kelime kişi adı değildir.
                if (institutionAfter.containsMatchIn(text.substring(run.last().end, minOf(text.length, run.last().end + 24)))) continue
                if (named.isNotEmpty()) found += span(text, named.take(4), "isim-rol")
                continue
            }
            // Kural 4: Bey/Hanım, oğlu/kızı.
            val after = text.substring(run.last().end, minOf(text.length, run.last().end + 16))
            if (honorificAfter.containsMatchIn(after) || kinshipAfter.containsMatchIn(after)) {
                found += span(text, run.takeLast(3), "isim-hitap")
                continue
            }
            if (namedAfter.containsMatchIn(after)) {
                found += span(text, run.takeLast(3), "isim-adinda")
                continue
            }
            // Kural 4b: ardından kimlik no / telefon gelen 2-4 kelimelik büyük harfli dizi.
            if (run.size in 2..4 && idAfter.containsMatchIn(after)) {
                found += span(text, run, "isim-kimlik")
                continue
            }
            // Kural 2 ve 3: sözlük.
            if (run.size >= 2) {
                val hit = run.indexOfFirst { it.key in firstNames }
                val sHit = run.indexOfFirst { it.key in surnames }
                when {
                    hit >= 0 -> {
                        val from = maxOf(0, hit - 1)
                        found += span(text, run.subList(from, minOf(run.size, from + 4)), "isim-sozluk")
                    }
                    sHit >= 1 -> found += span(text, run.subList(maxOf(0, sHit - 2), sHit + 1), "isim-soyad")
                    sHit == 0 -> found += span(text, run.subList(0, minOf(run.size, 2)), "isim-soyad")
                }
            }
        }

        // Kural 5: yayılma.
        val nameKeys = found.flatMap { d -> NAME_WORD_RE.findAll(d.text).map { Turkish.lower(it.value) } }
            .filter { it.length >= 3 && it !in NameLists.stopWords && it !in NameLists.roleWords }
            .toSet()
        if (nameKeys.isNotEmpty()) {
            for (t in tokens) {
                if (t.key in nameKeys && found.none { it.start <= t.start && t.end <= it.end }) {
                    found += Detection(t.start, t.end, EntityType.KISI, t.text, "isim-yayilma", Priority.KISI)
                }
            }
        }
        return found
    }

    private fun span(text: String, toks: List<Tok>, name: String): Detection {
        val s = toks.first().start
        val e = toks.last().end
        return Detection(s, e, EntityType.KISI, text.substring(s, e), name, Priority.KISI)
    }

    /** Aralarında yalnızca boşluk (en fazla bir satır sonu) olan ardışık ad kelimelerini gruplar; durak kelimelerde böler. */
    private fun buildRuns(text: String, tokens: List<Tok>): List<List<Tok>> {
        val runs = mutableListOf<MutableList<Tok>>()
        var cur = mutableListOf<Tok>()
        var prevEnd = -1
        for (t in tokens) {
            val stop = t.key in NameLists.stopWords || t.key in NameLists.roleWords ||
                // "Mah." gibi kısaltmaların ardından nokta gelir; nokta+harf kısaltma işaretidir.
                (t.end < text.length && text[t.end] == '.' && Turkish.lower(t.text + ".") in NameLists.stopWords)
            val gap = if (prevEnd >= 0) text.substring(prevEnd, t.start) else ""
            // PDF'te ad satır sonunda bölünebilir ("... Saniye\nOcaklı (Tel: ..."): tek satır sonu da kabul edilir.
            val contiguous = prevEnd >= 0 && gap.isNotEmpty() && gap.all { it == ' ' || it == '\t' || it == '\n' || it == '\r' } &&
                (gap.length <= 3 || ('\n' in gap && gap.length <= 6)) && gap.count { it == '\n' } <= 1
            if (!contiguous || stop) {
                if (cur.isNotEmpty()) runs += cur
                cur = mutableListOf()
            }
            if (!stop) cur += t
            prevEnd = t.end
        }
        if (cur.isNotEmpty()) runs += cur
        return runs
    }
}
