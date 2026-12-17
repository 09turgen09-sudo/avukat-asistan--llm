package tr.avukatasistan.handoff

import tr.avukatasistan.mask.MaskingVault

/** Kanun atfı: "2577 m.45" gibi. [kanunNo] bilinmiyorsa kısaltma ([ad]) yazılır. */
data class MevzuatAtfi(val kanunNo: String?, val ad: String, val madde: String) {
    override fun toString() = (if (kanunNo != null) "$kanunNo s. $ad" else ad) + " m.$madde"
}

/** Etiketli tarih: "tebliğ 14.10.2026". */
data class EtiketliTarih(val etiket: String, val tarih: String)

/** Kurallarla (modelsiz) çıkarılan dosya bilgileri. Hepsi MASKELİ metinden çıkarılır. */
data class DosyaBilgisi(
    val belgeTuru: String?,
    val yargiKolu: YargiKolu?,
    val mahkemeler: List<String>,
    val dosyaEtiketleri: List<String>,
    val tarihler: List<EtiketliTarih>,
    val mevzuat: List<MevzuatAtfi>,
    val emsaller: List<String>,
    val tutarlar: List<String>,
    /** Tutar ve hemen önündeki kalem adı: "kıdem tazminatı: 41.250,00 TL" (büyük model kalemleri karıştırmasın diye). */
    val tutarKalemleri: List<String> = emptyList(),
)

/**
 * Belge türü, mahkeme, tarih, kanun atfı ve emsal künyelerini düzenli ifadelerle çıkarır.
 * Küçük model bunları sık karıştırdığı için bu bilgiler modele bırakılmaz.
 * Girdi maskeli metindir; çıktı da yalnızca maskeli metinde görünen parçalardan oluşur.
 */
object KuralCikarim {

    fun cikar(maskedText: String): DosyaBilgisi {
        val t = maskedText
        val mahkemeler = mahkemeler(t)
        return DosyaBilgisi(
            belgeTuru = belgeTuru(t),
            yargiKolu = yargiKolu(t, mahkemeler),
            mahkemeler = mahkemeler,
            dosyaEtiketleri = MaskingVault.PLACEHOLDER.findAll(t.take(1500)).map { it.value }.filter { it.startsWith("[DOSYA_NO_") }.distinct().take(2).toList(),
            tarihler = tarihler(t),
            mevzuat = mevzuat(t),
            emsaller = emsaller(t),
            tutarlar = tutarlar(t),
            tutarKalemleri = tutarKalemleri(t),
        )
    }

    // ---------- Belge türü ----------

    /** Sıra önemli: daha özel olan önce. Yalnızca belgenin başına (~1500 karakter) bakılır. */
    private val turler = listOf(
        "istinaf\\s+(?:başvuru(?:su)?na\\s+)?cevap" to "İstinafa cevap dilekçesi",
        "temyiz(?:e|\\s+dilekçesine)\\s+cevap" to "Temyize cevap dilekçesi",
        "istinaf\\s+(?:başvuru\\s+)?dilekçesi|istinaf\\s+yoluna\\s+başvur|istinaf\\s+başvurusu(?:dur|nda)|istinaf\\s+eden" to "İstinaf dilekçesi",
        "temyiz\\s+(?:istem(?:li)?\\s+)?dilekçesi|temyiz\\s+yoluna\\s+başvur|temyiz\\s+başvurusu(?:dur|nda)|temyiz\\s+eden" to "Temyiz dilekçesi",
        "cevaba\\s+cevap|replik" to "Cevaba cevap (replik) dilekçesi",
        "ikinci\\s+cevap|düplik" to "İkinci cevap (düplik) dilekçesi",
        "savunmaya\\s+cevap" to "Savunmaya cevap dilekçesi",
        "cevap\\s+dilekçe(?:si|mizdir)|cevaplarımızdır" to "Cevap dilekçesi",
        "savunma\\s+dilekçesi|savunmamızdır" to "Savunma dilekçesi",
        "esas\\s+hakkında\\s+(?:görüş|mütalaa)" to "Esas hakkında mütalaa",
        "^\\s*iddianame" to "İddianame",
        "kovuşturmaya\\s+yer\\s+olmadığına" to "Kovuşturmaya yer olmadığına dair karar",
        "bilirkişi\\s+(?:kurulu\\s+)?rapor" to "Bilirkişi raporu",
        "gerekçeli\\s+karar|^\\s*hüküm\\s*:|gereği\\s+düşünüldü" to "Mahkeme kararı",
        "^\\s*ihtarname|^\\s*ihtar\\s+eden" to "İhtarname",
        "suç\\s+duyurusu|şik[aâ]yet\\s+dilekçesi|şik[aâ]yetçiyim|başsavcılığına[\\s\\S]{0,300}?(?:müşteki|şik[aâ]yetçi)" to "Suç duyurusu / şikâyet dilekçesi",
        "ödeme\\s+emri" to "Ödeme emri",
        "^\\s*(?:bilgi\\s+notu|mütalaa)" to "Bilgi notu / mütalaa",
    ).map { Regex("(?imu)(?:${it.first})") to it.second }

