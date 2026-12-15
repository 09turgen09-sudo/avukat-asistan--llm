package tr.avukatasistan.app.docs

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import tr.avukatasistan.extract.DocumentFormat
import tr.avukatasistan.extract.ExtractedDocument
import tr.avukatasistan.extract.ExtractionException
import tr.avukatasistan.extract.PdfTextExtractor

/** pdf-jvm/PdfBoxExtractor'ın Android karşılığı (pdfbox-android 2.0.x). Sayfa sayfa metin döner. */
class AndroidPdfExtractor(private val minCharsPerPage: Int = 20) : PdfTextExtractor {

    /** Her sayfanın metni; metin katmanı olmayan sayfalar boş ya da çok kısa gelir. */
    fun pageTexts(bytes: ByteArray): Pair<List<String>, Map<String, String>> {
        val doc = try {
            PDDocument.load(bytes)
        } catch (e: InvalidPasswordException) {
            throw ExtractionException("PDF parola korumalı; önce parolayı kaldırın", e)
        } catch (e: Exception) {
            throw ExtractionException("PDF açılamadı: ${e.message}", e)
        }
        doc.use {
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val pages = (1..doc.numberOfPages).map { p ->
                stripper.startPage = p
                stripper.endPage = p
                stripper.getText(doc).replace("\r\n", "\n")
            }
            val info = doc.documentInformation
            val meta = listOfNotNull(
                info?.author?.takeIf { it.isNotBlank() }?.let { "author" to it },
                info?.title?.takeIf { it.isNotBlank() }?.let { "title" to it },
            ).toMap()
            return pages to meta
        }
    }

    fun isEmptyPage(t: String) = t.count { !it.isWhitespace() } < minCharsPerPage

    override fun extract(bytes: ByteArray): ExtractedDocument {
        val (pages, meta) = pageTexts(bytes)
        val empty = pages.indices.filter { isEmptyPage(pages[it]) }.map { it + 1 }
        return ExtractedDocument(
            format = DocumentFormat.PDF,
            text = pages.joinToString("\n").trim(),
            warnings = if (empty.isEmpty()) emptyList() else listOf("Metin katmanı olmayan sayfalar (OCR gerekir): ${empty.joinToString()}"),
            needsOcr = empty.isNotEmpty(),
            pageCount = pages.size,
            metadata = meta,
        )
    }
}
