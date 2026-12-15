package tr.avukatasistan.app.docs

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Cihaz içi OCR (Google ML Kit, Latin alfabesi, Türkçe karakterler dahil).
 * Model APK'nın içindedir; görüntü hiçbir yere gönderilmez.
 */
class Ocr : AutoCloseable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun recognize(bitmap: Bitmap): String {
        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        // Bloklar okuma sırasına göre gelir; satırları koruyarak birleştir.
        return result.textBlocks.joinToString("\n\n") { b -> b.lines.joinToString("\n") { it.text } }
    }

    /** PDF'in istenen sayfalarını (0 tabanlı) yaklaşık 220 dpi'da çizip okur. */
    fun recognizePdfPages(pfd: ParcelFileDescriptor, pages: List<Int>, onPage: (Int, Int) -> Unit = { _, _ -> }): Map<Int, String> {
        val out = LinkedHashMap<Int, String>()
        PdfRenderer(pfd).use { r ->
            pages.forEachIndexed { n, idx ->
                onPage(n + 1, pages.size)
                r.openPage(idx).use { page ->
                    val scale = 220f / 72f
                    val maxSide = 2600f
                    val s = minOf(scale, maxSide / maxOf(page.width, page.height))
                    val bmp = Bitmap.createBitmap((page.width * s).toInt(), (page.height * s).toInt(), Bitmap.Config.ARGB_8888)
                    try {
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        out[idx] = recognize(bmp)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
        return out
    }

    override fun close() = recognizer.close()
}
