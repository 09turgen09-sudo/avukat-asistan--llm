package tr.avukatasistan.mask

import tr.avukatasistan.mask.Turkish.LOWER
import tr.avukatasistan.mask.Turkish.UPPER

/** Kural tabanlı (regex + kontrol hanesi) dedektörler. Öncelik değerleri [Priority] içinde. */
object Priority {
    const val KNOWN = 100
    const val EPOSTA = 90
    const val IBAN = 90
    const val KART = 86
    const val TCKN = 85
    const val VKN_CONTEXT = 82
    const val DOSYA_NO = 80
    const val DOGUM_TARIHI = 80
    const val TELEFON = 75
    const val ADRES = 70
    const val LABELED = 65
    const val PLAKA = 60
    const val VKN = 55
    const val SIRKET = 50
    const val KISI = 40
    const val TCKN_INVALID = 30
    const val NUMARA = 20
}

private fun Regex.detections(
    text: String,
    type: EntityType,
    name: String,
    priority: Int,
    group: Int = 0,
    accept: (MatchResult) -> Boolean = { true },
): List<Detection> = findAll(text).filter(accept).mapNotNull { m ->
    val g = m.groups[group] ?: return@mapNotNull null
    Detection(g.range.first, g.range.last + 1, type, g.value, name, priority)
}.toList()

/** Önünde/arkasında belirtilen pencere içinde anahtar kelime var mı? */
internal fun hasContext(text: String, start: Int, end: Int, keywords: Regex, before: Int = 40, after: Int = 0): Boolean {
    val s = (start - before).coerceAtLeast(0)
    val e = (end + after).coerceAtMost(text.length)
    return keywords.containsMatchIn(text.substring(s, start)) ||
        (after > 0 && keywords.containsMatchIn(text.substring(end, e)))
}

private const val NB = "(?<![\\d])"   // öncesinde rakam yok
private const val NA = "(?![\\d])"    // sonrasında rakam yok

class TcknDetector : Detector {
    private val contiguous = Regex("$NB([1-9]\\d{10})$NA")
    private val spaced = Regex("$NB([1-9]\\d{2}[ .]\\d{3}[ .]\\d{3}[ .]\\d{2})$NA")
    private val context = Regex("(?i)(t\\.?\\s?c\\.?|kimlik|tckn|t\\.c\\.k\\.n)")

    override fun detect(text: String): List<Detection> {
        val out = mutableListOf<Detection>()
        for (m in contiguous.findAll(text) + spaced.findAll(text)) {
            val d = Turkish.digits(m.value)
            val r = m.range
            when {
                Checksums.isValidTckn(d) ->
                    out += Detection(r.first, r.last + 1, EntityType.TCKN, m.value, "tckn", Priority.TCKN)
                hasContext(text, r.first, r.last + 1, context) ->
                    // Yazım hatalı kimlik no: kontrol hanesi tutmasa da bağlam varsa maskele.
                    out += Detection(r.first, r.last + 1, EntityType.TCKN, m.value, "tckn-baglam", Priority.TCKN)
                else ->
                    out += Detection(r.first, r.last + 1, EntityType.NUMARA, m.value, "tckn-gecersiz", Priority.TCKN_INVALID)
            }
        }
        return out
    }
}

class VknDetector : Detector {
    private val re = Regex("$NB(\\d{10})$NA")
    private val context = Regex("(?i)(vkn|vergi|v\\.?\\s?d\\.?|v\\.?\\s?no)")

    override fun detect(text: String): List<Detection> = re.findAll(text).mapNotNull { m ->
        val r = m.range
        val ctx = hasContext(text, r.first, r.last + 1, context)
        when {
            ctx -> Detection(r.first, r.last + 1, EntityType.VKN, m.value, "vkn-baglam", Priority.VKN_CONTEXT)
            Checksums.isValidVkn(m.value) -> Detection(r.first, r.last + 1, EntityType.VKN, m.value, "vkn", Priority.VKN)
            else -> null
        }
    }.toList()
}

class IbanDetector : Detector {
    // TR + 24 hane, 4'lü gruplar arasında boşluk olabilir.
    private val tr = Regex("(?i)(?<![\\p{L}\\d])TR\\s?\\d{2}(?:\\s?\\d{4}){5}\\s?\\d{2}$NA")
    private val foreign = Regex("(?<![\\p{L}\\d])[A-Z]{2}\\d{2}(?:\\s?[A-Z0-9]{4}){2,7}(?:\\s?[A-Z0-9]{1,4})?(?![\\p{L}\\d])")

