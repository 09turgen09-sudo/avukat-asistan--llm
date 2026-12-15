package tr.avukatasistan.app.docs

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import tr.avukatasistan.extract.DocumentExtractor
import tr.avukatasistan.extract.DocumentFormat
import tr.avukatasistan.extract.ExtractedDocument
import tr.avukatasistan.extract.ExtractionException

data class LoadedDocument(val name: String, val doc: ExtractedDocument, val ocrPages: Int = 0)

/**
 * Seçilen dosyayı okur: PDF, DOC, DOCX, UDF, TXT ya da fotoğraf (JPG/PNG).
 * Taranmış PDF sayfaları ve fotoğraflar cihaz içi OCR ile okunur. Ağ kullanılmaz.
 */
class DocumentLoader(private val context: Context) {
    private val pdf = AndroidPdfExtractor()
    private val extractor = DocumentExtractor(pdf)

    fun load(uri: Uri, onStatus: (String) -> Unit): LoadedDocument {
        val cr = context.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "belge"
        val size = cr.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
        if (size != null && size > 100L * 1024 * 1024) throw ExtractionException("Dosya çok büyük (100 MB üstü)")
        onStatus("Dosya okunuyor")
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw ExtractionException("Dosya açılamadı")

        if (isImage(bytes)) {
            onStatus("Fotoğraftaki yazı okunuyor (OCR)")
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw ExtractionException("Görüntü açılamadı")
            val text = try { Ocr().use { it.recognize(bmp) } } finally { bmp.recycle() }
            return LoadedDocument(name, ExtractedDocument(DocumentFormat.TXT, text, listOf("Metin fotoğraftan OCR ile okundu; hatalar olabilir.")), 1)
        }

        if (extractor.detectFormat(bytes) != DocumentFormat.PDF) {
            onStatus("Metin çıkarılıyor")
            return LoadedDocument(name, extractor.extract(bytes))
        }

        onStatus("PDF metni çıkarılıyor")
        val (pages, meta) = pdf.pageTexts(bytes)
        val empty = pages.indices.filter { pdf.isEmptyPage(pages[it]) }
        val texts = pages.toMutableList()
        val warnings = mutableListOf<String>()
        if (empty.isNotEmpty()) {
            val ocr = cr.openFileDescriptor(uri, "r")?.use { pfd ->
                Ocr().use { o -> o.recognizePdfPages(pfd, empty) { n, t -> onStatus("Taranmış sayfa okunuyor (OCR) $n/$t") } }
            }.orEmpty()
            ocr.forEach { (i, t) -> texts[i] = t }
            warnings += "${empty.size} sayfa OCR ile okundu (sayfa ${empty.joinToString { (it + 1).toString() }}); okuma hataları olabilir."
        }
        val text = texts.joinToString("\n").replace(Regex("\\n{3,}"), "\n\n").trim()
        return LoadedDocument(
            name,
            ExtractedDocument(DocumentFormat.PDF, text, warnings, needsOcr = false, pageCount = pages.size, metadata = meta),
            empty.size,
        )
    }

    private fun isImage(b: ByteArray): Boolean =
        (b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) || // JPEG
            (b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte()) // PNG
}
