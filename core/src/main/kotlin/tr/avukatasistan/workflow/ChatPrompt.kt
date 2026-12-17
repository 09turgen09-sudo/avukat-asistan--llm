package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.net.IctihatKaynagi

/**
 * Telefondaki modelle sohbet istemi. Bütün girdiler MASKELİDİR (soru da oturum kasasıyla maskelenir).
 * Bağlam 4.096 token: kaynaklar, belge, geçmiş ve soru karakter bütçeleriyle kısaltılır.
 *
 * Kalite testinde (2026-12) görülen hatalara karşı:
 *  - Örnek etiket ("[KISI_1]" gibi) yazılınca küçük model cevaba sahte etiket ekliyordu: örnek verilmez,
 *    etiket kuralı yalnızca metinde gerçekten etiket varsa yazılır.
 *  - Çok parçalı sorularda bir parça atlanıyordu: soru parçalara bölünüp numaralanır.
 *  - Kaynak verilince künye yazılmıyor ya da hüküm yanlış karara bağlanıyordu: kaynaklar [K1], [K2] diye
 *    numaralanır ve cevap SONUÇ / DAYANAK / KARAR biçimine bağlanır.
 */
object ChatPrompt {
    const val BELGE_BUTCESI = 6000
    const val GECMIS_BUTCESI = 2400
    const val MESAJ_BUTCESI = 700
    /** Kaynaklar (karar + madde) için toplam bütçe. Kaynak varken belge ve geçmiş kısalır. */
    const val KAYNAK_BUTCESI = 5400
    /** Uygulama notu ve kanun maddesi kısa ve yoğun: kesilmesin diye önce bunlara yer ayrılır, kalan kararlara bölünür. */
    const val NOT_BUTCESI = 1400
    const val MADDE_BUTCESI = 1100
    const val KAYNAKLI_BELGE_BUTCESI = 800
    const val KAYNAKLI_GECMIS_BUTCESI = 600

    fun build(
        maskedContext: String,
        docName: String?,
        history: List<Pair<Boolean, String>>,
        maskedQuestion: String,
        kaynaklar: List<IctihatKaynagi> = emptyList(),
    ): String {
        val kaynakli = kaynaklar.isNotEmpty()
        val belgeButcesi = if (kaynakli) KAYNAKLI_BELGE_BUTCESI else BELGE_BUTCESI
        val gecmisButcesi = if (kaynakli) KAYNAKLI_GECMIS_BUTCESI else GECMIS_BUTCESI
        val past = recent(history, gecmisButcesi)
        val sorular = SoruBolucu.bol(cut(maskedQuestion, MESAJ_BUTCESI * 2))
        val etiketVar = MaskingVault.PLACEHOLDER.containsMatchIn(maskedContext + maskedQuestion + past.joinToString { it.second })

        val sb = StringBuilder()
        sb.append("Sen deneyimli bir Türk avukatının yardımcısısın. Avukatın sorusuna Türkçe, kısa ve doğru cevap ver. Giriş cümlesi yazma.\n")
        if (etiketVar) {
            sb.append("Metinde köşeli parantez içinde büyük harfle yazılmış etiketler gizlenmiş kişisel verilerdir; metinde geçenleri aynen kullan, metinde olmayan etiket yazma, gerçek adı tahmin etme.\n")
        } else {
            sb.append("Cevapta köşeli parantezli etiket kullanma.\n")
        }
        if (kaynakli) {
            sb.append("Yalnızca aşağıdaki KAYNAKLAR'a dayanarak cevap ver. KAYNAKLAR'da geçmeyen kanun maddesi, karar numarası ya da tarih yazma. ")
            sb.append("Bir hükmü hangi kaynak söylüyorsa onu göster; genel ilke anlatan kaynağı somut hükmün dayanağı yapma. ")
            sb.append("Süre, oran ve tutar gibi sayıları kanun metninden al; karar metni farklı bir sayı söylüyorsa kanundakini yaz ve farkı belirt. Kaynaklar bir soruyu cevaplamıyorsa \"kaynaklarda yok\" de.\n")
            if (kaynaklar.any { it.tur == IctihatKaynagi.Tur.NOT }) {
                sb.append("UYGULAMA NOTU doğrulanmış temel kuralları, süreleri ve şartları özetler: cevabını önce ona dayandır, kararları ve kanun metnini onu desteklemek için kullan. ")
                sb.append("Nottaki ilgili süre, şart, dava şartı (arabuluculuk, idareye ya da sigortaya başvuru) ve içtihadı birleştirme kararını cevapta mutlaka söyle. ")
                sb.append("Notta \"Kısa cevap\" varsa Sonuç onunla aynı yönde olmalı; bir karar farklı bir olayda farklı sonuca varmışsa nota uy.\n")
            }
            sb.append("Bir kararın konusu sorudan farklıysa (başka bir kanun, başka bir uyuşmazlık) o kararı kullanma.\n\n")
            sb.append("KAYNAKLAR:\n")
            val notlar = kaynaklar.filter { it.tur == IctihatKaynagi.Tur.NOT }
            val maddeler = kaynaklar.filter { it.tur == IctihatKaynagi.Tur.MEVZUAT }
            val kararlar = kaynaklar.filter { it.tur == IctihatKaynagi.Tur.KARAR }
            val sabit = notlar.sumOf { minOf(it.metin.length, NOT_BUTCESI) } + maddeler.sumOf { minOf(it.metin.length, MADDE_BUTCESI) }
            val kararPayi = if (kararlar.isEmpty()) 0 else ((KAYNAK_BUTCESI - sabit) / kararlar.size).coerceAtLeast(700)
            var kalan = KAYNAK_BUTCESI
            kaynaklar.forEachIndexed { i, k ->
                if (kalan <= 200) return@forEachIndexed
                val pay = when (k.tur) { IctihatKaynagi.Tur.NOT -> NOT_BUTCESI; IctihatKaynagi.Tur.MEVZUAT -> MADDE_BUTCESI; IctihatKaynagi.Tur.KARAR -> kararPayi }
                val metin = cut(k.metin, minOf(pay, kalan))
                val etiket = when (k.tur) { IctihatKaynagi.Tur.MEVZUAT -> " (kanun metni): "; IctihatKaynagi.Tur.NOT -> " (UYGULAMA NOTU): "; IctihatKaynagi.Tur.KARAR -> " (karar): " }
                sb.append("KAYNAK ").append(i + 1).append(etiket).append(k.kunye).append("\n").append(metin).append("\n\n")
                kalan -= metin.length
            }
        } else {
            sb.append("Emin olmadığın kanun maddesi, karar numarası ya da tarih yazma; bilmiyorsan \"emin değilim\" de.\n")
        }
        if (maskedContext.isNotBlank()) {
            sb.append("Sorular aşağıdaki belgeyle ilgili olabilir. Belgede olmayan olguyu belgede varmış gibi yazma.\n\n")
            sb.append("BELGE").append(docName?.let { " ($it)" } ?: "").append(":\n<<<\n")
            sb.append(cut(maskedContext, belgeButcesi)).append("\n>>>\n")
        }
        if (past.isNotEmpty()) {
            sb.append("\nÖNCEKİ KONUŞMA:\n")
            past.forEach { (user, text) -> sb.append(if (user) "Avukat: " else "Yardımcı: ").append(cut(text, MESAJ_BUTCESI)).append('\n') }
        }
        if (kaynakli) {
            sb.append("\nNASIL CEVAPLAYACAKSIN: İki bölüm yaz.\n")
            sb.append("Sonuç: her istenen şey için hükmü ayrı cümleyle söyle (alır/alamaz, açılabilir/açılamaz ve nedeni). Tek kelimelik genel bir evet/hayır ile başlama. Soru birden çok şey soruyorsa (ör. iki ayrı tazminat, hak ve süre) hiçbirini atlama.\n")
            sb.append("Şartlar ve süreler: kaynaklardaki dava açma süresi, zamanaşımı, ön başvuru ya da arabuluculuk şartı, ispat yükü gibi bilinmesi gerekenleri madde madde yaz; kaynaklarda yoksa bu bölümü yazma.\n")
            sb.append("Dayanak listesi yazma; uygulama onu kendisi ekler. Her hükmün arkasına parantez içinde dayanağını (KAYNAKLAR'daki başlığı aynen) yaz. ")
            sb.append("Sorunun konusu dışındaki hükümleri (ör. maddenin ilgisiz fıkraları) yazma. Bir cümleyi iki bölümde tekrarlama; en fazla 10 cümle.\n")
        }
        if (sorular.size > 1) sb.append("\nAvukatın ${sorular.size} sorusu var; her birini kendi numarasıyla cevapla.\n")
        sb.append("\nAvukat: ")
        if (sorular.size > 1) sorular.forEachIndexed { i, s -> sb.append('\n').append(i + 1).append(") ").append(s) }
        else sb.append(cut(maskedQuestion, MESAJ_BUTCESI * 2))
        sb.append("\nYardımcı:")
        return sb.toString()
    }