    override fun detect(text: String): List<Detection> {
        // TR deseni kontrol hanesi tutmasa da maskelenir (yazım hatası olabilir; sızıntı olmasın).
        val out = tr.detections(text, EntityType.IBAN, "iban", Priority.IBAN).toMutableList()
        out += foreign.detections(text, EntityType.IBAN, "iban-yabanci", Priority.IBAN) { Checksums.isValidIban(it.value) }
        return out
    }
}

class CreditCardDetector : Detector {
    private val re = Regex("$NB(\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{1,7})$NA")
    override fun detect(text: String) =
        re.detections(text, EntityType.KREDI_KARTI, "kart", Priority.KART) { Checksums.isValidLuhn(Turkish.digits(it.value)) }
}

/** Sosyal medya kullanıcı adı: "@burak.cakir_06". E-postanın "@alan.com" kısmı (öncesinde harf var) eşleşmez. */
class SocialHandleDetector : Detector {
    private val re = Regex("(?<![\\p{L}\\d._%+-])@[\\p{L}\\d_](?:[\\p{L}\\d._]{1,28}[\\p{L}\\d_])?")
    override fun detect(text: String) = re.detections(text, EntityType.DIGER, "sosyal-medya", Priority.EPOSTA - 1)
}

class EmailDetector : Detector {
    private val re = Regex("(?i)[a-z0-9._%+\\-çğıöşü]+@[a-z0-9.\\-çğıöşü]+\\.[a-z]{2,}")
    override fun detect(text: String) = re.detections(text, EntityType.EPOSTA, "eposta", Priority.EPOSTA)
}

class PhoneDetector : Detector {
    // +90 / 0090 / 0 önekli ya da öneksiz; 5xx cep, 2xx-4xx sabit hat, 850. (0532) 123 45 67 vb.
    private val re = Regex(
        "(?<![\\d+])(?:(?:\\+|00)\\s?90[\\s.-]?|\\(?0[\\s.-]?)?\\(?(?:5\\d{2}|[2-4]\\d{2}|850)\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{2}[\\s.-]?\\d{2}$NA",
    )
    private val shortRe = Regex("(?<![\\d])444[\\s.-]?\\d{2}[\\s.-]?\\d{2}$NA")

    override fun detect(text: String): List<Detection> {
        // "(0543 902 11 76)": açılış parantezi eşleşip kapanışı eşleşmediyse parantez metinde kalsın.
        val out = re.detections(text, EntityType.TELEFON, "telefon", Priority.TELEFON).map { d ->
            if (d.text.startsWith("(") && !d.text.contains(')')) d.copy(start = d.start + 1, text = d.text.substring(1)) else d
        }.toMutableList()
        // 444'lü kurumsal hatlar kişisel veri değil; maskelemiyoruz.
        out.removeAll { d -> shortRe.matches(d.text.trim()) }
        return out
    }
}

class PlateDetector : Detector {
    // İl kodu (01-81) + 1-3 harf + 2-5 rakam. Q, W, X ve Türkçe harfler plakada kullanılmaz.
    private val re = Regex("(?<![\\p{L}\\d])(0[1-9]|[1-7]\\d|8[01])\\s?([A-PR-VYZ]{1,3})\\s?(\\d{2,5})(?![\\p{L}\\d])")
    private val notPlate = setOf("TL", "TRY", "USD", "EUR", "KDV", "HD", "CD", "TCK", "TBK", "TMK", "HMK", "CMK", "AY", "YIL")

    override fun detect(text: String) = re.detections(text, EntityType.PLAKA, "plaka", Priority.PLAKA) { m ->
        val letters = m.groupValues[2]
        val digits = m.groupValues[3].length
        letters !in notPlate && when (letters.length) {
            1 -> digits in 4..5
            2 -> digits in 3..4
            else -> digits in 2..3
        }
    }
}

/**
 * UYAP dosya numaraları: 2024/1234 Esas, E. 2023/55, Karar No: 2024/12, Soruşturma No ...
 *
 * [keepPrecedents] açıkken yüksek mahkeme emsal künyeleri ("Yargıtay 9. HD, E.2021/123 K.2022/45",
 * "Danıştay 12. Daire ... 2020/77 E.") maskelenmez: yayımlanmış kararlardır ve Claude'un emsali
 * Kendi Yargı'da bulabilmesi için gerekir. Kendi dosyanızı gösteren bağlam (başlık satırı "ESAS NO :",
 * "Dairenizin", "dosyanız", "sayın ... başkanlığına") varsa numara yine maskelenir.
 */
