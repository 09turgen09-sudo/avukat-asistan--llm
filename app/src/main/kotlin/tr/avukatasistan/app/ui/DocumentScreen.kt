package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import tr.avukatasistan.export.DocxWriter
import tr.avukatasistan.workflow.SummaryStyle

private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

@Composable
fun DocumentScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    val s = st.session
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openDocument) }
    val summaryText = if (s.summaryMasked.isBlank()) "" else s.vault.unmask(s.summaryMasked)
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX_MIME)) { uri ->
        uri?.let { writeToUri(context, it, DocxWriter.write(summaryText)) }
    }

    Section("1. Belgeyi seç") {
        Text("PDF, Word (DOC/DOCX), UDF (UYAP), metin ya da fotoğraf (JPG/PNG). Taranmış sayfalar telefonda OCR ile okunur.")
        Button(onClick = { open.launch(arrayOf("*/*")) }, enabled = !busy) { Text(if (s.hasDocument) "Başka belge aç" else "Belge aç") }
        if (s.hasDocument) Text(s.docName, style = MaterialTheme.typography.bodyLarge)
        s.warnings.forEach { WarningBox(it) }
    }
    if (!s.hasDocument) return

    var extra by rememberSaveable(s.docName) { mutableStateOf(s.extraNames) }
    var showReal by rememberSaveable { mutableStateOf(false) }
    Section("2. Maskeleme (KVKK)") {
        Text(
            if (st.maskCounts.isEmpty()) "${s.vault.size} farklı kişisel veri maskelendi."
            else st.maskCounts.entries.joinToString(" · ") { "${it.key.aciklama}: ${it.value}" },
        )
        OutlinedTextField(
            value = extra, onValueChange = { extra = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Ek isimler (virgülle): müvekkil, karşı taraf, tanık…") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.remask(extra) }, enabled = !busy) { Text("Yeniden maskele") }
            OutlinedButton(onClick = vm::secondaryCheck, enabled = !busy) { Text("Model ile ek kontrol") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = showReal, onCheckedChange = { showReal = it })
            Text(if (showReal) "  Gerçek metin gösteriliyor" else "  Modelin gördüğü maskeli metin")
        }
        val shown = if (showReal) s.originalText else s.maskedText
        Text(shown.take(4000) + if (shown.length > 4000) "\n…(${shown.length} karakter)" else "", style = MaterialTheme.typography.bodySmall)
    }

    Section("3. Özet (telefondaki model)") {
        Text("Model yalnızca maskeli metni görür. Uzun belgeler bölümlere ayrılır; A33'te sayfa başına yaklaşık 30-60 sn sürer.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.summarize(SummaryStyle.KISA) }, enabled = !busy) { Text("Kısa özet") }
            Button(onClick = { vm.summarize(SummaryStyle.DETAYLI) }, enabled = !busy) { Text("Ayrıntılı özet") }
        }
        if (summaryText.isNotBlank()) {
            Text(summaryText, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copyToClipboard(context, "Özet", summaryText) }) { Text("Kopyala") }
                OutlinedButton(onClick = { saveDocx.launch("ozet.docx") }) { Text("DOCX kaydet") }
                OutlinedButton(onClick = { vm.go(Screen.DRAFT) }) { Text("Dilekçeye geç") }
            }
        }
    }
}
