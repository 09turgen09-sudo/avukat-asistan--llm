package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tr.avukatasistan.draft.Bicim
import tr.avukatasistan.draft.Party
import tr.avukatasistan.draft.PetitionInput
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.export.DocxWriter

/** Yeni hukuki belge: 1) şablon (yargı kolu → grup → ürün), 2) kim yazsın ve bilgiler, 3) taslak. */
@Composable
fun DraftScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    var templateId by rememberSaveable { mutableStateOf("hukuk-dava") }
    var step by rememberSaveable { mutableIntStateOf(if (st.draft != null) 3 else 1) }
    val t = PetitionTemplates.byId(templateId)

    val draftText = st.draft?.text.orEmpty()
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX_MIME)) { uri ->
        uri?.let { writeToUri(context, it, DocxWriter.write(draftText)) }
    }
    val saveUdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UDF_MIME)) { uri ->
        uri?.let { writeToUri(context, it, tr.avukatasistan.export.UdfWriter.write(draftText)) }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Yeni hukuki belge",
            when (step) { 1 -> "1/3 · Ne yazılacak?"; 2 -> "2/3 · ${t.ad}"; else -> "3/3 · Taslak" },
            onBack = if (step > 1) ({ step -= 1 }) else null,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..3).forEach { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i <= step) Renk.Lacivert else Renk.CizgiKoyu, RoundedCornerShape(2.dp))) }
        }
        when (step) {
            // ScreenColumn tüm yüksekliği kaplıyor: kendi ağırlıklı kutusunda olmazsa alttaki "Devam" düğmesi
            // ekranın dışında kalıyordu (telefon testinde 1. adımdan ilerlenemiyordu).
            1 -> Column(Modifier.weight(1f)) {
                Column(Modifier.weight(1f)) {
                    ScreenColumn {
                        TemplateBrowser(templateId, { templateId = it.id })
                    }
                }
                Footer { PrimaryButton("Devam: ${t.ad}", { step = 2 }, Modifier.fillMaxWidth()) }
            }
            2 -> FormStep(st, vm, templateId) { step = 3 }
            else -> ScreenColumn {
                val d = st.draft
                if (d == null) {
                    Text(if (busy) "Taslak yazılıyor; yukarıda akışı görebilirsiniz." else "Henüz taslak yok.", style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk)
                    SecondaryButton("Bilgilere dön", { step = 2 })
                    return@ScreenColumn
                }
                d.warnings.forEach { Notice(it, Ton.DIKKAT) }
                Notice("Bu bir taslaktır. Olguları, tarihleri ve kanun maddelerini kontrol etmeden kullanmayın.", Ton.BILGI)
                OutlinedTextField(
                    value = d.text, onValueChange = vm::updateDraftText, modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
                    shape = RoundedCornerShape(14.dp), textStyle = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Kopyala", { copyToClipboard(context, "Belge", d.text) }, icon = Ikon.Kopyala)
                    PrimaryButton("Word", { saveDocx.launch("${t.id}.docx") }, Modifier.weight(1f), icon = Ikon.Kaydet)
                    PrimaryButton("UDF", { saveUdf.launch("${t.id}.udf") }, Modifier.weight(1f), icon = Ikon.Kaydet)
                }
                SecondaryButton("Yazım denetimi", { vm.yazimBaslat(d.text, t.ad, taslagaYaz = true) }, enabled = !busy)
            }
        }
    }
}

@Composable
private fun Footer(content: @Composable () -> Unit) {
    Surface(color = Renk.Yuzey, border = BorderStroke(1.dp, Renk.Cizgi), modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { content() }
    }
}

