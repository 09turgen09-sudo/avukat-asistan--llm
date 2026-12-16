package tr.avukatasistan.app.ui

import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.workflow.BolumOzeti
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Açık çalışma oturumu (bir dosya/dava). Diske yalnızca Keystore anahtarıyla şifreli yazılır.
 * Metinler uzun olabileceği için writeUTF (64 KB sınırı) yerine bayt dizisi kullanılır.
 */
data class Session(
    val docName: String = "",
    val originalText: String = "",
    val extraNames: String = "",
    val maskedText: String = "",
    val summaryMasked: String = "",
    val warnings: List<String> = emptyList(),
    val vault: MaskingVault = MaskingVault(),
    /** Claude devir notu (maskeli; cihazdan çıkabilecek tek metin). */
    val devirNotu: String = "",
    /** Uzun belgede bölüm özetleri (maskeli): birleştirilmiş özetin kaybettiği ayrıntı burada kalır. */
    val bolumOzetleri: List<BolumOzeti> = emptyList(),
) {
    val hasDocument get() = originalText.isNotEmpty()

    fun serialize(): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { o ->
            o.writeInt(3)
            for (s in listOf(docName, originalText, extraNames, maskedText, summaryMasked, warnings.joinToString("\u0000"))) o.str(s)
            val v = vault.serialize()
            o.writeInt(v.size); o.write(v)
            v.fill(0)
            o.str(devirNotu)
            o.writeInt(bolumOzetleri.size)
            bolumOzetleri.forEach { o.str(it.bas); o.str(it.ozet) }
        }
        return bos.toByteArray()
    }

    companion object {
        fun deserialize(b: ByteArray): Session = DataInputStream(ByteArrayInputStream(b)).use { i ->
            val version = i.readInt()
            require(version in 1..3)
            val s = List(6) { i.str() }
            val v = ByteArray(i.readInt()).also { i.readFully(it) }
            val devir = if (version >= 2) i.str() else ""
            val bolumler = if (version >= 3) List(i.readInt()) { BolumOzeti(i.str(), i.str()) } else emptyList()
            Session(s[0], s[1], s[2], s[3], s[4], s[5].split('\u0000').filter { it.isNotEmpty() }, MaskingVault.deserialize(v), devir, bolumler)
        }

        private fun DataOutputStream.str(s: String) { val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b) }
        private fun DataInputStream.str(): String = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)
    }
}
