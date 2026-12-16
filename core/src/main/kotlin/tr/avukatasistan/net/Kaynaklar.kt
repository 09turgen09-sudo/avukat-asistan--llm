package tr.avukatasistan.net

/**
 * Sohbette Gemma'ya verilen dayanak: Kendi Yargı'dan getirilmiş bir karar ya da kanun maddesi.
 * [kunye] cevapta aynen kullanılması istenen tanıtıcıdır ("Yargıtay 3. Hukuk Dairesi, E. 2026/186, K. 2026/3938, T. 18.06.2026").
 */
data class IctihatKaynagi(val kunye: String, val metin: String, val tur: Tur) {
    enum class Tur { KARAR, MEVZUAT }
}

/** Kendi Yargı araç çıktılarını (JSON metni) modele verilecek düz metne çevirir. */
object KaynakMetni {
    /** karar_getir çıktısı: "content" alanı ya da "pasajlar"ın metinleri; JSON değilse metnin kendisi. */
    fun karar(raw: String): String {
        val root = runCatching { Json.parse(raw) as? Map<*, *> }.getOrNull() ?: return temizle(raw)
        val content = root["content"]?.toString().orEmpty()
        if (content.isNotBlank()) return temizle(content)
        val pasajlar = (root["pasajlar"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("metin")?.toString() }
        return temizle(pasajlar.joinToString("\n…\n"))
    }

    /** mevzuat_madde_getir çıktısı: maddenin yürürlükteki metni. */
    fun madde(raw: String): String {
        val root = runCatching { Json.parse(raw) as? Map<*, *> }.getOrNull() ?: return temizle(raw)
        return temizle(root["content"]?.toString().orEmpty())
    }

    private val KALIP = listOf(
        "371. maddesinde yer alan sebeplerden", "usul ve kanuna uygun", "bozulmasını gerektirecek nitelikte görülmemiştir",
        "Temyizen incelenen karar", "Bölge adliye mahkemelerinin nihai kararlarının bozulması",
    )

    /** Gerekçe yalnızca kısa ya da onama kalıbından ibaret mi (Yargıtay onamalarında sık)? */
    fun kalipGerekce(g: String): Boolean = g.length < 700 || (g.length < 1600 && KALIP.any { g.contains(it, ignoreCase = true) })

    /** Kalıp cümleleri atar; uyuşmazlığı tanımlayan cümle gibi özgün kısımlar kalır. */
    fun kalipsiz(g: String): String = g.replace(Regex("^B\\. Değerlendirme ve Gerekçe\\s*"), "").split(Regex("(?<=[.:])\\s+")).filterNot { c -> KALIP.any { c.contains(it, ignoreCase = true) } }
        .filter { it.length > 3 }.joinToString(" ").trim()

    /** Kararın künyesi: "Yargıtay 3. Hukuk Dairesi, E. 2026/186, K. 2026/3938, T. 18.06.2026". */
    fun kunye(k: KararOzet): String {
        val mahkeme = k.tur.removeSuffix(" Kararı").removeSuffix(" kararı").trim()
        val birim = listOf(mahkeme, k.daire).filter { it.isNotBlank() }.distinct().joinToString(" ")
        return buildList {
            add(birim.ifBlank { "Karar" })
            if (k.esasNo.isNotBlank()) add("E. ${k.esasNo}")
            if (k.kararNo.isNotBlank()) add("K. ${k.kararNo}")
            if (k.tarih.isNotBlank()) add("T. ${k.tarih}")
        }.joinToString(", ")
    }

    /** Sık kullanılan kanunların adı (künyede madde numarasının yanında görünsün diye). */
    val KANUN_ADLARI = mapOf(
        "1475" to "İş Kanunu", "2004" to "İcra ve İflas Kanunu", "2577" to "İdari Yargılama Usulü Kanunu",
        "4721" to "Türk Medeni Kanunu", "4857" to "İş Kanunu", "5237" to "Türk Ceza Kanunu",
        "5271" to "Ceza Muhakemesi Kanunu", "6098" to "Türk Borçlar Kanunu", "6100" to "Hukuk Muhakemeleri Kanunu",
        "6102" to "Türk Ticaret Kanunu", "6502" to "Tüketicinin Korunması Hakkında Kanun", "7036" to "İş Mahkemeleri Kanunu",
        "6325" to "Hukuk Uyuşmazlıklarında Arabuluculuk Kanunu", "634" to "Kat Mülkiyeti Kanunu", "2918" to "Karayolları Trafik Kanunu",
    )

    fun maddeKunye(kanunNo: String, maddeNo: String): String =
        "$kanunNo sayılı ${KANUN_ADLARI[kanunNo] ?: "Kanun"} madde $maddeNo"

    private fun temizle(s: String) = s.replace("\r", "").replace(Regex("[ \t]+"), " ").replace(Regex("\n{3,}"), "\n\n").trim()
}

/**
 * Düz kelimelerle yazılmış sorguyu daraltır. Kendi Yargı (Bedesten) boşlukla ayrılmış kelimeleri "herhangi biri"
 * gibi arıyor: "ihtar tahliye kira" 300.000'den fazla alakasız karar getiriyordu. Kullanıcı tırnak ya da
 * AND/OR/NOT kullanmışsa sorguya dokunulmaz.
 */
object SorguIyilestirici {
    private val OPERATOR = Regex("\\b(AND|OR|NOT)\\b")

    fun iyilestir(q: String): String {
        val s = q.trim().replace(Regex("\\s+"), " ")
        if (OPERATOR.containsMatchIn(s) || s.count { it == '"' } % 2 != 0) return s
        // Tırnaklı ifadeler tek parça sayılır: "\"iki haklı ihtar\" tahliye" → "\"iki haklı ihtar\" AND tahliye".
        // (Tırnak tek başına yetmiyor: telefonda "\"bizzat feshetmesi\" ihbar" 391.410 sonuç döndürdü.)
        val parcalar = Regex("\"[^\"]+\"|\\S+").findAll(s).map { it.value }.toList()
        if (parcalar.size < 2) return s
        return parcalar.joinToString(" AND ")
    }
}