@Composable
private fun FormStep(st: UiState, vm: AppViewModel, templateId: String, onDrafted: () -> Unit) {
    val busy = st.busy != null
    val t = PetitionTemplates.byId(templateId)
    val dilekce = t.bicim == Bicim.DILEKCE
    var claude by rememberSaveable { mutableStateOf(false) }
    var mahkeme by rememberSaveable(templateId) { mutableStateOf("") }
    var dosyaNo by rememberSaveable { mutableStateOf("") }
    var bizimAd by rememberSaveable { mutableStateOf("") }
    var bizimEk by rememberSaveable { mutableStateOf("") }
    var karsiAd by rememberSaveable { mutableStateOf("") }
    var karsiEk by rememberSaveable { mutableStateOf("") }
    var vekil by rememberSaveable { mutableStateOf("") }
    var konu by rememberSaveable(templateId) { mutableStateOf("") }
    var olaylar by rememberSaveable { mutableStateOf("") }
    val hasSummary = st.session.summaryMasked.isNotBlank()
    var useSummary by rememberSaveable { mutableStateOf(true) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            ScreenColumn {
                SectionLabel("Kim yazsın?")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    YazarKart("Telefonda", "Gemma hızlı taslak · internetsiz · 1-3 dk", !claude, Modifier.weight(1f)) { claude = false }
                    YazarKart("Claude ile", "Maskeli devir notu + skill · içtihatlı tam metin", claude, Modifier.weight(1f)) { claude = true }
                }
                if (claude) {
                    if (st.session.hasDocument) {
                        Notice("Açık dosyanın maskeli devir notu hazırlanır; \"${t.ad}\" ürünü seçili gelir. Claude ${t.skill} skill'i ile yazar.", Ton.BILGI)
                    } else {
                        Notice("Claude ile hazırlamak için önce dosyayı açın: devir notu belgeden çıkarılır.", Ton.DIKKAT) {
                            SecondaryButton("Belge aç", { vm.go(Screen.DOCUMENT) })
                        }
                    }
                    return@ScreenColumn
                }
                AppCard {
                    if (dilekce) {
                        Field(mahkeme, { mahkeme = it }, "Makam (ör. ${t.mahkemeOrnek})")
                        if (t.dosyaNoGerekli) Field(dosyaNo, { dosyaNo = it }, "Dosya no (ör. 2025/123 Esas)")
                        Field(bizimAd, { bizimAd = it }, "${t.bizimRol.lowercase(TR).replaceFirstChar { it.titlecase(TR) }} adı soyadı / unvanı")
                        Field(bizimEk, { bizimEk = it }, "T.C. no, adres (yalnızca başlığa yazılır)")
                        Field(vekil, { vekil = it }, "Vekil (Av. Ad Soyad)")
                        if (t.karsiRol.isNotBlank()) {
                            Field(karsiAd, { karsiAd = it }, "${t.karsiRol.lowercase(TR).replaceFirstChar { it.titlecase(TR) }} adı / unvanı")
                            Field(karsiEk, { karsiEk = it }, "Adres vb. (yalnızca başlığa yazılır)")
                        }
                    } else {
                        Field(bizimAd, { bizimAd = it }, "İlgili kişi / şirket (müvekkil)")
                        Field(vekil, { vekil = it }, "Hazırlayan (Av. Ad Soyad)")
                    }
                    Field(konu, { konu = it }, "Konu (ör. ${t.konuOrnek})")
                    OutlinedTextField(
                        value = olaylar, onValueChange = { olaylar = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                        label = { Text(if (dilekce) "Olaylar ve talepler (kendi cümlelerinizle)" else "Soru, olgular ve beklenen sonuç") },
                        shape = RoundedCornerShape(12.dp),
                    )
                    if (hasSummary) Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useSummary, onCheckedChange = { useSummary = it })
                        Text("Açık dosyanın özetini kullan (${st.session.docName})", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "İsimler ve anlatım modele gitmeden telefonda maskelenir. Başlık (makam, taraflar, adresler) modele hiç verilmez.",
                        style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    )
                }
            }
        }
        Footer {
            if (claude) {
                PrimaryButton("Claude için hazırla", { vm.prepareForClaude(templateId) }, Modifier.fillMaxWidth(), enabled = st.session.hasDocument && !busy, icon = Ikon.Paylas)
            } else {
                val ready = bizimAd.isNotBlank() && olaylar.isNotBlank() && (!dilekce || mahkeme.isNotBlank())
                PrimaryButton(
                    "Taslak oluştur", {
                        vm.draft(
                            PetitionInput(
                                template = t,
                                mahkeme = mahkeme,
                                dosyaNo = if (t.dosyaNoGerekli || !dilekce) dosyaNo else "",
                                bizim = listOf(Party(bizimAd, bizimEk)),
                                karsi = if (karsiAd.isBlank() || t.karsiRol.isBlank()) emptyList() else listOf(Party(karsiAd, karsiEk)),
                                vekil = vekil.trim(),
                                konu = konu.ifBlank { t.konuOrnek },
                                olaylar = olaylar,
                                belgeOzetiMaskeli = if (hasSummary && useSummary) st.session.summaryMasked else "",
                            ),
                        )
                        onDrafted()
                    },
                    Modifier.fillMaxWidth(), enabled = !busy && ready,
                )
            }
        }
    }
}

@Composable
private fun YazarKart(title: String, sub: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(14.dp), color = Renk.Yuzey,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Renk.Lacivert else Renk.CizgiKoyu),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, shape = RoundedCornerShape(12.dp))
}
