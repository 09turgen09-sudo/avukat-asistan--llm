package tr.avukatasistan

/** Testlerde kullanılan UYDURMA veriler. Hiçbiri gerçek kişiye ait değildir. */
object TestData {
    fun resource(name: String): ByteArray =
        TestData::class.java.getResourceAsStream("/fixtures/$name")?.readBytes() ?: error("Test dosyası yok: $name")

    val sampleText: String get() = String(resource("ornek-dilekce.txt"), Charsets.UTF_8)

    /** Örnek dilekçedeki, maskelendikten sonra metinde KALMAMASI gereken değerler. */
    val sensitive = listOf(
        "Gülizar", "TOPRAKLI", "Topraklı", "12345678950", "Caferağa", "Moda Caddesi", "Mehmet Ali", "KARABULUT",
        "Bağdat Caddesi", "0532 123 45 67", "mali.karabulut", "Deniz Yapı", "9876543217", "34 ABC 123",
        "TR18 0006", "6723 15", "Ayşe Kaya", "05.03.1985", "2024/1234", "2023/5678", "Kadıköy/İSTANBUL", "No: 12",
    )

    /** 9 haneden geçerli T.C. kimlik no üretir (uydurma). */
    fun tckn(first9: String): String {
        val d = first9.map { it - '0' }.toMutableList()
        d += (((d[0] + d[2] + d[4] + d[6] + d[8]) * 7 - (d[1] + d[3] + d[5] + d[7])) % 10 + 10) % 10
        d += d.sum() % 10
        return d.joinToString("")
    }
}
