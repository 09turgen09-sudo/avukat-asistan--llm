package tr.avukatasistan.mask

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Yer tutucu ↔ gerçek değer eşlemesi (geri alınabilir maskeleme).
 *
 * - Yalnızca cihazda tutulur; hiçbir zaman ağ üzerinden gönderilmez.
 * - Diske yazılacaksa [encrypt] ile şifrelenmelidir (Android'de anahtar Android Keystore'dan gelir).
 * - Aynı değer (büyük/küçük harf ve boşluk farkı gözetmeksizin) hep aynı yer tutucuyu alır.
 */
class MaskingVault {
    private val byKey = LinkedHashMap<String, String>()        // tür|normalize değer → yer tutucu
    private val byPlaceholder = LinkedHashMap<String, String>() // yer tutucu → ilk görülen özgün metin
    private val counters = HashMap<EntityType, Int>()

    @Synchronized
    fun placeholderFor(type: EntityType, original: String): String {
        val k = type.tag + "|" + normalize(type, original)
        byKey[k]?.let { return it }
        val n = (counters[type] ?: 0) + 1
        counters[type] = n
        val ph = "[${type.tag}_$n]"
        byKey[k] = ph
        byPlaceholder[ph] = original
        return ph
    }

    /** Yer tutucuları gerçek değerlerle değiştirir. LLM'in köşeli parantezi düşürmesine/harf değiştirmesine toleranslıdır. */
    @Synchronized
    fun unmask(text: String): String = LOOSE_PLACEHOLDER.replace(text) { m ->
        val tag = m.groupValues[1].ifEmpty { m.groupValues[3] }
        val num = m.groupValues[2].ifEmpty { m.groupValues[4] }
        val type = EntityType.fromTag(tag) ?: return@replace m.value
        val orijinal = byPlaceholder["[${type.tag}_$num]"] ?: return@replace m.value
        val ek = m.groups[6]?.value
        // Model gerçek adı bilmediği için ekleri tahminle yazar ("[KISI_1]'in"); ek, gerçek değere göre uyumlanır.
        val baglac = m.groups[8]?.value
        when {
            ek != null -> orijinal + m.groupValues[5] + EkUyumu.uyumla(orijinal, ek)
            baglac != null -> orijinal + m.groupValues[7] + EkUyumu.baglac(orijinal, baglac)
            else -> orijinal
        }
    }

    @Synchronized
    fun entries(): Map<String, String> = LinkedHashMap(byPlaceholder)

    @Synchronized
    fun originals(): Collection<String> = byPlaceholder.values.toList()

    val size: Int @Synchronized get() = byPlaceholder.size

    /** Bellekteki eşlemeyi siler (oturum kapanınca çağrılmalı). */
    @Synchronized
    fun clear() {
        byKey.clear(); byPlaceholder.clear(); counters.clear()
    }

    @Synchronized
    fun serialize(): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { out ->
            out.writeInt(FORMAT_VERSION)
            out.writeInt(byKey.size)
            for ((k, ph) in byKey) {
                out.writeUTF(k); out.writeUTF(ph); out.writeUTF(byPlaceholder.getValue(ph))
            }
        }
        return bos.toByteArray()
    }

    /**
     * AES-GCM ile şifreler. IV'yi şifreleyici üretir (Android Keystore bunu zorunlu kılar).
     * Çıktı: [1 bayt IV uzunluğu][IV][şifreli metin+etiket].
     */
    fun encrypt(key: SecretKey): ByteArray {
        val plain = serialize()
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain)
            return byteArrayOf(iv.size.toByte()) + iv + ct
        } finally {
            plain.fill(0)
        }
    }

    companion object {
        private const val FORMAT_VERSION = 1
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** Metinde zaten bulunan yer tutucular (tekrar maskelenmemeleri için). */
        val PLACEHOLDER = Regex("\\[(" + EntityType.entries.joinToString("|") { it.tag } + ")_(\\d+)]")

        private val TAGS = EntityType.entries.sortedByDescending { it.tag.length }.joinToString("|") { it.tag }

        // "[KISI_1]", "[kisi 1]", "KISI_1" kabul edilir; "kart 2" gibi düz metin kabul edilmez.
        private val LOOSE_PLACEHOLDER = Regex(
            "(?i)(?:\\[\\s*($TAGS)[_ ](\\d+)\\s*]|(?<![\\p{L}_])($TAGS)_(\\d+)(?![\\d]))(?:(['’])(\\p{L}+)|(\\s+)(d[ae])(?![\\p{L}\\d]))?",
        )

        fun deserialize(bytes: ByteArray): MaskingVault {
            val v = MaskingVault()
            DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
                require(inp.readInt() == FORMAT_VERSION) { "Bilinmeyen kasa sürümü" }
                repeat(inp.readInt()) {
                    val k = inp.readUTF(); val ph = inp.readUTF(); val orig = inp.readUTF()
                    v.byKey[k] = ph
                    v.byPlaceholder[ph] = orig
                    val m = PLACEHOLDER.matchEntire(ph) ?: error("Bozuk yer tutucu: $ph")
                    val t = EntityType.fromTag(m.groupValues[1])!!
                    v.counters[t] = maxOf(v.counters[t] ?: 0, m.groupValues[2].toInt())
                }
            }
            return v
        }

        fun decrypt(data: ByteArray, key: SecretKey): MaskingVault {
            val ivLen = data[0].toInt()
            val iv = data.copyOfRange(1, 1 + ivLen)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(data, 1 + ivLen, data.size - 1 - ivLen)
            try {
                return deserialize(plain)
            } finally {
                plain.fill(0)
            }
        }

        internal fun normalize(type: EntityType, s: String): String = when (type) {
            EntityType.TCKN, EntityType.VKN, EntityType.TELEFON, EntityType.KREDI_KARTI, EntityType.NUMARA ->
                Turkish.digits(s).let { if (type == EntityType.TELEFON) it.takeLast(10) else it }
            EntityType.IBAN, EntityType.PLAKA -> s.filterNot { it.isWhitespace() }.uppercase(Turkish.LOCALE)
            EntityType.DOSYA_NO -> s.filterNot { it.isWhitespace() }
            else -> Turkish.key(s)
        }
    }
}
