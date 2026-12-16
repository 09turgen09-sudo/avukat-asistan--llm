package tr.avukatasistan.export

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Düz metinden UYAP UDF belgesi üretir (UYAP Doküman Editörü ile açılıp e-imzalanmak üzere).
 *
 * UDF bir zip dosyasıdır; tek zorunlu parçası `content.xml`'dir:
 *  - `<content>` CDATA içinde belgenin tüm metni (paragraflar "\n" ile biter),
 *  - `<elements>` altında her paragraf, metne `startOffset`/`length` ile (Unicode kod noktası sayısıyla) başvurur,
 *  - `<properties><pageFormat>` sayfa (A4, kenar boşlukları punto cinsinden), `<styles>` yazı stilleri.
 * Biçim, DocxWriter ile aynı kurallara uyar: Times New Roman 12, iki yana yaslı; mahkeme/makam başlığı ortalı,
 * "BAŞLIK:" biçimindeki satırlar kalın. İmza dosyası (sign.sgn) ve belge özellikleri yazılmaz: imzayı UYAP
 * Editör atar. Belgeye yazar ya da cihaz bilgisi konmaz.
 */
object UdfWriter {
    /** UYAP hizalama kodları. */
    private const val SOLA = 0
    private const val ORTA = 1
    private const val IKI_YANA = 3

    fun write(text: String, font: String = "Times New Roman", sizePt: Int = 12): ByteArray {
        val satirlar = temizle(text).split('\n')
        val icerik = StringBuilder()
        val paragraflar = StringBuilder()
        var konum = 0 // kod noktası cinsinden
        for (satir in satirlar) {
            val parca = satir + "\n"
            val uzunluk = parca.codePointCount(0, parca.length)
            val kalin = DocxWriter.baslikMi(satir)
            val hiza = when {
                DocxWriter.makamBasligiMi(satir) -> ORTA
                satir.isBlank() -> SOLA
                else -> IKI_YANA
            }
            paragraflar.append("<paragraph Alignment=\"").append(hiza)
                .append("\" LeftIndent=\"0.0\" RightIndent=\"0.0\" SpaceAbove=\"0.0\" SpaceBelow=\"3.0\" LineSpacing=\"0.0\"")
                .append(" family=\"").append(esc(font)).append("\" size=\"").append(sizePt).append("\">")
                .append("<content family=\"").append(esc(font)).append("\" size=\"").append(sizePt).append("\"")
                .append(if (kalin) " bold=\"true\"" else "")
                .append(" startOffset=\"").append(konum).append("\" length=\"").append(uzunluk).append("\" />")
                .append("</paragraph>\n")
            icerik.append(parca)
            konum += uzunluk
        }
        val xml = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" ?>\n")
            append("<template format_id=\"1.8\" >\n")
            append("<content><![CDATA[").append(icerik.toString().replace("]]>", "]]]]><![CDATA[>")).append("]]></content>\n")
            append("<properties><pageFormat mediaSizeName=\"1\" leftMargin=\"70.866\" rightMargin=\"70.866\" topMargin=\"70.866\"")
            append(" bottomMargin=\"70.866\" paperOrientation=\"1\" headerFOffset=\"20.0\" footerFOffset=\"20.0\" /></properties>\n")
            append("<elements resolver=\"hvl-default\" >\n").append(paragraflar).append("</elements>\n")
            append("<styles>")
            append("<style name=\"default\" description=\"Geçerli\" family=\"Dialog\" size=\"12\" bold=\"false\" italic=\"false\"")
            append(" foreground=\"-13421773\" FONT_ATTRIBUTE_KEY=\"javax.swing.plaf.FontUIResource[family=Dialog,name=Dialog,style=plain,size=12]\" />")
            append("<style name=\"hvl-default\" family=\"").append(esc(font)).append("\" size=\"").append(sizePt).append("\" description=\"Gövde\" />")
            append("</styles>\n")
            append("</template>\n")
        }
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("content.xml").apply { time = 0L })
            z.write(xml.toByteArray(Charsets.UTF_8))
            z.closeEntry()
        }
        return bos.toByteArray()
    }

    /**
     * XML'de geçersiz denetim karakterleri ve BMP dışı karakterler (emoji vb.) atılır: UDF konumları kod noktası
     * sayar, uygulamadaki UDF okuyucu ise UTF-16 sayar; ikisi yalnızca BMP içinde örtüşür.
     */
    private fun temizle(s: String): String = buildString(s.length) {
        for (c in s.replace("\r\n", "\n").replace('\r', '\n')) when {
            c == '\t' -> append("    ")
            c == '\n' -> append(c)
            c.code < 0x20 || c.isSurrogate() || c == '￾' || c == '￿' -> {}
            else -> append(c)
        }
    }.trimEnd('\n')

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
