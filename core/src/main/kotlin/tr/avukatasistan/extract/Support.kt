package tr.avukatasistan.extract

import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

class ExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Zip bombası ve aşırı büyük dosyalara karşı sınırlar. */
data class ExtractionLimits(
    val maxInputBytes: Long = 100L * 1024 * 1024,
    val maxEntryBytes: Long = 64L * 1024 * 1024,
    val maxTotalUnzippedBytes: Long = 200L * 1024 * 1024,
    val maxZipEntries: Int = 5000,
)

/** Zip içeriğini sınırlarla okur; yalnızca [wanted] koşulunu sağlayan girdileri belleğe alır. */
internal object SafeZip {
    fun read(bytes: ByteArray, limits: ExtractionLimits, wanted: (String) -> Boolean): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var count = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (++count > limits.maxZipEntries) throw ExtractionException("Zip içinde çok fazla dosya var")
                if (e.isDirectory || !wanted(e.name)) continue
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var entryTotal = 0L
                while (true) {
                    val n = zin.read(chunk)
                    if (n < 0) break
                    entryTotal += n; total += n
                    if (entryTotal > limits.maxEntryBytes || total > limits.maxTotalUnzippedBytes) {
                        throw ExtractionException("Belge açıldığında izin verilen boyutu aşıyor (zip bombası olabilir)")
                    }
                    buf.write(chunk, 0, n)
                }
                out[e.name] = buf.toByteArray()
            }
        }
        return out
    }

    fun names(bytes: ByteArray, limits: ExtractionLimits): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                names += e.name
                if (names.size > limits.maxZipEntries) throw ExtractionException("Zip içinde çok fazla dosya var")
            }
        }
        return names
    }
}

/** Dış varlık (XXE) ve DTD saldırılarına kapalı SAX ayrıştırıcı. Android ve JVM'de çalışır. */
internal object SafeXml {
    fun parse(bytes: ByteArray, handler: DefaultHandler, namespaceAware: Boolean = true) {
        val f = SAXParserFactory.newInstance()
        f.isNamespaceAware = namespaceAware
        f.isValidating = false
        for ((feature, value) in listOf(
            "http://apache.org/xml/features/disallow-doctype-decl" to true,
            "http://xml.org/sax/features/external-general-entities" to false,
            "http://xml.org/sax/features/external-parameter-entities" to false,
            "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
        )) {
            try { f.setFeature(feature, value) } catch (_: Exception) { /* Android'de desteklenmeyebilir */ }
        }
        val parser = f.newSAXParser()
        val reader = parser.xmlReader
        reader.contentHandler = handler
        reader.errorHandler = handler
        reader.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        reader.parse(InputSource(ByteArrayInputStream(bytes)))
    }
}

/** Metni normalleştirir: satır sonları, fazla boş satırlar, görünmez karakterler. */
internal fun normalizeText(s: String): String = s
    .replace("\r\n", "\n").replace('\r', '\n')
    .replace(' ', ' ')
    .replace(Regex("[​‌‍﻿]"), "")
    .replace(Regex("[ \\t]+\\n"), "\n")
    .replace(Regex("\\n{3,}"), "\n\n")
    .trim()
