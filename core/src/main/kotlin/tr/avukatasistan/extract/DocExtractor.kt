package tr.avukatasistan.extract

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Eski Word (.doc, Word 97-2003) metin çıkarma. Harici kütüphane kullanmaz (Apache POI Android'de ağır).
 *
 * Yöntem ([MS-DOC] belirtimi): OLE2 bileşik dosyadan WordDocument ve 0Table/1Table akışları okunur,
 * FIB içindeki fcClx/lcbClx ile parça tablosu (piece table) bulunur ve her parça
 * (sıkıştırılmış cp1252 ya da UTF-16LE) sırayla okunur. Üst/alt bilgi ve dipnot metni de dahildir.
 */
class DocExtractor(private val limits: ExtractionLimits = ExtractionLimits()) {

    fun extract(bytes: ByteArray): ExtractedDocument {
        val cf = CompoundFile(bytes)
        val wd = cf.stream("WordDocument") ?: throw ExtractionException("DOC içinde WordDocument akışı yok")
        val w = ByteBuffer.wrap(wd).order(ByteOrder.LITTLE_ENDIAN)
        if (wd.size < 0x200 || (w.getShort(0).toInt() and 0xFFFF) != 0xA5EC) throw ExtractionException("Geçerli bir Word belgesi değil")
        val flags = w.getShort(0x0A).toInt() and 0xFFFF
        if (flags and 0x0100 != 0) throw ExtractionException("Belge parola korumalı; önce Word'de parolayı kaldırın")
        val table = cf.stream(if (flags and 0x0200 != 0) "1Table" else "0Table")
            ?: throw ExtractionException("DOC içinde tablo akışı yok")

        // FIB: FibBase(32) + csw + fibRgW + cslw + fibRgLw + cbRgFcLcb + fibRgFcLcbBlob
        var pos = 32
        val csw = w.getShort(pos).toInt() and 0xFFFF; pos += 2 + csw * 2
        val cslw = w.getShort(pos).toInt() and 0xFFFF; pos += 2 + cslw * 4
        val cbRgFcLcb = w.getShort(pos).toInt() and 0xFFFF; pos += 2
        if (cbRgFcLcb < 34) throw ExtractionException("Desteklenmeyen (çok eski) Word sürümü")
        val fcClx = w.getInt(pos + 33 * 8)
        val lcbClx = w.getInt(pos + 33 * 8 + 4)
        if (fcClx < 0 || lcbClx <= 0 || fcClx.toLong() + lcbClx > table.size) throw ExtractionException("DOC parça tablosu bulunamadı")

        val t = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
        var p = fcClx
        val end = fcClx + lcbClx
        while (p < end && table[p].toInt() == 0x01) { // Prc kayıtlarını atla
            val cb = t.getShort(p + 1).toInt() and 0xFFFF
            p += 3 + cb
        }
        if (p >= end || table[p].toInt() != 0x02) throw ExtractionException("DOC parça tablosu bozuk")
        val lcb = t.getInt(p + 1)
        val plc = p + 5
        val n = (lcb - 4) / 12
        if (n <= 0 || plc + lcb > table.size) throw ExtractionException("DOC parça tablosu bozuk")

        val cp1252 = Charset.forName("windows-1252")
        val sb = StringBuilder()
        for (i in 0 until n) {
            val cpStart = t.getInt(plc + i * 4)
            val cpEnd = t.getInt(plc + (i + 1) * 4)
            val len = cpEnd - cpStart
            if (len <= 0) continue
            val pcd = plc + (n + 1) * 4 + i * 8
            val fcRaw = t.getInt(pcd + 2)
            val compressed = fcRaw and 0x40000000 != 0
            val fc = fcRaw and 0x3FFFFFFF
            if (compressed) {
                val off = fc / 2
                if (off + len > wd.size) throw ExtractionException("DOC metin parçası dosya dışında")
                sb.append(String(wd, off, len, cp1252))
            } else {
                if (fc + len * 2 > wd.size) throw ExtractionException("DOC metin parçası dosya dışında")
                sb.append(String(wd, fc, len * 2, Charsets.UTF_16LE))
            }
            if (sb.length > limits.maxEntryBytes) throw ExtractionException("Belge metni çok büyük")
        }
        return ExtractedDocument(DocumentFormat.DOC, normalizeText(cleanControls(sb)), emptyList())
    }

    /** Word kontrol karakterlerini düz metne çevirir; alan kodlarının (0x13..0x14) talimat kısmını atar. */
    private fun cleanControls(s: CharSequence): String {
        val out = StringBuilder(s.length)
        var fieldDepth = 0
        val inInstr = ArrayDeque<Boolean>()
        for (c in s) {
            when (c.code) {
                0x13 -> { fieldDepth++; inInstr.addLast(true) }
                0x14 -> { if (inInstr.isNotEmpty()) { inInstr.removeLast(); inInstr.addLast(false) } }
                0x15 -> { if (fieldDepth > 0) { fieldDepth--; inInstr.removeLastOrNull() } }
                else -> {
                    if (inInstr.any { it }) continue
                    when (c.code) {
                        0x0D, 0x0B, 0x0C -> out.append('\n')
                        0x07 -> out.append('\t')
                        0x09 -> out.append('\t')
                        0x1E -> out.append('-')
                        0x1F, 0x01, 0x02, 0x08, 0x05 -> {}
                        else -> if (c.code >= 0x20) out.append(c)
                    }
                }
            }
        }
        return out.toString()
    }
}

/** Basit, salt-okunur OLE2 / Compound File Binary okuyucu ([MS-CFB]). */
internal class CompoundFile(private val data: ByteArray) {
    private val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    private val sectorSize: Int
    private val miniSectorSize: Int
    private val miniCutoff: Int
    private val fat: IntArray
    private val miniFat: IntArray
    private val entries: List<Entry>
    private val miniStream: ByteArray

    private data class Entry(val name: String, val type: Int, val start: Int, val size: Long)

    init {
        if (data.size < 512 || !data.copyOfRange(0, 8).contentEquals(MAGIC)) throw ExtractionException("OLE2 dosyası değil")
        sectorSize = 1 shl (b.getShort(0x1E).toInt() and 0xFFFF)
        miniSectorSize = 1 shl (b.getShort(0x20).toInt() and 0xFFFF)
        if (sectorSize !in setOf(512, 4096) || miniSectorSize != 64) throw ExtractionException("Desteklenmeyen OLE2 sektör boyutu")
        val numFat = b.getInt(0x2C)
        val firstDir = b.getInt(0x30)
        miniCutoff = b.getInt(0x38)
        val firstMiniFat = b.getInt(0x3C)
        var difatSector = b.getInt(0x44)

        val fatSectors = ArrayList<Int>()
        for (i in 0 until 109) { val s = b.getInt(0x4C + i * 4); if (s >= 0) fatSectors += s }
        var guard = 0
        val perDifat = sectorSize / 4 - 1
        while (difatSector >= 0 && guard++ < 10_000) {
            val off = offset(difatSector)
            for (i in 0 until perDifat) { val s = b.getInt(off + i * 4); if (s >= 0) fatSectors += s }
            difatSector = b.getInt(off + perDifat * 4)
        }
        if (fatSectors.size < numFat) throw ExtractionException("OLE2 FAT eksik")
        val perSector = sectorSize / 4
        fat = IntArray(fatSectors.size * perSector)
        fatSectors.forEachIndexed { idx, s ->
            val off = offset(s)
            for (i in 0 until perSector) fat[idx * perSector + i] = b.getInt(off + i * 4)
        }

        val dir = readChain(firstDir, Long.MAX_VALUE)
        val d = ByteBuffer.wrap(dir).order(ByteOrder.LITTLE_ENDIAN)
        entries = (0 until dir.size / 128).map { i ->
            val o = i * 128
            val nameLen = (d.getShort(o + 64).toInt() and 0xFFFF).coerceIn(0, 64)
            val name = if (nameLen >= 2) String(dir, o, nameLen - 2, Charsets.UTF_16LE) else ""
            Entry(name, dir[o + 66].toInt(), d.getInt(o + 116), d.getLong(o + 120) and 0xFFFFFFFFL)
        }
        val root = entries.firstOrNull { it.type == 5 } ?: throw ExtractionException("OLE2 kök girdisi yok")
        miniStream = if (root.start >= 0) readChain(root.start, root.size) else ByteArray(0)
        val mf = if (firstMiniFat >= 0) readChain(firstMiniFat, Long.MAX_VALUE) else ByteArray(0)
        val mfb = ByteBuffer.wrap(mf).order(ByteOrder.LITTLE_ENDIAN)
        miniFat = IntArray(mf.size / 4) { mfb.getInt(it * 4) }
    }

    fun stream(name: String): ByteArray? {
        val e = entries.firstOrNull { it.type == 2 && it.name == name } ?: return null
        return if (e.size < miniCutoff) readMiniChain(e.start, e.size) else readChain(e.start, e.size)
    }

    private fun offset(sector: Int): Int {
        val off = (sector.toLong() + 1) * sectorSize
        if (off + sectorSize > data.size) throw ExtractionException("OLE2 sektörü dosya dışında")
        return off.toInt()
    }

    private fun readChain(start: Int, size: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var s = start
        var guard = 0
        val max = data.size / sectorSize + 1
        while (s >= 0 && out.size() < size) {
            if (s >= fat.size || guard++ > max) throw ExtractionException("OLE2 zinciri bozuk")
            out.write(data, offset(s), sectorSize)
            s = fat[s]
        }
        val bytes = out.toByteArray()
        return if (size < bytes.size) bytes.copyOf(size.toInt()) else bytes
    }

    private fun readMiniChain(start: Int, size: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var s = start
        var guard = 0
        while (s >= 0 && out.size() < size) {
            if (s >= miniFat.size || guard++ > miniFat.size) throw ExtractionException("OLE2 mini zinciri bozuk")
            val off = s * miniSectorSize
            if (off + miniSectorSize > miniStream.size) throw ExtractionException("OLE2 mini sektörü dışarıda")
            out.write(miniStream, off, miniSectorSize)
            s = miniFat[s]
        }
        return out.toByteArray().copyOf(size.toInt())
    }

    companion object {
        val MAGIC = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())
    }
}