    private val muhatapMahkeme = Regex("(?imu)(?:mahkemesi|hakimliği|dairesi)(?:\\s+sayın)?\\s+(?:hakimliğine|başkanlığına)|mahkemesine")
    private val davaciDavali = Regex("(?imu)^\\s*davacı(?:lar)?\\s*:[\\s\\S]*^\\s*davalı(?:lar)?\\s*:")

    fun belgeTuru(t: String): String? {
        val head = t.take(1500)
        turler.firstOrNull { it.first.containsMatchIn(head) }?.let { return it.second }
        if (muhatapMahkeme.containsMatchIn(head) && davaciDavali.containsMatchIn(head)) {
            return if (Regex("(?iu)idare\\s+mahkemesi|vergi\\s+mahkemesi").containsMatchIn(head)) "İdari dava dilekçesi" else "Dava dilekçesi"
        }
        if (Regex("(?iu)^\\s*[İI].*sözleşme", RegexOption.MULTILINE).containsMatchIn(head.take(200))) return "Sözleşme"
        return null
    }

    // ---------- Mahkeme ----------

    private val mahkemeTurleri =
        "Asliye\\s+Hukuk|Asliye\\s+Ticaret|Asliye\\s+Ceza|Ağır\\s+Ceza|Sulh\\s+Hukuk|Sulh\\s+Ceza(?:\\s+Hakimliği)?|İş|Aile|Tüketici|" +
            "İcra\\s+Hukuk|İcra\\s+Ceza|İcra|Kadastro|İdare|Vergi|Fikri\\s+ve\\s+Sınai\\s+Haklar\\s+(?:Hukuk|Ceza)|Çocuk|Trafik|" +
            "Bölge\\s+İdare|Bölge\\s+Adliye"
    /**
     * Android'in düzenli ifade motoru (ICU) büyük/küçük harf duyarsız eşleşmede "İ" ile "i"yi eşlemez; JVM eşler.
     * Telefonda "İŞ MAHKEMESİ" bu yüzden bulunamadı. Eşleşme, İ→I ve ı→i katlanmış metinde yapılır (uzunluk aynı kalır),
     * sonuç özgün metinden alınır.
     */
    internal fun katla(s: String) = s.replace('İ', 'I').replace('ı', 'i')

