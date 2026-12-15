package tr.avukatasistan.app.ui

import tr.avukatasistan.mask.MaskingVault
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
) {
    val hasDocument get() = originalText.isNotEmpty()

    fun serialize(): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { o ->
            o.writeInt(1)
            for (s in listOf(docName, originalText, extraNames, maskedText, summaryMasked, warnings.joinToString("\u0000"))) o.str(s)
            val v = vault.serialize()
            o.writeInt(v.size); o.write(v)
            v.fill(0)
        }
        return bos.toByteArray()
    }

    companion object {
        fun deserialize(b: ByteArray): Session = DataInputStream(ByteArrayInputStream(b)).use { i ->
            require(i.readInt() == 1)
            val s = List(6) { i.str() }
            val v = ByteArray(i.readInt()).also { i.readFully(it) }
            Session(s[0], s[1], s[2], s[3], s[4], s[5].split('\u0000').filter { it.isNotEmpty() }, MaskingVault.deserialize(v))
        }

        private fun DataOutputStream.str(s: String) { val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b) }
        private fun DataInputStream.str(): String = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)
    }
}