class CaseNumberDetector(private val keepPrecedents: Boolean = true) : Detector {
    private val num = "((?:19|20)\\d{2}\\s*/\\s*\\d{1,7})"
    private val keywords =
        "esas|karar|soruşturma|sor\\.|dosya|talimat|tal\\.|d\\.\\s?iş|değişik\\s+iş|müzekkere|hazırlık|haz\\.|icra|tereke|ihtiyati\\s+tedbir|iht\\.\\s?hac\\.|takip"
    private val prefix = Regex(
        "(?iu)(?:(?<![\\p{L}])(?:$keywords)(?:\\s+(?:no|numarası|sayısı|sayılı))?|(?<![\\p{L}])[ek])\\s*[.:]?\\s*(?:no\\s*[.:]?\\s*)?$num",
    )
    private val suffix = Regex("(?iu)$NB$num\\s*(?:(?:$keywords)(?![\\p{L}])|[ek]\\.|[ek](?![\\p{L}]))")

    override fun detect(text: String): List<Detection> {
        val all = prefix.detections(text, EntityType.DOSYA_NO, "dosya-no", Priority.DOSYA_NO, group = 1) +
            suffix.detections(text, EntityType.DOSYA_NO, "dosya-no", Priority.DOSYA_NO, group = 1)
        return if (keepPrecedents) all.filterNot { isPrecedent(text, it.start, it.end) } else all
    }

    companion object {
        /** Yüksek mahkeme adı ya da daire kısaltması (numaradan önceki ~120 karakterde). */
        private val highCourt = Regex(
            "(?iu)(?<![\\p{L}])(?:yargıtay|danıştay|anayasa\\s+mahkemesi|aym|uyuşmazlık\\s+mahkemesi|" +
                "\\d{1,2}\\s*\\.\\s*(?:hd|cd|hukuk\\s+dairesi|ceza\\s+dairesi|daire(?:si)?|d\\.)|hgk|cgk|ibk|ibbgk|ibgk|iddk|vddk)(?![\\p{L}])",
        )

        /** Kendi dosyasına işaret eden bağlam: bu varsa numara emsal sayılmaz. */
        private val ownFile = Regex(
            "(?iu)(?:dairenizin|dairenize|dosyanız|dosyamız|mahkemenizin|başkanlığına|başkanlığı'na|müvekkil|" +
                "bozma\\s+ilam|yukarıda\\s+(?:esas|numarası)|bu\\s+dosya|işbu\\s+dosya)",
        )

        private val regional = Regex("(?iu)(?:bölge|(?<![\\p{L}])(?:bam|bim|bidda|istinaf))(?![\\p{L}])")

        /** Satır başı etiket ("ESAS NO : 2025/1") kendi dosyanın başlığıdır. */
        private val headerLabel = Regex("(?iu)^\\s*(?:esas|karar|dosya|soruşturma)\\s*(?:no|numarası|sayısı)?\\s*[.:]")

        internal fun isPrecedent(text: String, start: Int, end: Int): Boolean {
            val lineStart = text.lastIndexOf('\n', start - 1) + 1
            if (headerLabel.containsMatchIn(text.substring(lineStart, start + 1).let { it.substring(0, minOf(it.length, 40)) }) &&
                !highCourt.containsMatchIn(text.substring(lineStart, start))
            ) return false
            val from = (start - 120).coerceAtLeast(0)
            // Pencereyi önceki cümle sonunda kes: başka cümledeki "Yargıtay" bu numarayı emsal yapmaz.
            val window = text.substring(from, start).let { w ->
                val cut = Regex("(?<![\\d])[.;!?]\\s+[A-ZÇĞİÖŞÜ]").findAll(w).lastOrNull()?.range?.first?.plus(1) ?: 0
                w.substring(cut)
            }
            val tail = text.substring(end, (end + 60).coerceAtMost(text.length))
            if (ownFile.containsMatchIn(window) || ownFile.containsMatchIn(tail.substringBefore('.'))) return false
            // Bölge adliye/idare mahkemesi daireleri çoğunlukla kendi dosyanın istinaf aşamasıdır.
            if (regional.containsMatchIn(window)) return false
            return highCourt.containsMatchIn(window)
        }
    }
}

class BirthDateDetector : Detector {
    private val date = "(\\d{1,2}[./-]\\d{1,2}[./-](?:19|20)\\d{2}|(?:19|20)\\d{2}[./-]\\d{1,2}[./-]\\d{1,2})"
    private val before = Regex("(?iu)(?:doğum\\s+tarihi|doğ\\.\\s*tar\\.|d\\.\\s?t\\.?|doğumlu)\\s*[:.]?\\s*$date")
    private val after = Regex("(?iu)$date\\s*(?:doğumlu|d\\.\\s?lu|doğ\\.)")
    private val bornYear = Regex("(?iu)((?:19|20)\\d{2})\\s+doğumlu")

