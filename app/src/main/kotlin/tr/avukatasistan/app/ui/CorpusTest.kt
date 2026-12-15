package tr.avukatasistan.app.ui

import android.content.Context
import android.net.TrafficStats
import android.net.Uri
import android.os.Build
import android.os.Process
import tr.avukatasistan.app.docs.DocumentLoader
import tr.avukatasistan.audit.MaskAudit
import tr.avukatasistan.draft.Party
import tr.avukatasistan.draft.PetitionDrafter
import tr.avukatasistan.draft.PetitionInput
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.llm.LocalLlm
import tr.avukatasistan.llm.TextChunker
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.workflow.PlaceholderCheck
import tr.avukatasistan.workflow.Summarizer
import tr.avukatasistan.workflow.SummaryStyle
import java.io.File

/**
 * Belge testi (yalnızca UYDURMA belgelerle): bilgisayardan telefona kopyalanan test belgelerini
 * (testdata/sahte-belgeler) uygulamanın gerçek okuma yoluyla açar (PDF, DOCX, taranmış PDF → OCR),
 * maskeler ve bilinen hassas değerlerden açıkta kalan var mı ölçer. Ardından uzun belgeyi parça parça
 * özetler, dilekçe taslağı yazar ve test boyunca uygulamanın ağ trafiğini ölçer.
 *
 * Dosyalar: Android/data/tr.avukatasistan.app/files/test-corpus/  (NN-ad.pdf|docx + NN-ad.beklenen.tsv)
 * Rapor:    Android/data/tr.avukatasistan.app/files/korpus-test.txt
 * Başlatma: adb shell am start -n tr.avukatasistan.app/.MainActivity --ez korpusTest true
 */
class CorpusTest(private val context: Context) {