    private val mahkemeRe = Regex(katla(
        "(?iu)((?-i:(?:[A-ZÇĞİÖŞÜ][a-zçğıöşü]+|[A-ZÇĞİÖŞÜ]{2,})\\s+){0,2}(?:\\d{1,2}\\s*\\.\\s*)?(?:$mahkemeTurleri)\\s+(?:Mahkemesi|Hakimliği|Müdürlüğü)(?:\\s+\\d{1,2}\\s*\\.\\s*(?:İdari\\s+Dava|Vergi\\s+Dava|Hukuk|Ceza)\\s+Dairesi)?)",
    ))
    private val yuksekRe = Regex(katla(
        "(?iu)((?:Yargıtay|Danıştay)\\s+\\d{1,2}\\s*\\.\\s*(?:Hukuk|Ceza)?\\s*Dairesi|(?:Yargıtay|Danıştay)\\s+(?:Hukuk|Ceza|İdari\\s+Dava|Vergi\\s+Dava)\\s+(?:Genel\\s+Kurulu|Daireleri\\s+Kurulu)|Anayasa\\s+Mahkemesi|[A-ZÇĞİÖŞÜ][a-zçğıöşü]+\\s+Cumhuriyet\\s+Başsavcılığı)",
    ))

    fun mahkemeler(t: String): List<String> {
        val head = t.take(3000)
        // Yüksek mahkeme adı yalnızca başlıkta aranır; metin içindekiler çoğunlukla emsal atfıdır.
        val found = (mahkemeRe.findAll(katla(head)) + yuksekRe.findAll(katla(t.take(400)))).sortedBy { it.range.first }
            .map { normalize(t.substring(it.groups[1]!!.range)) }
            .filterNot { it.contains('[') }
        val liste = found.distinctBy { it.lowercase() }.take(3).toList()
        return liste.ifEmpty { listOfNotNull(baslikMahkemesi(t)) }
    }

    private val baslikIpucu = Regex(katla("(?iu)(mahkemes|hakimliğ|hâkimliğ|başsavcılığ|icra\\s+(?:hukuk\\s+)?müdürlüğ|dairesi\\s+başkanlığ)"))

    /**
     * Düzenli ifade tutmazsa (satır kırılımı, alışılmadık yazım) dilekçenin ilk satırlarındaki hitap satırı alınır:
     * "İSTANBUL ANADOLU 21. İŞ MAHKEMESİ HAKİMLİĞİ'NE" → "İstanbul Anadolu 21. İş Mahkemesi Hakimliği".
     */
    internal fun baslikMahkemesi(t: String): String? {
        val satir = t.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(6)
            .firstOrNull { it.length in 8..140 && baslikIpucu.containsMatchIn(katla(it)) } ?: return null
        val temiz = katla(satir).let { k ->
            // "… MAHKEMESİ SAYIN HAKİMLİĞİNE" → "… MAHKEMESİ"; yalnız "… HAKİMLİĞİ'NE" ise ek atılır.
            val kes = Regex("(?i)mahkemesi\\s+(sayin\\s+)?(hakiml|başkanl|baskanl)").find(k)?.let { it.range.first + "mahkemesi".length }
            if (kes != null) satir.substring(0, kes) else satir.replace(Regex("(?iu)\\s*['’]?\\s*(NE|NA|YE|YA)\\s*$"), "")
        }.replace(Regex("(?i)^sayın\\s+"), "").trimEnd(' ', ',', ':')
        return temiz.split(Regex("\\s+")).joinToString(" ") { w ->
            if (w.length > 1 && w == w.uppercase(TR) && w.any { it.isLetter() } && !w.startsWith("[")) trCap(w) else w
        }
    }

    private fun normalize(s: String) = s.replace(Regex("\\s+"), " ").trim()
        .split(' ').joinToString(" ") { w -> if (w.length > 1 && w == w.uppercase() && w.any { it.isLetter() }) trCap(w) else w }

    private val TR = java.util.Locale.forLanguageTag("tr")

    private fun trCap(w: String): String {
        val lower = w.replace('I', 'ı').replace('İ', 'i').lowercase(java.util.Locale.ROOT)
        return lower.replaceFirstChar { if (it == 'i') 'İ' else it.uppercaseChar() }
    }

    // ---------- Yargı kolu ----------

