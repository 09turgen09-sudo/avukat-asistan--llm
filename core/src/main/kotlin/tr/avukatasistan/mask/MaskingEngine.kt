package tr.avukatasistan.mask

/** Maskeleme ayarları. Varsayılanlar "sızıntı olmasın" ilkesine göre geniş tutulmuştur. */
data class MaskingConfig(
    /** Şirket unvanlarını da maskele (avukatlık sır saklama yükümlülüğü için önerilir). */
    val maskCompanies: Boolean = true,
    /** 9+ haneli tüm sayıları maskele (hesap, abone, poliçe, MERSİS no ...). */
    val maskLongNumbers: Boolean = true,
    /**
     * Yargıtay/Danıştay/AYM emsal künyelerindeki esas/karar numaralarını açık bırak (yayımlanmış kararlar).
     * Kendi dosyanın numarası her durumda maskelenir. Bkz. [CaseNumberDetector].
     */
    val keepPrecedentCitations: Boolean = true,
    /** Kullanıcının dosya için elle girdiği isimler/değerler (ör. müvekkil adı). */
    val knownEntities: Map<String, EntityType> = emptyMap(),
    /** Ek dedektörler (ör. büroya özel numara biçimleri). */
    val extraDetectors: List<Detector> = emptyList(),
)

/** Maskeleme sonucu. [vault] yer tutucu → gerçek değer eşlemesini tutar ve yalnızca cihazda kalmalıdır. */
class MaskResult(
    val maskedText: String,
    val detections: List<Detection>,
    val vault: MaskingVault,
) {
    fun countsByType(): Map<EntityType, Int> = detections.groupingBy { it.type }.eachCount()
}

/**
 * Kural öncelikli maskeleme motoru. Tamamen cihazda, ağ erişimi olmadan çalışır.
 *
 * Çakışma kuralı: bir karakteri herhangi bir dedektör bulduysa o karakter maskelenir (birleşim).
 * Öncelikli bulgu kazanır; düşük öncelikli bulgunun kalan parçaları kendi türüyle ayrıca maskelenir.
 */
class MaskingEngine(private val config: MaskingConfig = MaskingConfig()) {

    private val detectors: List<Detector> = buildList {
        if (config.knownEntities.isNotEmpty()) add(KnownEntityDetector(config.knownEntities))
        add(EmailDetector())
        add(SocialHandleDetector())
        add(IbanDetector())
        add(CreditCardDetector())
        add(TcknDetector())
        add(VknDetector())
        add(CaseNumberDetector(config.keepPrecedentCitations))
        add(BirthDateDetector())
        add(PhoneDetector())
        add(AddressDetector())
        add(LabeledFieldDetector())
        add(PlateDetector())
        if (config.maskCompanies) add(CompanyDetector())
        add(NameDetector())
        if (config.maskLongNumbers) add(LongNumberDetector())
        add(AlnumIdDetector())
        addAll(config.extraDetectors)
    }

    /** Metindeki tüm kişisel verileri bulur; çakışmaları çözülmüş, sıralı liste döner. */
    fun detect(text: String): List<Detection> {
        val masked = placeholderRanges(text)
        val all = detectors.flatMap { it.detect(text) }
            .filter { it.end > it.start }
            .flatMap { d -> subtract(d, masked, text) } // var olan yer tutucuları tekrar maskeleme
        return mergeAdjacentNames(resolve(all, text), text)
    }

    /**
     * Aralarında yalnızca boşluk olan ardışık kişi adı parçalarını tek ad yapar:
     * "Zeliha" + "KARAKOÇ" → "Zeliha KARAKOÇ" (iki ayrı etiket modeli iki ayrı kişi sanmaya iter).
     */
    private fun mergeAdjacentNames(dets: List<Detection>, text: String): List<Detection> {
        val out = mutableListOf<Detection>()
        for (d in dets) {
            val prev = out.lastOrNull()
            if (prev != null && prev.type == EntityType.KISI && d.type == EntityType.KISI &&
                d.start > prev.end && text.substring(prev.end, d.start).let { g -> g.length <= 2 && g.all { it == ' ' || it == '\t' } }
            ) {
                out[out.lastIndex] = prev.copy(end = d.end, text = text.substring(prev.start, d.end), detector = prev.detector + "+" + d.detector)
            } else {
                out += d
            }
        }
        return out
    }