    override fun detect(text: String) =
        before.detections(text, EntityType.DOGUM_TARIHI, "dogum", Priority.DOGUM_TARIHI, 1) +
            after.detections(text, EntityType.DOGUM_TARIHI, "dogum", Priority.DOGUM_TARIHI, 1) +
            bornYear.detections(text, EntityType.DOGUM_TARIHI, "dogum", Priority.DOGUM_TARIHI, 1)
}

/**
 * Harf ve rakam karışık uzun kimlikler: şasi no (VIN), seri no, abonelik kodu ("NM0KXXTTGKMB42719").
 * En az 10 karakter, en az 3 rakam ve 2 büyük harf; tamamı büyük harf/rakam.
 */
class AlnumIdDetector : Detector {
    private val re = Regex("(?<![\\p{L}\\d])[A-Z0-9]{10,24}(?![\\p{L}\\d])")
    override fun detect(text: String) = re.detections(text, EntityType.NUMARA, "harf-rakam-no", Priority.NUMARA) { m ->
        m.value.count { it.isDigit() } >= 3 && m.value.count { it.isLetter() } >= 2
    }
}

/** 9 haneden uzun her sayı dizisi (hesap no, abone no, MERSİS, poliçe no ...). En düşük öncelik. */
class LongNumberDetector : Detector {
    private val re = Regex("$NB\\d{9,}$NA")
    override fun detect(text: String) = re.detections(text, EntityType.NUMARA, "uzun-sayi", Priority.NUMARA)
}

/**
 * "Etiket: değer" biçimindeki alanlar (Baba Adı: ..., Seri No: ..., Abone No: ...).
 * Değer satır sonuna, virgüle ya da noktalı virgüle kadar alınır.
 */
class LabeledFieldDetector : Detector {
    private val labels: List<Pair<String, EntityType>> = listOf(
        "baba\\s+adı" to EntityType.KISI,
        "ana\\s+adı" to EntityType.KISI,
        "anne\\s+adı" to EntityType.KISI,
        "ad[ıi]?\\s*[-/]?\\s*soyad[ıi]?" to EntityType.KISI,
        "ad\\s+soyad" to EntityType.KISI,
        "doğum\\s+yeri" to EntityType.DIGER,
        "nüfusa\\s+kayıtlı\\s+olduğu\\s+yer" to EntityType.DIGER,
        "nüfusa\\s+kayıtlı" to EntityType.DIGER,
        "(?:kimlik\\s+)?seri\\s+no" to EntityType.NUMARA,
        "pasaport\\s+no" to EntityType.NUMARA,
        "ehliyet\\s+no" to EntityType.NUMARA,
        "sürücü\\s+belgesi\\s+no" to EntityType.NUMARA,
        "sgk\\s+(?:sicil\\s+)?no" to EntityType.NUMARA,
        "sicil\\s+no" to EntityType.NUMARA,
        "hesap\\s+no" to EntityType.NUMARA,
        "müşteri\\s+no" to EntityType.NUMARA,
        "abone\\s+no" to EntityType.NUMARA,
        "poliçe\\s+no" to EntityType.NUMARA,
        "mersis\\s+no" to EntityType.NUMARA,
        "ticaret\\s+sicil\\s+no" to EntityType.NUMARA,
        "baro\\s+sicil\\s+no" to EntityType.NUMARA,
        "şasi\\s+no" to EntityType.NUMARA,
        "motor\\s+no" to EntityType.NUMARA,
        "ada\\s*/\\s*parsel" to EntityType.DIGER,
        "tapu\\s+kaydı" to EntityType.DIGER,
    )
    private val res = labels.map { (label, type) ->
        // Numara alanlarında değer kısa tutulur ("Abone No: 4100288371) birikmiş borçlar ..." cümlesi yutulmasın).
        val value = when (type) {
            EntityType.NUMARA -> "([\\p{L}\\d][\\p{L}\\d./-]*(?:[ ]?[\\d][\\d./-]*){0,4})"
            EntityType.KISI -> "((?-i:(?:[${UPPER}][\\p{L}'-]*[ \\t]*){1,4}))"
            else -> "([^\\n,;()]{1,60})"
        }
        Regex("(?iu)(?<![\\p{L}])$label\\s*[:：]\\s*$value") to type
    }

