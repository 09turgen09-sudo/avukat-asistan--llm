package tr.avukatasistan.extract

enum class DocumentFormat { PDF, DOCX, DOC, UDF, TXT, UNKNOWN }

data class ExtractedDocument(
    val format: DocumentFormat,
    val text: String,
    val warnings: List<String> = emptyList(),
    /** Taranmış (görüntü) sayfa var; metin için cihaz içi OCR gerekir (Adım 3). */
    val needsOcr: Boolean = false,
    val pageCount: Int? = null,
    /** Belge özellikleri (yazar vb.). Metne dahil edilmez ama kişisel veri içerebilir. */
    val metadata: Map<String, String> = emptyMap(),
)

/** PDF metin çıkarma arayüzü. JVM'de `pdf-jvm` modülü (PDFBox), Android'de pdfbox-android ile uygulanır. */
fun interface PdfTextExtractor {
    fun extract(bytes: ByteArray): ExtractedDocument
}

/**
 * Tek giriş noktası: dosya türünü içerikten (uzantıya güvenmeden) tanır ve uygun çıkarıcıyı çağırır.
 * Tamamen cihazda çalışır; ağ erişimi yoktur.
 */
class DocumentExtractor(
    private val pdf: PdfTextExtractor? = null,
    private val limits: ExtractionLimits = ExtractionLimits(),
) {
    fun detectFormat(bytes: ByteArray): DocumentFormat = when {
        bytes.startsWith("%PDF".toByteArray()) -> DocumentFormat.PDF
        bytes.startsWith(CompoundFile.MAGIC) -> DocumentFormat.DOC
        bytes.startsWith(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) -> {
            val names = try { SafeZip.names(bytes, limits) } catch (e: Exception) { emptyList() }
            when {
                "word/document.xml" in names -> DocumentFormat.DOCX
                "content.xml" in names -> DocumentFormat.UDF
                else -> DocumentFormat.UNKNOWN
            }
        }
        looksLikeText(bytes) -> DocumentFormat.TXT
        else -> DocumentFormat.UNKNOWN
    }

    fun extract(bytes: ByteArray): ExtractedDocument {
        if (bytes.size > limits.maxInputBytes) throw ExtractionException("Dosya çok büyük (${bytes.size / 1024 / 1024} MB)")
        return when (detectFormat(bytes)) {
            DocumentFormat.PDF -> (pdf ?: throw ExtractionException("PDF çıkarıcı tanımlanmadı")).extract(bytes)
            DocumentFormat.DOCX -> DocxExtractor(limits).extract(bytes)
            DocumentFormat.UDF -> UdfExtractor(limits).extract(bytes)
            DocumentFormat.DOC -> DocExtractor(limits).extract(bytes)
            DocumentFormat.TXT -> ExtractedDocument(DocumentFormat.TXT, normalizeText(decodeText(bytes)))
            DocumentFormat.UNKNOWN -> throw ExtractionException(
                if (bytes.startsWith("{\\rtf".toByteArray())) "RTF desteklenmiyor; belgeyi DOCX ya da PDF olarak kaydedin"
                else "Dosya türü tanınamadı (PDF, DOC, DOCX, UDF ya da metin bekleniyor)",
            )
        }
    }

    private fun ByteArray.startsWith(p: ByteArray) = size >= p.size && p.indices.all { this[it] == p[it] }

    private fun looksLikeText(b: ByteArray): Boolean {
        val sample = b.copyOf(minOf(b.size, 4096))
        if (sample.any { it.toInt() == 0 }) return false
        return !String(sample, Charsets.UTF_8).contains('�') || sample.all { it >= 0x09 || it < 0 }
    }

    private fun decodeText(b: ByteArray): String {
        val utf8 = String(b, Charsets.UTF_8)
        return if (!utf8.contains('�')) utf8.removePrefix("﻿") else String(b, charset("windows-1254"))
    }
}