    /**
     * Metni maskeler. Aynı [vault] birden fazla belge/parça için kullanılırsa
     * aynı kişi her yerde aynı yer tutucuyu alır (ör. her yerde `[KISI_1]`).
     */
    fun mask(text: String, vault: MaskingVault = MaskingVault()): MaskResult {
        val dets = detect(text)
        val alias = surnameAliases(dets, vault)
        val sb = StringBuilder(text.length)
        var pos = 0
        for (d in dets) {
            sb.append(text, pos, d.start)
            val full = if (d.type == EntityType.KISI) alias[Turkish.key(d.text)] else null
            sb.append(vault.placeholderFor(d.type, full ?: d.text))
            pos = d.end
        }
        sb.append(text, pos, text.length)
        return MaskResult(sb.toString(), dets, vault)
    }

    /**
     * Tek kelimelik ad/soyad (ör. "TOPRAKLI'nın") aynı belgede ya da kasada geçen TEK bir tam adın parçasıysa
     * o kişinin yer tutucusunu alır. Böylece model "[KISI_1]" ile "[KISI_4]"ü iki ayrı kişi sanmaz.
     * Aynı soyadlı birden fazla kişi varsa belirsizdir; ayrı yer tutucu verilir.
     */
    private fun surnameAliases(dets: List<Detection>, vault: MaskingVault): Map<String, String> {
        val fullNames = LinkedHashSet<String>()
        dets.filter { it.type == EntityType.KISI }.map { it.text.trim() }.filter { it.contains(' ') }.forEach { fullNames += it }
        vault.entries().filterKeys { it.startsWith("[KISI_") }.values.filter { it.trim().contains(' ') }.forEach { fullNames += it.trim() }
        val byToken = HashMap<String, MutableSet<String>>()
        for (n in fullNames) {
            if (KnownEntityDetector.looksLikeCompany(n)) continue
            val owner = Turkish.key(n)
            for (t in n.split(Regex("[\\s.]+")).filter { it.length >= 3 }) {
                byToken.getOrPut(Turkish.key(t)) { HashSet() }.add(owner)
            }
        }
        val canonical = fullNames.associateBy { Turkish.key(it) }
        return byToken.filterValues { it.size == 1 }.mapValues { canonical.getValue(it.value.first()) }
    }

    private fun resolve(cands: List<Detection>, text: String): List<Detection> {
        val accepted = mutableListOf<Detection>()
        val ordered = cands.sortedWith(compareByDescending<Detection> { it.priority }.thenByDescending { it.length }.thenBy { it.start })
        for (c in ordered) {
            accepted += subtract(c, accepted.map { it.start until it.end }, text)
        }
        return accepted.sortedBy { it.start }
    }

    /** [d] aralığından [taken] aralıklarını çıkarır; anlamlı kalan parçaları aynı türle döndürür. */
    private fun subtract(d: Detection, taken: List<IntRange>, text: String): List<Detection> {
        var pieces = listOf(d.start to d.end)
        for (t in taken) {
            val ts = t.first
            val te = t.last + 1
            pieces = pieces.flatMap { (s, e) ->
                if (te <= s || ts >= e) listOf(s to e)
                else listOfNotNull(if (ts > s) s to ts else null, if (te < e) te to e else null)
            }
        }
        if (pieces.size == 1 && pieces[0] == (d.start to d.end)) return listOf(d)
        return pieces.mapNotNull { (s0, e0) ->
            var s = s0
            var e = e0
            while (s < e && !text[s].isLetterOrDigit()) s++
            while (e > s && !text[e - 1].isLetterOrDigit()) e--
            if (e - s < 2) null else d.copy(start = s, end = e, text = text.substring(s, e))
        }
    }

    private fun placeholderRanges(text: String): List<IntRange> =
        MaskingVault.PLACEHOLDER.findAll(text).map { it.range }.toList()
}
