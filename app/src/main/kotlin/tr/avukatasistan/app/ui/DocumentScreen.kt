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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tr.avukatasistan.workflow.SummaryStyle

/** Dosya sekmesi: belge aç, maskelemeyi gözden geçir, onayla ve özetle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentScreen(st: UiState, vm: AppViewModel) {
    val busy = st.busy != null
    val s = st.session
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openDocument) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Maskeleme kontrolü",
            if (s.hasDocument) s.docName else "Belge seçin",
            actions = { if (s.hasDocument) TextButton(onClick = { open.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Başka belge") } },
        )
        ScreenColumn {
            if (!s.hasDocument) {
                AppCard {
                    Text("Belge aç", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "PDF, Word (DOC/DOCX), UDF (UYAP), metin ya da fotoğraf (JPG/PNG). Taranmış sayfalar telefonda okunur. Kişisel veriler açılır açılmaz maskelenir.",
                        style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk,
                    )
                    PrimaryButton("Belge seç", { open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy, icon = Ikon.DosyaEkle)
                }
                return@ScreenColumn
            }
            s.warnings.forEach { Notice(it, Ton.DIKKAT) }

            var showReal by rememberSaveable { mutableStateOf(false) }
            Surface(shape = RoundedCornerShape(12.dp), color = Renk.Gri, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(4.dp)) {
                    Segment("Modelin gördüğü", !showReal, Modifier.weight(1f)) { showReal = false }
                    Segment("Gerçek metin", showReal, Modifier.weight(1f)) { showReal = true }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${s.vault.size} kişisel veri maskelendi", style = MaterialTheme.typography.titleSmall)
                // Başlıktaki sayı farklı değer sayısı; türlere göre dökümü de aynı şekilde (kasadaki etiketlerden) sayılır.
                // Önce geçiş sayısı gösteriliyordu: "18 kişisel veri" altında toplamı 22 tutan rozetler çıkıyordu.
                val turSayilari = remember(s.vault.size) {
                    s.vault.entries().keys.mapNotNull { etiket ->
                        val tag = etiket.trim('[', ']').substringBeforeLast('_')
                        tr.avukatasistan.mask.EntityType.entries.firstOrNull { it.tag == tag }
                    }.groupingBy { it }.eachCount()
                }
                if (turSayilari.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    turSayilari.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                        Text(
                            "${k.aciklama} ${v}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = Renk.Lacivert,
                            modifier = Modifier.background(Renk.LacivertAcik, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            var full by rememberSaveable(s.docName) { mutableStateOf(false) }
            val raw = if (showReal) s.originalText else s.maskedText
            val limit = if (full) 60_000 else 4_000
            val shown = raw.take(limit)
            val values = remember(s.vault.size) { s.vault.entries().values.toList() }
            val annotated = remember(shown, showReal, values) { if (showReal) highlightValues(shown, values) else highlightTags(shown) }
            AppCard {
                Text(annotated, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif))
                if (raw.length > limit) TextButton(onClick = { full = true }) { Text("Devamını göster (${raw.length} karakter)") }
            }

            var extra by rememberSaveable(s.docName) { mutableStateOf(s.extraNames) }
            AppCard {
                Text("Gözden kaçan isim, firma, yer", style = MaterialTheme.typography.titleSmall)
                Text("Virgülle ayırın: müvekkil, karşı taraf, tanık, şirket unvanı…", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                OutlinedTextField(
                    value = extra, onValueChange = { extra = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Ör. Necati Bey, ABC Yapı Ltd.") }, shape = RoundedCornerShape(12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Ekle ve maskele", { vm.remask(extra) }, enabled = !busy)
                    SecondaryButton("Model ile ek kontrol", vm::secondaryCheck, enabled = !busy)
                }
                SecondaryButton("Yazım denetimi (gerçek metin)", { vm.yazimBaslat(s.originalText, s.docName) }, enabled = !busy)
            }

            PrimaryButton(
                if (s.summaryMasked.isBlank()) "Onayla ve özetle" else "Özete git",
                {
                    if (s.summaryMasked.isBlank()) vm.summarize(SummaryStyle.DETAYLI)
                    vm.go(Screen.SUMMARY)
                },
                Modifier.fillMaxWidth(), enabled = !busy,
            )
            Text("Model yalnızca maskeli metni görür.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun Segment(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(9.dp),
        color = if (selected) Renk.Yuzey else androidx.compose.ui.graphics.Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) Renk.Murekkep else Renk.Soluk)
        }
    }
}