    private val idariIpucu = Regex("(?iu)(?<![\\p{L}])(?:idare\\s+mahkemesi|vergi\\s+mahkemesi|danıştay|bölge\\s+idare|iyuk|2577\\s+sayılı|yürütmenin\\s+durdurulması|davalı\\s+idare|idari\\s+işlem)")
    private val cezaIpucu = Regex("(?iu)(?<![\\p{L}])(?:ceza\\s+mahkemesi|sulh\\s+ceza|cumhuriyet\\s+başsavcılığı|iddianame|sanık|şüpheli|cmk|tck|5237\\s+sayılı|5271\\s+sayılı|suç\\s+duyurusu|müşteki)(?![\\p{L}])")

    fun yargiKolu(t: String, mahkemeler: List<String>): YargiKolu? {
        val m = mahkemeler.joinToString(" ").lowercase(TR)
        if (Regex("idare|vergi|danıştay").containsMatchIn(m)) return YargiKolu.IDARI
        if (Regex("ceza|başsavcılı").containsMatchIn(m)) return YargiKolu.CEZA
        if (m.isNotBlank() && !m.contains("anayasa")) return YargiKolu.HUKUK
        val i = idariIpucu.findAll(t).count()
        val c = cezaIpucu.findAll(t).count()
        return when {
            i == 0 && c == 0 -> null
            i >= c -> YargiKolu.IDARI
            else -> YargiKolu.CEZA
        }
    }

    // ---------- Tarihler ----------

    private val tarihRe = Regex("(?<![\\d])(\\d{1,2}[./]\\d{1,2}[./](?:19|20)\\d{2})(?![\\d])")
    private val tarihEtiketleri = listOf(
        "tebliğ" to Regex("(?iu)tebli[ğg]"),
        "karar" to Regex("(?iu)karar\\s+tarihi|tarihli\\s+(?:ve\\s+.{0,30})?karar|hüküm\\s+tarihi"),
        "dava" to Regex("(?iu)dava\\s+tarihi|dava\\s+açıl"),
        "duruşma" to Regex("(?iu)duruşma"),
        "işlem" to Regex("(?iu)işlem\\s+tarihi|tarihli\\s+.{0,30}(?:işlem|onay|ret)"),
        "suç" to Regex("(?iu)suç\\s+tarihi|olay\\s+tarihi"),
        "başvuru" to Regex("(?iu)başvuru\\s+tarihi|başvuru(?:da|su)\\s+bulun"),
    )

    fun tarihler(t: String): List<EtiketliTarih> {
        val out = LinkedHashMap<String, EtiketliTarih>()
        for (m in tarihRe.findAll(t)) {
            val tarih = m.groupValues[1].replace('/', '.')
            val before = t.substring((m.range.first - 50).coerceAtLeast(0), m.range.first)
            val after = t.substring(m.range.last + 1, (m.range.last + 40).coerceAtMost(t.length))
            val ctx = before.substringAfterLast('\n') + " " + after.substringBefore('\n')
            val etiket = tarihEtiketleri.firstOrNull { it.second.containsMatchIn(ctx) }?.first ?: continue
            out.putIfAbsent("$etiket $tarih", EtiketliTarih(etiket, tarih))
        }
        return out.values.take(10)
    }

    // ---------- Mevzuat ----------

