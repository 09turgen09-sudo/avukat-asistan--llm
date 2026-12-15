package tr.avukatasistan.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore'da üretilen AES-256-GCM anahtarıyla şifreli dosya deposu.
 *
 * - Anahtar donanım destekli Keystore'da kalır, uygulamadan bile dışarı alınamaz.
 * - Dosyalar uygulamanın özel klasöründe (yedek kapalı) şifreli durur.
 * - Kasa (yer tutucu ↔ gerçek değer) ve sunucu ayarları burada saklanır.
 */
class SecureStore(context: Context) {
    private val dir = File(context.noBackupFilesDir, "kasa").apply { mkdirs() }

    fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun put(name: String, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(byteArrayOf(iv.size.toByte()) + iv + ct)
        tmp.renameTo(File(dir, name))
    }

    /** Şifreli dosyayı çözer. Dosya yoksa ya da anahtar değiştiyse (ör. kilit ekranı sıfırlandı) null döner. */
    fun get(name: String): ByteArray? {
        val f = File(dir, name)
        if (!f.exists()) return null
        return try {
            val data = f.readBytes()
            val ivLen = data[0].toInt()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 1, ivLen))
            cipher.doFinal(data, 1 + ivLen, data.size - 1 - ivLen)
        } catch (e: Exception) {
            null
        }
    }

    fun putString(name: String, value: String) = put(name, value.toByteArray(Charsets.UTF_8))
    fun getString(name: String): String? = get(name)?.toString(Charsets.UTF_8)

    fun delete(name: String) { File(dir, name).delete() }

    /** Tüm şifreli dosyaları ve anahtarı siler. */
    fun wipeAll() {
        dir.listFiles()?.forEach { it.delete() }
        runCatching { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "avukat-asistan-kasa"
    }
}
