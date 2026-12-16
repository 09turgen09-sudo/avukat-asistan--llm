package tr.avukatasistan.seri

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Kaydedilmiş bir seri: örnek dava dilekçesi, ondan çekilen ve avukatın onayladığı bilgiler, cevap şablonu.
 * Telefonda yalnızca Keystore anahtarıyla şifreli saklanır (uygulama tarafında SecureStore).
 */
data class SeriKaydi(
    val id: String,
    val ad: String,
    val ornekDilekce: String,
    val ornekAlanlar: Map<Alan, String>,
    val sablon: String,
    val olusturma: Long,
) {
    companion object {
        private const val SURUM = 1

        /** Davacıya ait bilgiler dava dilekçesinden gelir. */
        val DAVACI_ALANLARI = setOf(Alan.AD, Alan.TCKN, Alan.ADRES, Alan.VEKIL)

        /**
         * Mahkeme ve esas no CEVAP dilekçesinden alınır: dava dilekçesi çoğunlukla "nöbetçi" mahkemeye yazılır,
         * davanın görüldüğü mahkeme ve esas numarası cevapta (ve tebligatta) bulunur.
         */
        fun ornekAlanlari(davaMetni: String, cevapMetni: String): Map<Alan, String> =
            AlanCikarici.cikar(davaMetni).filterKeys { it in DAVACI_ALANLARI } +
                AlanCikarici.cikar(cevapMetni).filterKeys { it !in DAVACI_ALANLARI }

        fun kur(ad: String, davaMetni: String, cevapMetni: String, ornekAlanlar: Map<Alan, String>, zaman: Long): Pair<SeriKaydi, Map<Alan, Int>> {
            val s = SablonMotoru.olustur(cevapMetni, ornekAlanlar)
            return SeriKaydi(java.util.UUID.randomUUID().toString(), ad, davaMetni, ornekAlanlar, s.metin, zaman) to s.bulunan
        }

        fun yaz(liste: List<SeriKaydi>): ByteArray {
            val bos = ByteArrayOutputStream()
            DataOutputStream(bos).use { o ->
                o.writeInt(SURUM); o.writeInt(liste.size)
                liste.forEach { s ->
                    o.str(s.id); o.str(s.ad); o.str(s.ornekDilekce); o.str(s.sablon); o.writeLong(s.olusturma)
                    o.writeInt(s.ornekAlanlar.size)
                    s.ornekAlanlar.forEach { (a, v) -> o.str(a.name); o.str(v) }
                }
            }
            return bos.toByteArray()
        }

        fun oku(b: ByteArray): List<SeriKaydi> = DataInputStream(ByteArrayInputStream(b)).use { i ->
            require(i.readInt() == SURUM) { "Bilinmeyen seri kaydı sürümü" }
            List(i.readInt()) {
                val id = i.str(); val ad = i.str(); val ornek = i.str(); val sablon = i.str(); val t = i.readLong()
                val alanlar = LinkedHashMap<Alan, String>()
                repeat(i.readInt()) { val k = i.str(); val v = i.str(); Alan.entries.firstOrNull { it.name == k }?.let { alanlar[it] = v } }
                SeriKaydi(id, ad, ornek, alanlar, sablon, t)
            }
        }

        private fun DataOutputStream.str(s: String) { val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b) }
        private fun DataInputStream.str(): String = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)
    }
}

/** Toplu işlemde bir dava dilekçesinin sonucu. */
data class SeriSonuc(
    val dosyaAdi: String,
    val alanlar: Map<Alan, String>,
    val kiyas: Kiyas,
    val doldurma: SablonMotoru.Doldurma,
    /** Avukat "Yine de üret" dediyse true (aynı olmayan dilekçelerde). */
    val onaylandi: Boolean = false,
    val hata: String? = null,
) {
    /** Kaydedilmeye hazır mı: bilgi eksiği yok ve (aynı ya da avukat onayladı). */
    val hazir: Boolean get() = hata == null && doldurma.eksik.isEmpty() && (kiyas.durum == Kiyas.Durum.AYNI || onaylandi)

    companion object {
        /** Bir dava dilekçesini seriyle işler: bilgileri çeker, örnekle kıyaslar, şablonu doldurur. */
        fun isle(seri: SeriKaydi, dosyaAdi: String, metin: String, elle: Map<Alan, String> = emptyMap()): SeriSonuc {
            val alanlar = AlanCikarici.cikar(metin)
            // Mahkeme ve esas no her davada değişir ve çoğunlukla dava dilekçesinde yoktur (nöbetçi mahkemeye yazılır):
            // tebligattan elle girilir. Dilekçede belirli bir mahkeme/esas varsa o kullanılır.
            val dilekcedenMahkemeEsas = alanlar.filterKeys { it !in SeriKaydi.DAVACI_ALANLARI }
                .filter { (a, v) -> !(a == Alan.MAHKEME && v.uppercase(tr.avukatasistan.mask.Turkish.LOCALE).contains("NÖBETÇİ")) }
            val birlesik = alanlar.filterKeys { it in SeriKaydi.DAVACI_ALANLARI } + dilekcedenMahkemeEsas + elle.filterValues { it.isNotBlank() }
            // Kıyasta her dilekçe kendi içinden çekilen bilgilerle etiketlenir (seri bilgilerinde mahkeme/esas cevaptandır).
            val kiyas = Kiyaslayici.kiyasla(seri.ornekDilekce, AlanCikarici.cikar(seri.ornekDilekce), metin, alanlar)
            return SeriSonuc(dosyaAdi, birlesik, kiyas, SablonMotoru.doldur(seri.sablon, birlesik, seri.ornekAlanlar))
        }
    }

    /** Elle düzeltilen bilgilerle şablonu yeniden doldurur. */
    fun guncelle(seri: SeriKaydi, alan: Alan, deger: String): SeriSonuc {
        // Kırpma yazarken yapılmaz (boşluk yazılabilsin); doldururken yapılır.
        val yeni = alanlar + (alan to deger)
        return copy(alanlar = yeni, doldurma = SablonMotoru.doldur(seri.sablon, yeni, seri.ornekAlanlar))
    }
}
