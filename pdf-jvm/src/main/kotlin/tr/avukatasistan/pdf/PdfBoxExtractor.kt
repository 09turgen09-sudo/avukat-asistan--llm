package tr.avukatasistan.pdf

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.text.PDFTextStripper
import tr.avukatasistan.extract.DocumentFormat
import tr.avukatasistan.extract.ExtractedDocument
import tr.avukatasistan.extract.ExtractionException
import tr.avukatasistan.extract.PdfTextExtractor

/**
 * Apache PDFBox ile PDF metin çıkarma (JVM).
 *
 * Android'de aynı kod `com.tom-roush:pdfbox-android` ile çalışır; yalnızca paket adları
 * `org.apache.pdfbox` → `com.tom_roush.pdfbox` olur ve `Loader.loadPDF(bytes)` yerine
 * `PDDocument.load(bytes)` kullanılır (pdfbox-android 2.0.x API'si). Uygulamada `PDFBoxResourceLoader.init(context)` çağrılmalıdır.
 *
 * Metin katmanı olmayan (taranmış) sayfalar [ExtractedDocument.needsOcr] ile işaretlenir.
 */
class PdfBoxExtractor(private val minCharsPerPage: Int = 20) : PdfTextExtractor {

    override fun extract(bytes: ByteArray): ExtractedDocument {
        val doc = try {
            Loader.loadPDF(bytes)
        } catch (e: InvalidPasswordException) {
            throw ExtractionException("PDF parola korumalı; önce parolayı kaldırın", e)
        } catch (e: Exception) {
            throw ExtractionException("PDF açılamadı: ${e.message}", e)
        }
        doc.use {
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val sb = StringBuilder()
            val emptyPages = mutableListOf<Int>()
            for (page in 1..doc.numberOfPages) {
                stripper.startPage = page
                stripper.endPage = page
                val t = stripper.getText(doc)
                if (t.count { !it.isWhitespace() } < minCharsPerPage) emptyPages += page
                sb.append(t)
                if (!t.endsWith("\n")) sb.append('\n')
            }
            val warnings = mutableListOf<String>()
            if (emptyPages.isNotEmpty()) warnings += "Metin katmanı olmayan sayfalar (OCR gerekir): ${emptyPages.joinToString()}"
            val info = doc.documentInformation
            val meta = listOfNotNull(
                info?.author?.takeIf { it.isNotBlank() }?.let { "author" to it },
                info?.title?.takeIf { it.isNotBlank() }?.let { "title" to it },
                info?.subject?.takeIf { it.isNotBlank() }?.let { "subject" to it },
            ).toMap()
            return ExtractedDocument(
                format = DocumentFormat.PDF,
                text = sb.toString().replace("\r\n", "\n").trim(),
                warnings = warnings,
                needsOcr = emptyPages.isNotEmpty(),
                pageCount = doc.numberOfPages,
                metadata = meta,
            )
        }
    }
}
