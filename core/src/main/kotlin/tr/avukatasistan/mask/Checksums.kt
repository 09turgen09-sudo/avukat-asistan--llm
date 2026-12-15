package tr.avukatasistan.mask

import java.math.BigInteger
import java.util.Locale

/** Türkçe'ye özgü metin yardımcıları ve numara doğrulama algoritmaları. */
object Turkish {
    val LOCALE: Locale = Locale.forLanguageTag("tr-TR")

    /** Türkçe kurallarıyla küçük harf (I→ı, İ→i). */
    fun lower(s: String): String = s.lowercase(LOCALE)

    /** Karşılaştırma anahtarı: küçük harf, boşluklar tek, uçlardaki noktalama atılmış. */
    fun key(s: String): String =
        lower(s).replace(Regex("\\s+"), " ").trim().trim('.', ',', ';', ':', '-', '(', ')', '"', '\'')

    fun digits(s: String): String = s.filter { it in '0'..'9' }

    /** Kişi adı kelimesi: Büyük harfle başlayan ya da tamamı büyük harf (Türkçe harfler dahil). */
    const val UPPER = "A-ZÇĞİÖŞÜÂÎÛ"
    const val LOWER = "a-zçğıöşüâîû"
    const val NAME_WORD = "(?:[$UPPER][$LOWER]+|[$UPPER]{2,})"
}

object Checksums {
    /** T.C. kimlik no: 11 hane, ilk hane 0 değil, 10. ve 11. haneler kontrol hanesi. */
    fun isValidTckn(s: String): Boolean {
        if (s.length != 11 || !s.all { it in '0'..'9' } || s[0] == '0') return false
        val d = s.map { it - '0' }
        val odd = d[0] + d[2] + d[4] + d[6] + d[8]
        val even = d[1] + d[3] + d[5] + d[7]
        val c10 = ((odd * 7 - even) % 10 + 10) % 10
        if (c10 != d[9]) return false
        val c11 = d.take(10).sum() % 10
        return c11 == d[10]
    }

    /** Vergi kimlik no (10 hane) kontrol hanesi algoritması. */
    fun isValidVkn(s: String): Boolean {
        if (s.length != 10 || !s.all { it in '0'..'9' }) return false
        val d = s.map { it - '0' }
        var sum = 0
        for (i in 0 until 9) {
            val tmp = (d[i] + 9 - i) % 10
            var v = (tmp * (1 shl (9 - i))) % 9
            if (tmp != 0 && v == 0) v = 9
            sum += v
        }
        val check = (10 - sum % 10) % 10
        return check == d[9]
    }

    /** IBAN mod-97 kontrolü (ISO 13616). Boşluklar yok sayılır. */
    fun isValidIban(raw: String): Boolean {
        val s = raw.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
        if (s.length < 15 || s.length > 34) return false
        if (!s.all { it in 'A'..'Z' || it in '0'..'9' }) return false
        val rearranged = s.substring(4) + s.substring(0, 4)
        val numeric = buildString {
            for (c in rearranged) if (c.isDigit()) append(c) else append(c - 'A' + 10)
        }
        return BigInteger(numeric).mod(BigInteger.valueOf(97)) == BigInteger.ONE
    }

    /** Kart numaraları için Luhn kontrolü. */
    fun isValidLuhn(digits: String): Boolean {
        if (digits.length < 13 || digits.length > 19) return false
        var sum = 0
        var dbl = false
        for (i in digits.indices.reversed()) {
            var n = digits[i] - '0'
            if (dbl) { n *= 2; if (n > 9) n -= 9 }
            sum += n
            dbl = !dbl
        }
        return sum % 10 == 0
    }
}
