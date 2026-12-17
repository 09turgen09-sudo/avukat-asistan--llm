package tr.avukatasistan.mask

/**
 * Maske açılırken kesme işaretli eki gerçek değere uydurur. Model yalnızca "[KISI_1]" görür, eki tahminle
 * yazar; telefon testinde "Gökhan KUYTU'in", "Cengiz Bozdoğan'nın" çıktı. Bu nesne:
 *  - ünlüyle biten kelimeden sonra kaynaştırma harfi ekler (in → nin, ı → yı, a → ya), ünsüzle bitenden sonra atar,
 *  - d/t benzeşmesini uygular (Ahmet'de → Ahmet'te),
 *  - büyük ve küçük ünlü uyumunu kelimenin son ünlüsüne göre kurar.
 * Kısaltma (A.Ş., THY), sayı ya da ünlüsüz kelimede ek olduğu gibi bırakılır: okunuşu kuralla bilinemez.
 */
object EkUyumu {
    private const val UNLU = "aeıioöuü"
    private const val KALIN = "aıou"
    private const val YUVARLAK = "oöuü"
    private const val SERT = "fstkçşhp"

    fun uyumla(kok: String, ek: String): String {
        val kelime = kok.trimEnd().substringAfterLast(' ').substringAfterLast('/')
        if (kelime.isEmpty() || !kelime.last().isLetter() || kelime.contains('.')) return ek
        val harfler = sadelestir(Turkish.lower(kelime.filter { it.isLetter() }))
        if (kelime.length <= 3 && kelime == kelime.uppercase(Turkish.LOCALE)) return ek // THY, PTT: harf harf okunur
        val sonUnlu = harfler.lastOrNull { it in UNLU } ?: return ek
        if (ek.any { !it.isLetter() }) return ek
        val buyuk = ek.length > 1 && ek == ek.uppercase(Turkish.LOCALE)
        var s = Turkish.lower(ek)
        val unluyleBiter = harfler.last() in UNLU

        if (unluyleBiter && s.first() in UNLU) {
            s = if (Regex("^[ıiuü]n(ki|de|da|den|dan)?$").matches(s)) "n$s" else "y$s"
        } else if (unluyleBiter && Regex("^l[ae]$").matches(s)) {
            s = "y$s" // vasıta eki: KUYTU'yla
        } else if (!unluyleBiter) {
            when {
                Regex("^n[ıiuü]n").containsMatchIn(s) -> s = s.drop(1)
                s.length >= 2 && s[0] == 'y' && (s[1] in UNLU || Regex("^yl[ae]$").matches(s)) -> s = s.drop(1)
            }
        }
        if (s.length >= 2 && (s[0] == 'd' || s[0] == 't') && s[1] in UNLU) {
            s = (if (!unluyleBiter && harfler.last() in SERT) 't' else 'd') + s.drop(1)
        }

        val sb = StringBuilder()
        var onceki = sonUnlu
        for ((i, c) in s.withIndex()) {
            val sonKi = c == 'i' && i == s.lastIndex && i > 0 && s[i - 1] == 'k' // "-ki" uyuma girmez
            val yeni = when {
                sonKi -> c
                c == 'a' || c == 'e' -> if (onceki in KALIN) 'a' else 'e'
                c == 'ı' || c == 'i' || c == 'u' || c == 'ü' -> when {
                    onceki in KALIN && onceki in YUVARLAK -> 'u'
                    onceki in KALIN -> 'ı'
                    onceki in YUVARLAK -> 'ü'
                    else -> 'i'
                }
                else -> c
            }
            if (yeni in UNLU) onceki = yeni
            sb.append(yeni)
        }
        val sonuc = sb.toString()
        return if (buyuk) sonuc.uppercase(Turkish.LOCALE) else sonuc
    }

    /** Ayrı yazılan "de/da" bağlacı: yalnız ünlü uyumu (sertleşmez). "Bozdoğan de" → "Bozdoğan da". */
    fun baglac(kok: String, soz: String): String {
        val kelime = kok.trimEnd().substringAfterLast(' ')
        if (kelime.isEmpty() || !kelime.last().isLetter() || kelime.contains('.')) return soz
        val son = sadelestir(Turkish.lower(kelime)).lastOrNull { it in UNLU } ?: return soz
        val yeni = if (son in KALIN) "da" else "de"
        return if (soz.firstOrNull()?.isUpperCase() == true) yeni.uppercase(Turkish.LOCALE) else yeni
    }

    private fun sadelestir(s: String) = s.replace('â', 'a').replace('î', 'i').replace('û', 'u')
}