    /** Sondan başlayarak bütçeye sığan son mesajlar (en fazla 6), sıralı. */
    private fun recent(history: List<Pair<Boolean, String>>, butce: Int): List<Pair<Boolean, String>> {
        val out = ArrayDeque<Pair<Boolean, String>>()
        var used = 0
        for (m in history.asReversed()) {
            val len = minOf(m.second.length, MESAJ_BUTCESI)
            if (out.size >= 6 || used + len > butce) break
            out.addFirst(m); used += len
        }
        return out.toList()
    }

    /**
     * Kararlar önce, kanun metinleri sonra gelir. Telefon testinde kanun önce verilince model kararın asıl hükmünü
     * (ör. kullanım bedeli mahsup edilmez) atlıyordu; sayıları kanundan alma kuralı süre hatasını zaten önlüyor.
     * Cevap denetimi de aynı sırayı kullanmalı ("KAYNAK 2" künyeye çevrilirken).
     */
    fun sirala(kaynaklar: List<IctihatKaynagi>) = kaynaklar.sortedBy {
        when (it.tur) { IctihatKaynagi.Tur.NOT -> 0; IctihatKaynagi.Tur.KARAR -> 1; IctihatKaynagi.Tur.MEVZUAT -> 2 }
    }

    private fun cut(s: String, max: Int) = if (s.length <= max) s.trim() else s.take(max).trimEnd() + " …"
}

/** Avukatın tek mesajda sorduğu birden çok soruyu ayırır ("…alabilir mi? Dayanağı nedir?"). */
object SoruBolucu {
    /**
     * Yalnızca soru işaretiyle biten parçalar ayrı soru sayılır. Soru işaretsiz kuyruk ("Dayanak maddeyi de yaz.")
     * ayrı soru değil, son soruya eklenir; telefondaki ilk denemede ayrı numara verilince model onu atlıyordu.
     */
    fun bol(q: String): List<String> {
        val metin = q.trim()
        val sorular = Regex("[^?]+\\?").findAll(metin).map { it.value.trim() }.filter { it.length > 3 }.toMutableList()
        if (sorular.size < 2) return listOf(metin)
        val kuyruk = metin.substringAfterLast('?').trim()
        if (kuyruk.isNotEmpty()) sorular[sorular.lastIndex] = sorular.last() + " " + kuyruk
        return sorular
    }
}
