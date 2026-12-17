package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.export.DocxWriter
import tr.avukatasistan.handoff.Sifat
import tr.avukatasistan.workflow.SummaryStyle

/**
 * Özet ve Claude'a devir: telefondaki özet, Claude için maskeli devir notu (ürün seçimi, taraflar, avukat notu),
 * paylaşma ve Claude'un cevabını gerçek isimlerle geri açma. Telefondan yalnızca sızıntı kontrolünden geçmiş
 * MASKELİ not çıkar, o da yalnızca avukat paylaşırsa.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    val s = st.session
    // Model kısa özette "**kalın**" yazabiliyor; ekranda ve Word/UDF çıktısında yıldızlar görünmesin.
    val summaryText = if (s.summaryMasked.isBlank()) "" else temizOzet(s.vault.unmask(s.summaryMasked))
    var docxText by remember { mutableStateOf("") }
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX_MIME)) { uri ->
        uri?.let { writeToUri(context, it, DocxWriter.write(docxText)) }
    }
    val saveUdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UDF_MIME)) { uri ->
        uri?.let { writeToUri(context, it, tr.avukatasistan.export.UdfWriter.write(docxText)) }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Dosya özeti", if (s.hasDocument) "${s.docName} · maskeli" else null, onBack = { vm.go(Screen.DOCUMENT) }) {
            if (s.devirNotu.isNotBlank()) Row(Modifier.padding(end = 8.dp)) { Pill("Claude'a hazır", Ton.IYI) }
        }
        ScreenColumn {
            if (!s.hasDocument) {
                Notice("Önce bir belge açın.", Ton.BILGI) { SecondaryButton("Belge aç", { vm.go(Screen.DOCUMENT) }) }
                return@ScreenColumn
            }

            // ── Telefondaki özet ──
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Özet (telefondaki model)", Modifier.weight(1f))
                    if (summaryText.isNotBlank()) {
                        TextButton(onClick = { vm.summarize(SummaryStyle.KISA) }, enabled = !busy) { Text("Kısa") }
                        TextButton(onClick = { vm.summarize(SummaryStyle.DETAYLI) }, enabled = !busy) { Text("Ayrıntılı") }
                    }
                }
                if (summaryText.isBlank()) {
                    Text("Uzun belgeler bölümlere ayrılır; A33'te sayfa başına yaklaşık 30-60 sn sürer.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Ayrıntılı özet", { vm.summarize(SummaryStyle.DETAYLI) }, Modifier.weight(1f), enabled = !busy)
                        SecondaryButton("Kısa özet", { vm.summarize(SummaryStyle.KISA) }, enabled = !busy)
                    }
                } else {
                    Text(summaryText, style = MaterialTheme.typography.bodyMedium)
                    // Uzun belgede birleştirilmiş özet ayrıntı kaybedebilir; bölüm özetleri de kopyalanır ve kaydedilir.
                    val bolumler = s.bolumOzetleri.map { b -> temizOzet(s.vault.unmask(b.bas)) to temizOzet(s.vault.unmask(b.ozet)) }
                    val tamMetin = if (bolumler.isEmpty()) summaryText else summaryText + "\n\nBÖLÜM ÖZETLERİ (ayrıntılar)\n" +
                        bolumler.mapIndexed { i, (bas, ozet) -> "\nBölüm ${i + 1}/${bolumler.size} (başlangıç: \"$bas\")\n$ozet" }.joinToString("\n")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Kopyala", { copyToClipboard(context, "Özet", tamMetin) }, icon = Ikon.Kopyala)
                        SecondaryButton("Word", { docxText = tamMetin; saveDocx.launch("ozet.docx") }, icon = Ikon.Kaydet)
                        SecondaryButton("UDF", { docxText = tamMetin; saveUdf.launch("ozet.udf") }, icon = Ikon.Kaydet)
                    }
                    if (bolumler.isNotEmpty()) {
                        var acik by rememberSaveable(s.docName, bolumler.size) { mutableStateOf(false) }
                        HorizontalDivider(color = Renk.Cizgi)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Bölüm özetleri (${bolumler.size})", style = MaterialTheme.typography.titleSmall)
                                Text("Belge ${bolumler.size} bölümde okundu. Birleştirmede atlanan ayrıntılar burada.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                            }
                            TextButton(onClick = { acik = !acik }) { Text(if (acik) "Gizle" else "Göster") }
                        }
                        if (acik) bolumler.forEachIndexed { i, (bas, ozet) ->
                            Column(
                                Modifier.fillMaxWidth().background(Renk.Zemin, RoundedCornerShape(10.dp)).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Bölüm ${i + 1}/${bolumler.size}", style = MaterialTheme.typography.titleSmall, color = Renk.Lacivert)
                                Text("Başlangıç: \"$bas\"", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                                Text(ozet, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // ── Claude'a devir ──
            var templateId by rememberSaveable { mutableStateOf(st.handoffTemplateId ?: "hukuk-dava") }
            LaunchedEffect(st.handoffTemplateId) { st.handoffTemplateId?.let { templateId = it } }
            var picking by remember { mutableStateOf(false) }
            val t = PetitionTemplates.byId(templateId)
            val parties = remember(s.vault.size) { vm.taraflar() }
            var muvekkil by rememberSaveable(s.docName) { mutableStateOf<String?>(null) }
            var sifat by rememberSaveable(s.docName) { mutableStateOf<Sifat?>(null) }
            var karsi by rememberSaveable(s.docName) { mutableStateOf(listOf<String>()) }
            var not by rememberSaveable(s.docName) { mutableStateOf("") }

            Surface(shape = RoundedCornerShape(16.dp), color = Renk.Lacivert, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("Claude'da hazırlanacak", color = Color(0xFFC9D6E8))
                    Surface(onClick = { picking = true }, shape = RoundedCornerShape(12.dp), color = Color(0x24FFFFFF)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.ad, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                Text("${t.kol.kisaAd()} · ${t.dayanak.ifBlank { t.altGrup }}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6E8))
                            }
                            Text("Değiştir", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFFE9D9B4))
                        }
                    }
                    Text("Claude skill'i: ${t.skill}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6E8))
                }
            }
            if (picking) TemplatePickerDialog(templateId, { picking = false }) { templateId = it.id; picking = false }

            AppCard {
                SectionLabel("Taraflar ve not")
                if (parties.isEmpty()) {
                    Text("Belgede kişi ya da şirket adı bulunmadı. Gerekirse Dosya ekranından ek isim girin.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                } else {
                    Text("Müvekkil", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        parties.forEach { (tag, real) -> ChoiceChip(real, muvekkil == tag) { muvekkil = if (muvekkil == tag) null else tag; karsi = karsi - tag } }
                    }
                    Text("Müvekkilin sıfatı", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Sifat.entries.forEach { f -> ChoiceChip(f.ad, sifat == f) { sifat = if (sifat == f) null else f } }
                    }
                    Text("Karşı taraf", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        parties.filter { it.first != muvekkil }.forEach { (tag, real) ->
                            ChoiceChip(real, tag in karsi) { karsi = if (tag in karsi) karsi - tag else karsi + tag }
                        }
                    }
                }
                OutlinedTextField(
                    value = not, onValueChange = { not = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    label = { Text("Avukatın notu (Claude'a talimat)") },
                    placeholder = { Text("Ör. Bilirkişi raporuna itiraz edilecek; hak ve nesafet indirimini eleştir.") },
                    shape = RoundedCornerShape(12.dp),
                )
                Text("İsimler ekranda gerçek görünür; Claude'a etiketle ([KISI_1]) gider. Not da aynı kasayla maskelenir.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                PrimaryButton(
                    if (s.devirNotu.isBlank()) "Devir notunu hazırla" else "Devir notunu yeniden hazırla",
                    { vm.devirNotuHazirla(t, muvekkil, sifat, karsi, not) },
                    Modifier.fillMaxWidth(), enabled = !busy,
                )
                if (st.buyukAnahtarVar) {
                    SecondaryButton("Tek tuşla hazırla: not + büyük model", { vm.buyukTekTusla(t, muvekkil, sifat, karsi, not) }, Modifier.fillMaxWidth(), enabled = !busy)
                    Text("Gemma devir notunu hazırlar, ardından gidecek maskeli metni görüp onaylarsınız; ${t.ad} büyük modelle yazılır.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                }
            }

            val devir = st.devir
            val notMetni = devir?.metin ?: s.devirNotu
            if (notMetni.isNotBlank()) {
                val gonderilebilir = devir?.gonderilebilir ?: true
                AppCard {
                    SectionLabel("Claude'a gidecek metin (maskeli)")
                    if (gonderilebilir) Notice("Sızıntı kontrolü geçti: metinde açık kişisel veri yok.", Ton.IYI)
                    else Notice("GÖNDERİLEMEZ: ${devir?.sizintilar?.size ?: 0} olası kişisel veri bulundu (${devir?.sizintilar?.take(3)?.joinToString().orEmpty()}). Dosya ekranında ek isimleri girip yeniden maskeleyin.", Ton.TEHLIKE)
                    devir?.uyarilar?.forEach { Notice(it, Ton.DIKKAT) }
                    Text(
                        highlightTags(notMetni.take(12_000)),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp),
                        modifier = Modifier.background(Renk.Zemin, RoundedCornerShape(10.dp)).padding(10.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SecondaryButton("Kopyala", {
                            vm.checkedForShare(notMetni)?.let { copyToClipboard(context, "Claude devir notu", it) }
                        }, enabled = gonderilebilir, icon = Ikon.Kopyala)
                        PrimaryButton("Claude'a gönder", {
                            vm.checkedForShare(notMetni)?.let { shareText(context, "Claude'a gönder", it) }
                        }, Modifier.weight(1f), enabled = gonderilebilir, icon = Ikon.Paylas)
                    }
                    if (st.buyukAnahtarVar) SecondaryButton("Büyük modelle hazırla (${st.buyukModelAdi.substringAfter('/')})", vm::buyukUrunHazirla, enabled = gonderilebilir && st.busy == null)
                    Text("Paylaşım menüsünden Claude uygulamasını seçin. Gerçek isimler telefonda kalır.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                }
            }

            // ── Claude'un cevabı ──
            // Son ürün oturumda saklı: ekrana dönünce yeniden görünür.
            var cevap by rememberSaveable(s.docName) { mutableStateOf(s.urunMetni) }
            var acik by remember { mutableStateOf(if (s.urunMetni.isNotBlank()) vm.claudeCevabiniAc(s.urunMetni) else null) }
            // Büyük modelin ürettiği ürün buraya konur ve hemen gerçek isimlerle açılır.
            LaunchedEffect(st.buyukUrun) { st.buyukUrun?.let { cevap = it; acik = vm.claudeCevabiniAc(it); vm.buyukUrunAlindi() } }
            AppCard {
                SectionLabel("Claude'un cevabı")
                Text("Claude'un yazdığı metni buraya yapıştırın; etiketler telefonda gerçek isimlerle değiştirilir.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                OutlinedTextField(
                    value = cevap, onValueChange = { cevap = it; acik = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text("Claude'un cevabını yapıştırın") }, shape = RoundedCornerShape(12.dp),
                )
                SecondaryButton("Gerçek isimlerle aç", { acik = vm.claudeCevabiniAc(cevap); vm.urunKaydet(cevap) }, enabled = cevap.isNotBlank())
                acik?.let { (metin, bilinmeyen) ->
                    if (bilinmeyen.isNotEmpty()) Notice("Kasada karşılığı olmayan etiketler var (Claude uydurmuş olabilir): ${bilinmeyen.joinToString()}", Ton.DIKKAT)
                    Text(metin, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Kopyala", { copyToClipboard(context, "Belge", metin) }, icon = Ikon.Kopyala)
                        SecondaryButton("Word", { docxText = metin; saveDocx.launch("${t.id}.docx") }, icon = Ikon.Kaydet)
                        SecondaryButton("UDF", { docxText = metin; saveUdf.launch("${t.id}.udf") }, icon = Ikon.Kaydet)
                    }
                    SecondaryButton("Yazım denetimi", { vm.yazimBaslat(metin, "Claude cevabı") }, enabled = !busy)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ikon.Kalkan, null, Modifier.size(14.dp), tint = Renk.Soluk)
                Text("Telefondan yalnızca siz paylaşırsanız ve yalnızca maskeli metin çıkar.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
            }
        }
    }
}

/** Model "**kalın**" ve "* madde" yazabiliyor; ekranda ve Word/UDF çıktısında yıldızlar görünmesin. */
private fun temizOzet(t: String) = t.replace("**", "").replace(Regex("(?m)^\\* "), "• ")
