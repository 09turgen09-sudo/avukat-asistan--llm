package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import tr.avukatasistan.draft.Party
import tr.avukatasistan.draft.PetitionInput
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.export.DocxWriter

@Composable
fun DraftScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    var templateId by rememberSaveable { mutableStateOf(PetitionTemplates.all.first().id) }
    val t = PetitionTemplates.byId(templateId)
    var mahkeme by rememberSaveable { mutableStateOf("") }
    var dosyaNo by rememberSaveable { mutableStateOf("") }
    var bizimAd by rememberSaveable { mutableStateOf("") }
    var bizimEk by rememberSaveable { mutableStateOf("") }
    var karsiAd by rememberSaveable { mutableStateOf("") }
    var karsiEk by rememberSaveable { mutableStateOf("") }
    var vekil by rememberSaveable { mutableStateOf("") }
    var konu by rememberSaveable { mutableStateOf("") }
    var olaylar by rememberSaveable { mutableStateOf("") }
    val hasSummary = st.session.summaryMasked.isNotBlank()
    var useSummary by rememberSaveable { mutableStateOf(true) }

    val draftText = st.draft?.text.orEmpty()
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) { uri ->
        uri?.let { writeToUri(context, it, DocxWriter.write(draftText)) }
    }

    Section("Şablon") {
        PetitionTemplates.all.forEach { tp ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = tp.id == templateId, onClick = { templateId = tp.id }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = tp.id == templateId, onClick = { templateId = tp.id })
                Text(tp.ad)
            }
        }
    }
    Section("Bilgiler") {
        Field(mahkeme, { mahkeme = it }, "Mahkeme / daire (ör. ${t.mahkemeOrnek})")
        if (t.dosyaNoGerekli) Field(dosyaNo, { dosyaNo = it }, "Dosya no (ör. 2025/123 Esas)")
        Field(bizimAd, { bizimAd = it }, "${t.bizimRol} adı soyadı / unvanı")
        Field(bizimEk, { bizimEk = it }, "${t.bizimRol} T.C. no, adres (yalnızca başlığa yazılır)")
        Field(vekil, { vekil = it }, "Vekil (Av. Ad Soyad)")
        Field(karsiAd, { karsiAd = it }, "${t.karsiRol} adı soyadı / unvanı")
        Field(karsiEk, { karsiEk = it }, "${t.karsiRol} adres vb. (yalnızca başlığa yazılır)")
        Field(konu, { konu = it }, "Konu (ör. ${t.konuOrnek})")
        OutlinedTextField(
            value = olaylar, onValueChange = { olaylar = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            label = { Text("Olaylar ve talepler (kendi cümlelerinizle)") },
        )
        if (hasSummary) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = useSummary, onCheckedChange = { useSummary = it })
            Text("Açık belgenin özetini kullan (${st.session.docName})")
        }
        Text(
            "İsimler ve anlatım, modele gitmeden önce telefonda maskelenir. Başlık (mahkeme, taraflar, adresler) modele hiç verilmez.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            enabled = !busy && mahkeme.isNotBlank() && bizimAd.isNotBlank() && olaylar.isNotBlank(),
            onClick = {
                vm.draft(
                    PetitionInput(
                        template = t,
                        mahkeme = mahkeme,
                        dosyaNo = if (t.dosyaNoGerekli) dosyaNo else "",
                        bizim = listOf(Party(bizimAd, bizimEk)),
                        karsi = if (karsiAd.isBlank()) emptyList() else listOf(Party(karsiAd, karsiEk)),
                        vekil = vekil.trim(),
                        konu = konu.ifBlank { t.konuOrnek },
                        olaylar = olaylar,
                        belgeOzetiMaskeli = if (hasSummary && useSummary) st.session.summaryMasked else "",
                    ),
                )
            },
        ) { Text("Taslak oluştur") }
    }
    st.draft?.let { d ->
        Section("Taslak (düzenleyebilirsiniz)") {
            d.warnings.forEach { WarningBox(it) }
            WarningBox("Bu bir taslaktır. Olguları, tarihleri ve kanun maddelerini kontrol etmeden kullanmayın.")
            OutlinedTextField(value = d.text, onValueChange = vm::updateDraftText, modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copyToClipboard(context, "Dilekçe", d.text) }) { Text("Kopyala") }
                OutlinedButton(onClick = { saveDocx.launch("dilekce.docx") }) { Text("DOCX kaydet") }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) })
}