    /** Sık kullanılan kısaltmalar → kanun numarası. */
    val KISALTMALAR: Map<String, Pair<String, String>> = linkedMapOf(
        "İYUK" to ("2577" to "İYUK"), "HMK" to ("6100" to "HMK"), "TBK" to ("6098" to "TBK"),
        "TMK" to ("4721" to "TMK"), "TCK" to ("5237" to "TCK"), "CMK" to ("5271" to "CMK"),
        "İİK" to ("2004" to "İİK"), "TTK" to ("6102" to "TTK"), "DMK" to ("657" to "DMK"),
        "İşK" to ("4857" to "İş K."), "İş K" to ("4857" to "İş K."), "KVKK" to ("6698" to "KVKK"),
        "AY" to ("2709" to "Anayasa"), "Anayasa" to ("2709" to "Anayasa"), "KİK" to ("4734" to "KİK"),
        "TKHK" to ("6502" to "TKHK"), "HUAK" to ("6325" to "HUAK"), "İMK" to ("7036" to "İş Mah. K."),
        "SGK" to ("5510" to "5510 s. K."), "VUK" to ("213" to "VUK"),
        "AATUHK" to ("6183" to "AATUHK"), "KMK" to ("634" to "KMK"), "BK" to ("818" to "eski BK"),
    )