    fun run(loadModel: () -> LocalLlm, withModel: Boolean, status: (String) -> Unit): String {
        val r = StringBuilder()
        fun line(s: String = "") { r.append(s).append('\n') }
        val uid = Process.myUid()
        val tx0 = TrafficStats.getUidTxBytes(uid)
        val rx0 = TrafficStats.getUidRxBytes(uid)
        line("BELGE TESTİ (uydurma belgeler) · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        line()

        val dir = File(context.getExternalFilesDir(null), "test-corpus")
        val files = dir.listFiles().orEmpty().filter { it.extension.lowercase() in setOf("pdf", "docx", "doc", "udf", "jpg", "png") }.sortedBy { it.name }
        if (files.isEmpty()) {
            line("Test belgesi yok: ${dir.absolutePath}")
            return finish(r)
        }
        val loader = DocumentLoader(context)
        var total = 0
        var leaks = 0
        var over = 0
        var longText: String? = null
        var longVault: MaskingVault? = null
        var longExpected: List<MaskAudit.Expected> = emptyList()
        for (f in files) {
            val base = f.name.substringBeforeLast('.')
            val tsv = File(dir, "$base.beklenen.tsv")
            if (!tsv.exists()) continue
            status("Belge okunuyor: ${f.name}")
            val t0 = System.nanoTime()
            val loaded = runCatching { loader.load(Uri.fromFile(f)) { s -> status("${f.name}: $s") } }
            val readSec = (System.nanoTime() - t0) / 1e9
            val doc = loaded.getOrElse {
                line("${f.name}: OKUNAMADI (${it.javaClass.simpleName}: ${it.message})")
                leaks++
                return@getOrElse null
            } ?: continue
            val expected = MaskAudit.parseExpected(tsv.readText())
            val t1 = System.nanoTime()
            val masked = MaskingEngine().mask(doc.doc.text)
            val maskSec = (System.nanoTime() - t1) / 1e9
            // OCR'lı belgede okuma hatası olabilir: bir harf farkı da sızıntı sayılır.
            val rep = MaskAudit(fuzzy = doc.ocrPages > 0).audit(masked.maskedText, expected)
            total += rep.sensitive
            leaks += rep.leaks.size
            over += rep.overMasked.size
            line("%s  [%s, %d sayfa%s, %d karakter]".format(f.name, doc.doc.format, doc.doc.pageCount ?: 1,
                if (doc.ocrPages > 0) ", OCR ${doc.ocrPages} sayfa" else "", doc.doc.text.length))
            line("  okuma %.1f sn, maskeleme %.2f sn · %s".format(readSec, maskSec, rep.summary()))
            r.append(rep.details(showValues = true))
            if (longText == null || doc.doc.text.length > longText.length) {
                longText = masked.maskedText; longVault = masked.vault; longExpected = expected
            }
        }
        line()
        line("TOPLAM: $total hassas değer, $leaks kaçak, $over gereksiz maske ${if (leaks == 0) "✓" else "✗"}")

        val lt = longText
        val lv = longVault
        if (withModel && lt != null && lv != null) {
            line()
            val llm = timed(r, "Model yükleme", status) { loadModel() }
            val prompts = mutableListOf<String>()
            val spy = object : LocalLlm {
                override fun generate(prompt: String) = generate(prompt, null) {}
                override fun generate(prompt: String, maxOutputTokens: Int?, onPartial: (String) -> Unit): String {
                    prompts += prompt
                    return llm.generate(prompt, maxOutputTokens, onPartial)
                }
            }
            val chunks = TextChunker(maxTokens = 2400).chunk(lt).size
            line("Uzun belge: ${lt.length} karakter → $chunks parça (bağlam 4.096 token)")
            val summary = timed(r, "Uzun belge kısa özeti", status) {
                Summarizer(spy).summarize(lt, SummaryStyle.KISA) { p -> status("Özet: ${p.label} (${p.step}/${p.total}) ${p.partial.length} kr.") }
            }
            line("  modele giden istem sayısı: ${prompts.size}")
            val promptLeak = MaskAudit().audit(prompts.joinToString("\n"), longExpected)
            line("  modele giden istemlerde açık veri: ${if (promptLeak.leaks.isEmpty()) "YOK ✓" else promptLeak.leaks.joinToString { it.expected.value }}")
            line("  uydurma etiket/boşluk: ${PlaceholderCheck.problems(summary, lv).ifEmpty { listOf("yok ✓") }.joinToString()}")
            line("  özetin maskeli hâli:")
            summary.lines().forEach { line("    $it") }

            prompts.clear()
            val input = PetitionInput(
                template = PetitionTemplates.byId("dava"),
                mahkeme = "Kartal 3. Sulh Hukuk Mahkemesi",
                bizim = listOf(Party("Hatice Yılmaz"), Party("Mustafa Yılmaz")),
                karsi = listOf(Party("Osman Yılmaz")),
                vekil = "Av. Serdar Ekinci",
                konu = "Muris muvazaası nedeniyle tapu iptali ve tescil",
                // Davalının adı anlatımda bilerek yok: taslak yine de davalıyı anmalı.
                olaylar = "Muris 12.11.2022'de vefat etti. Ölümünden önce Kartal'daki iki taşınmazı satış gibi gösterip oğluna devretti. " +
                    "Tapuda bedel 150.000 TL gösterildi ama ödeme kaydı yok. Muris o dönemde ağır hastaydı.",
            )
            val draft = timed(r, "Dilekçe taslağı (davalı anlatımda yok)", status) {
                PetitionDrafter(spy, maxOutputTokens = 900).draft(input, MaskingVault()) { s -> status("Dilekçe yazılıyor… ${s.length} karakter") }
            }
            val pLeaks = listOf("Hatice", "Mustafa", "Osman", "Yılmaz", "Ekinci").filter { w -> prompts.any { it.contains(w, ignoreCase = true) } }
            line("  modele giden istemde açık veri: ${if (pLeaks.isEmpty()) "YOK ✓" else pLeaks.joinToString()}")
            val body = draft.text.substringAfter("AÇIKLAMALAR :").substringBefore("HUKUKİ NEDENLER")
            line("  davalı açıklamalarda anılıyor: ${if (body.contains("Osman Yılmaz")) "EVET ✓" else "HAYIR ✗"}")
            line("  150.000 TL taslakta: ${if (draft.text.contains("150.000")) "EVET ✓" else "HAYIR ✗"}")
            line("  uyarılar: ${draft.warnings.ifEmpty { listOf("yok") }.joinToString(" | ")}")
            line("  taslağın maskeli gövdesi:")
            draft.maskedBody.lines().forEach { line("    $it") }
        }

        line()
        val tx = TrafficStats.getUidTxBytes(uid) - tx0
        val rx = TrafficStats.getUidRxBytes(uid) - rx0
        line("AĞ: test boyunca uygulama $tx bayt gönderdi, $rx bayt aldı ${if (tx <= 0 && rx <= 0) "(hiç bağlantı yok ✓)" else "✗"}")
        return finish(r)
    }

    private fun <T> timed(r: StringBuilder, label: String, status: (String) -> Unit, block: () -> T): T {
        status(label)
        val t0 = System.nanoTime()
        val v = block()
        r.append("%-40s %6.1f sn\n".format(label, (System.nanoTime() - t0) / 1e9))
        return v
    }

    private fun finish(r: StringBuilder): String {
        r.append("\nBitti.\n")
        File(context.getExternalFilesDir(null), "korpus-test.txt").writeText(r.toString())
        return r.toString()
    }
}
