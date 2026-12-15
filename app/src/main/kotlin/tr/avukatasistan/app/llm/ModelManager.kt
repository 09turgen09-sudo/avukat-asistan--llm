package tr.avukatasistan.app.llm

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Model dosyasını (.litertlm) bulur ya da içe aktarır.
 *
 * İki yol var:
 *  1. Bilgisayardan adb ile doğrudan uygulama klasörüne kopyalama (en hızlısı):
 *     adb push gemma-4-E2B-it.litertlm /sdcard/Android/data/tr.avukatasistan.app/files/models/
 *  2. Uygulamada "Model dosyası seç" ile telefondaki dosyayı içeri kopyalama.
 */
class ModelManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    private val internalDir get() = File(context.filesDir, "models").apply { mkdirs() }
    private val externalDir get() = context.getExternalFilesDir("models")?.apply { mkdirs() }

    fun candidates(): List<File> = listOfNotNull(internalDir, externalDir)
        .flatMap { d -> d.listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }.orEmpty().toList() }
        .sortedByDescending { it.length() }

    var selectedPath: String?
        get() = prefs.getString("model", null)?.takeIf { File(it).exists() } ?: candidates().firstOrNull()?.path
        set(v) { prefs.edit().putString("model", v).apply() }

    var useGpu: Boolean
        get() = prefs.getBoolean("gpu", false)
        set(v) { prefs.edit().putBoolean("gpu", v).apply() }

    /** Seçilen dosyayı uygulamanın iç klasörüne kopyalar. [onProgress] 0..1 arası. */
    fun import(uri: Uri, name: String, onProgress: (Float) -> Unit): File {
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").let { if (it.endsWith(".litertlm")) it else "$it.litertlm" }
        val target = File(internalDir, safeName)
        val tmp = File(internalDir, "$safeName.part")
        val total = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        context.contentResolver.openInputStream(uri)!!.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(1 shl 20)
                var copied = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    copied += n
                    if (total > 0) onProgress(copied.toFloat() / total)
                }
            }
        }
        tmp.renameTo(target)
        selectedPath = target.path
        return target
    }
}