    override fun detect(text: String): List<Detection> = res.flatMap { (re, type) ->
        re.findAll(text).mapNotNull { m ->
            val g = m.groups[1] ?: return@mapNotNull null
            val raw = g.value
            val trimmedEnd = raw.trimEnd()
            val lead = raw.length - raw.trimStart().length
            if (trimmedEnd.isBlank()) return@mapNotNull null
            val start = g.range.first + lead
            Detection(start, g.range.first + trimmedEnd.length, type, text.substring(start, g.range.first + trimmedEnd.length), "etiketli-alan", Priority.LABELED)
        }.toList()
    }
}

/** Ticari unvanlar: "... A.Ş.", "... Ltd. Şti.", "... Limited Şirketi" vb. */
class CompanyDetector : Detector {
    private val word = "[${UPPER}0-9][\\p{L}0-9&'.-]*"
    private val suffix =
        "(?:A\\.\\s?Ş\\.?|Anonim\\s+Şirketi|ANONİM\\s+ŞİRKETİ|Ltd\\.?\\s?Şti\\.?|LTD\\.?\\s?ŞTİ\\.?|Limited\\s+Şirketi|LİMİTED\\s+ŞİRKETİ|Kollektif\\s+Şirketi|Komandit\\s+Şirketi|Kooperatifi|KOOPERATİFİ)"
    // "Marmara Lojistik ve Depolama A.Ş.", "Doğuş Tekstil San. ve Tic. A.Ş.": araya giren "ve"/"&" unvanın parçasıdır.
    private val re = Regex("((?:$word[ \\t]+(?:(?:ve|VE|&)[ \\t]+)?){1,8})$suffix")
    private val numbering = Regex("^\\d+[-.)]?$")

    override fun detect(text: String): List<Detection> = re.findAll(text).mapNotNull { m ->
        // Baştaki rol kelimelerini (Davalı, Müvekkil ...) unvandan çıkar.
        var start = m.range.first
        val tokens = Regex("\\S+").findAll(m.groupValues[1]).toList()
        for (t in tokens) {
            if (Turkish.key(t.value) in NameLists.roleWords || Turkish.key(t.value) in NameLists.stopWords || numbering.matches(t.value)) {
                start = m.range.first + t.range.last + 1
                while (start < text.length && text[start].isWhitespace()) start++
            } else break
        }
        val end = m.range.last + 1
        if (end - start < 4) null
        else Detection(start, end, EntityType.SIRKET, text.substring(start, end), "sirket", Priority.SIRKET)
    }.toList()
}

/** Kullanıcının elle eklediği isimler/değerler (ör. dosyadaki müvekkil adı). Büyük/küçük harf duyarsız. */
class KnownEntityDetector(private val entries: Map<String, EntityType>) : Detector {
    // Kişi adlarında her parça ayrıca aranır: "Fadimana Yücetepe" girilince tek başına "Yücetepe'ye" de maskelenir.
    private val expanded: Map<String, EntityType> = LinkedHashMap<String, EntityType>().also { m ->
        entries.filterKeys { it.isNotBlank() }.forEach { (value, type) ->
            m[value] = type
            if (type == EntityType.KISI && !looksLikeCompany(value)) personTokens(value).forEach { t -> m.putIfAbsent(t, type) }
        }
    }

    private val patterns = expanded.map { (value, type) ->
        val parts = value.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
        Regex("(?iu)(?<![\\p{L}\\d])$parts(?![\\p{L}\\d])") to type
    }

    override fun detect(text: String): List<Detection> = patterns.flatMap { (re, type) ->
        re.detections(text, type, "bilinen", Priority.KNOWN)
    }

    companion object {
        private val TITLES = setOf("av", "avukat", "dr", "prof", "doç", "sayın", "bay", "bayan", "hanım", "bey")

        // Şirket unvanının parçaları ("Yapı", "İnşaat") sıradan kelimelerdir; tek başına maskelenmez.
        fun looksLikeCompany(name: String) = Regex("(?iu)\\b(a\\.?ş\\.?|ltd|şti|limited|anonim|holding|kooperatif|vakf|derneği)").containsMatchIn(name)

        /** Bir kişi adının tek başına aranacak parçaları (3+ harf, unvan değil). */
        fun personTokens(name: String): List<String> {
            val toks = name.trim().split(Regex("[\\s.]+")).filter { it.isNotBlank() }
            if (toks.size < 2) return emptyList()
            return toks.filter { it.length >= 3 && Turkish.lower(it) !in TITLES && it.all { c -> c.isLetter() || c == '-' } }
        }
    }
}

internal val NAME_WORD_RE = Regex(Turkish.NAME_WORD)
internal const val LETTERS = "$UPPER$LOWER"