    private val kisaltmaAlt = KISALTMALAR.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it).replace("\\ ", "\\s*") }
    private val madde = "(\\d{1,4}(?:\\s*/\\s*\\d{1,2})?(?:\\s*-\\s*[a-zçğıöşü])?)"
    // "HMK m. 107", "HMK'nın 107. maddesi", "İYUK 7/1"
    private val kisaltmaRe = Regex(
        "(?u)(?<![\\p{L}])($kisaltmaAlt)(?:'?(?:n[ıiuü]n|[ıiuü]n|n[ae]|[ae]))?\\s*(?:m(?:adde)?\\s*\\.?\\s*|(?=\\d))$madde(?![.,]\\d)(?:\\s*\\.?\\s*(?:madde|md))?",
    )
    // "2577 sayılı İdari Yargılama Usulü Kanunu'nun 7. maddesi"
    private val sayiliRe = Regex(
        "(?iu)(?<![\\d])(\\d{3,4})\\s+sayılı\\s+((?:(?!\\d{3,4}\\s+sayılı)[^.;\\n]){0,90}?)(?:kanun|kanunu|kanun'un|kanunun|kanunu'nun|khk|kararname(?:si)?)(?:'?[nıiuü]{0,3}n)?\\s*(?:\\(?\\s*[^)]{0,20}\\)\\s*)?(?:m\\.\\s*$madde|$madde\\s*\\.?\\s*(?:inci|nci|ncı|üncü|ncü|ıncı|uncu)?\\s*madde)",
    )

    fun mevzuat(t: String): List<MevzuatAtfi> {
        val out = LinkedHashMap<String, MevzuatAtfi>()
        for (m in sayiliRe.findAll(t)) {
            val no = m.groupValues[1]
            val md = (m.groupValues[3].ifEmpty { m.groupValues[4] }).clean()
            val ad = KISALTMALAR.values.firstOrNull { it.first == no }?.second ?: "Kanun"
            out.putIfAbsent("$no/$md", MevzuatAtfi(no, ad, md))
        }
        for (m in kisaltmaRe.findAll(t)) {
            val key = KISALTMALAR.keys.first { Regex("(?u)^${Regex.escape(it).replace("\\ ", "\\s*")}$").matches(m.groupValues[1]) }
            val (no, ad) = KISALTMALAR.getValue(key)
            val md = m.groupValues[2].clean()
            out.putIfAbsent("$no/$md", MevzuatAtfi(no, ad, md))
        }
        return out.values.take(15)
    }

    private fun String.clean() = replace(Regex("\\s+"), "")

    // ---------- Emsal künyeleri ----------

    private val emsalRe = Regex(
        "(?iu)((?:Yargıtay|Danıştay|Y\\.?|D\\.?)?\\s*(?:\\d{1,2}\\s*\\.\\s*(?:HD|CD|Hukuk\\s+Dairesi|Ceza\\s+Dairesi|Daire(?:si)?|D\\.)|HGK|CGK|İBK|İBBGK|İDDK|VDDK)[^\\n]{0,80}?(?:E\\.?\\s*|Esas\\s*(?:No)?\\s*:?\\s*)?((?:19|20)\\d{2}\\s*/\\s*\\d{1,7})\\s*(?:E\\.|Esas)?[^\\n]{0,25}?(?:K\\.?\\s*|Karar\\s*(?:No)?\\s*:?\\s*)?((?:19|20)\\d{2}\\s*/\\s*\\d{1,7})\\s*(?:K\\.?|Karar)?)",
    )

    fun emsaller(t: String): List<String> =
        emsalRe.findAll(t).map { normalize(it.groupValues[1]).trim(' ', ',', '(', ')') }
            .filterNot { it.contains('[') }.distinct().take(8).toList()

    // ---------- Tutarlar ----------

    private val tutarRe = Regex("(?iu)(?<![\\d.,])(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+(?:,\\d{1,2})?)\\s*(TL|₺|Türk\\s+Lirası|USD|EUR|€|\\$)(?![\\p{L}])")

    /** Her tutarı aynı satırda önünde yazan kalem adıyla verir; kalem adı bulunamazsa tutar atlanır. */
    fun tutarKalemleri(t: String): List<String> = t.lines().flatMap { satir ->
        var bas = 0
        tutarRe.findAll(satir).toList().mapNotNull { m ->
            val once = satir.substring(bas, m.range.first).also { bas = m.range.last + 1 }
                .split(Regex(";|(?<!\\d)\\.(?!\\d)|\\.\\s|:|\\)\\s*,|,\\s"))
                .last()
                .let { if (it.length > 70) it.takeLast(70).substringAfter(' ') else it }
                .trim(' ', '-', '•', '*', ',', ':', '(', '\t')
            val etiket = once.replace('\t', ' ').replace(Regex(" {2,}"), " · ")
                .let { e -> if (e.count { it == '(' } > e.count { it == ')' }) e.substringBeforeLast('(').trim() + " (talep)" else e }
                .removePrefix("olup ").removePrefix("ve ").trim()
            if (etiket.count { it.isLetter() } < 3) null
            else "$etiket: ${m.groupValues[1]} ${if (m.groupValues[2].startsWith("T") || m.groupValues[2] == "₺") "TL" else m.groupValues[2]}"
        }.toList()
    }.distinct().take(15).let(::toplamlariIsaretle)

    private fun sayi(satir: String): Long? = Regex("([\\d.]+(?:,\\d{1,2})?) \\S+$").find(satir)?.groupValues?.get(1)
        ?.replace(".", "")?.replace(',', '.')?.toBigDecimalOrNull()?.movePointRight(2)?.toLong()

    /**
     * Başka kalemlerin toplamına eşit olan tutar "TOPLAM" diye işaretlenir (telefon testi: dava değeri 38.420 TL,
     * cümle ortasından alınan etiketle ayrı bir kalem sanıldı).
     */
    private fun toplamlariIsaretle(liste: List<String>): List<String> {
        val degerler = liste.map(::sayi)
        if (degerler.size < 3 || degerler.size > 15) return liste
        return liste.mapIndexed { i, satir ->
            val x = degerler[i] ?: return@mapIndexed satir
            val digerleri = degerler.withIndex().filter { it.index != i && it.value != null && it.value != x }.map { it.value!! }.distinct()
            if (altKumeToplami(digerleri, x)) "TOPLAM (diğer kalemlerin toplamı) — $satir" else satir
        }
    }

    private fun altKumeToplami(d: List<Long>, hedef: Long): Boolean {
        if (d.size > 14) return false
        for (mask in 1 until (1 shl d.size)) {
            if (Integer.bitCount(mask) < 2) continue
            var t = 0L
            for (j in d.indices) if (mask and (1 shl j) != 0) t += d[j]
            if (t == hedef) return true
        }
        return false
    }

    fun tutarlar(t: String): List<String> =
        tutarRe.findAll(t).map { "${it.groupValues[1]} ${if (it.groupValues[2].startsWith("T") || it.groupValues[2] == "₺") "TL" else it.groupValues[2]}" }
            .distinct().take(8).toList()
}
