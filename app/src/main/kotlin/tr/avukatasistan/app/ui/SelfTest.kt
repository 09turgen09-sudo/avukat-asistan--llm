package tr.avukatasistan.app.ui

import android.content.Context
import android.os.Build
import tr.avukatasistan.app.docs.AndroidPdfExtractor
import tr.avukatasistan.draft.Party
import tr.avukatasistan.draft.PetitionDrafter
import tr.avukatasistan.draft.PetitionInput
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.llm.LocalLlm
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.workflow.PlaceholderCheck
import tr.avukatasistan.workflow.Summarizer
import tr.avukatasistan.workflow.SummaryStyle
import java.io.File

/**
 * Öz test: uygulamanın içindeki UYDURMA örnek dilekçeyle (assets/ornek-dilekce.pdf) tüm akışı dener
 * ve süreleri ölçer. Gerçek belge kullanmaz. Rapor yalnızca uydurma veri içerir ve
 * Android/data/tr.avukatasistan.app/files/oz-test.txt dosyasına yazılır (bilgisayardan adb ile alınabilir).
 */
class SelfTest(private val context: Context) {
    private val sensitive = listOf(
        "Gülizar", "TOPRAKLI", "12345678950", "Caferağa", "Moda Caddesi", "Mehmet Ali", "KARABULUT",
        "0532 123 45 67", "Ayşe Kaya", "05.03.1985", "2024/1234",
    )

    fun run(loadModel: () -> LocalLlm, status: (String) -> Unit): String {
        val r = StringBuilder()
        fun line(s: String) { r.append(s).append('\n') }
        fun <T> timed(label: String, block: () -> T): T {
            status(label)
            val t0 = System.nanoTime()
            val v = block()
            line("%-28s %6.1f sn".format(label, (System.nanoTime() - t0) / 1e9))
            return v
        }
        line("ÖZ TEST · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        val rt = Runtime.getRuntime()
        line("Uygulama belleği sınırı: ${rt.maxMemory() / 1024 / 1024} MB")
        line("")

        val bytes = context.assets.open("ornek-dilekce.pdf").use { it.readBytes() }
        val doc = timed("PDF metin çıkarma") { AndroidPdfExtractor().extract(bytes) }
        line("  ${doc.pageCount} sayfa, ${doc.text.length} karakter, OCR gerekli: ${doc.needsOcr}")

        val masked = timed("Maskeleme") { MaskingEngine().mask(doc.text) }
        val leaked = sensitive.filter { masked.maskedText.contains(it, ignoreCase = true) }
        line("  ${masked.vault.size} değer maskelendi; açıkta kalan: ${if (leaked.isEmpty()) "YOK ✓" else leaked.joinToString()}")

        val guard = OutboundGuard()
        val blocked = guard.check("Topraklı kira alacağı", masked.vault).isNotEmpty()
        val clean = guard.check("\"kira tespiti\" AND \"hak ve nesafet\"", masked.vault).isEmpty()
        line("  Sızıntı kapısı: kişisel sorgu engellendi=${blocked}, temiz sorgu geçti=${clean}")

        val llm = timed("Model yükleme") { loadModel() }

        var firstTokenAt = 0L
        val t0 = System.nanoTime()
        var chars = 0
        val summary = timed("Kısa özet") {
            Summarizer(object : LocalLlm {
                override fun generate(prompt: String) = llm.generate(prompt)
                override fun generate(prompt: String, maxOutputTokens: Int?, onPartial: (String) -> Unit): String =
                    llm.generate(prompt, maxOutputTokens) { p ->
                        if (firstTokenAt == 0L) firstTokenAt = System.nanoTime()
                        chars = p.length
                        onPartial(p)
                    }
            }).summarize(masked.maskedText, SummaryStyle.KISA) { status("Kısa özet yazılıyor… ${it.partial.length} karakter") }
        }
        val genSec = (System.nanoTime() - firstTokenAt) / 1e9
        line("  İlk kelimeye kadar (okuma): %.1f sn; yazma hızı ≈ %.1f token/sn (karakter/3,5 tahmini)".format((firstTokenAt - t0) / 1e9, chars / 3.5 / genSec))
        line("  Uydurma etiket/boşluk: ${PlaceholderCheck.problems(summary, masked.vault).ifEmpty { listOf("yok ✓") }.joinToString()}")
        line("  Özetin modelin gördüğü (maskeli) hâli:")
        summary.lines().forEach { line("    $it") }

        val input = PetitionInput(
            template = PetitionTemplates.byId("dava"),
            mahkeme = "İstanbul Anadolu 7. Asliye Hukuk Mahkemesi",
            bizim = listOf(Party("Gülizar Topraklı", "TCKN: 12345678950")),
            karsi = listOf(Party("Deniz Yapı Ltd. Şti.")),
            vekil = "Av. Mehmet Ali Karabulut",
            konu = "Kira alacağının tahsili",
            olaylar = "Müvekkil Gülizar Topraklı dairesini davalıya kiraya verdi. Davalı 2024 Mart'tan beri kira ödemiyor. Toplam alacak 50.000 TL.",
        )
        var draftPrompt = ""
        val draft = timed("Dilekçe taslağı") {
            PetitionDrafter(object : LocalLlm {
                override fun generate(prompt: String) = llm.generate(prompt)
                override fun generate(prompt: String, maxOutputTokens: Int?, onPartial: (String) -> Unit): String {
                    draftPrompt = prompt
                    return llm.generate(prompt, maxOutputTokens, onPartial)
                }
            }, maxOutputTokens = 900).draft(input, masked.vault) { status("Dilekçe yazılıyor… ${it.length} karakter") }
        }
        val promptLeaks = listOf("Gülizar", "Topraklı", "12345678950", "Karabulut").filter { draftPrompt.contains(it, ignoreCase = true) }
        line("  Modele giden istemde açık veri: ${if (promptLeaks.isEmpty()) "YOK ✓" else promptLeaks.joinToString()}")
        val facts = listOf("50.000", "2024").filter { !draft.text.contains(it) }
        line("  Anlatımdaki tutar ve tarih taslakta: ${if (facts.isEmpty()) "VAR ✓" else "EKSİK: " + facts.joinToString()}")
        line("  Uyarılar: ${draft.warnings.ifEmpty { listOf("yok") }.joinToString(" | ")}")
        line("  Taslağın maskeli gövdesi:")
        draft.maskedBody.lines().forEach { line("    $it") }
        line("")
        line("Bitti.")

        val out = File(context.getExternalFilesDir(null), "oz-test.txt")
        out.writeText(r.toString())
        return r.toString()
    }
}
