package tr.avukatasistan.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val MAHKEMELER = listOf("hepsi" to "Hepsi", "yargitay" to "Yargıtay", "danistay" to "Danıştay", "istinaf" to "İstinaf", "yerel" to "Yerel")

@Composable
fun CaseLawScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    if (st.serverUrl.isBlank()) {
        Section("Sunucu tanımlı değil") {
            Text("İçtihat araması yalnızca sizin Kendi Yargı sunucunuza yapılır. Önce Ayarlar'dan adresini girin.")
            Button(onClick = { vm.go(Screen.SETTINGS) }) { Text("Ayarlar") }
        }
        return
    }
    st.decisionText?.let { text ->
        Section("Karar metni") {
            Row {
                OutlinedButton(onClick = vm::closeDecision) { Text("Listeye dön") }
                TextButton(onClick = { copyToClipboard(context, "Karar", text) }) { Text("Kopyala") }
            }
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    var q by rememberSaveable { mutableStateOf("") }
    var mahkeme by rememberSaveable { mutableStateOf("hepsi") }
    val problem = remember(q, st.session.vault.size) { if (q.isBlank()) null else vm.checkQuery(q) }

    Section("Sorgu") {
        Text("Sorguya isim, T.C. no, adres, dosya numarası yazmayın. Telefon her sorguyu göndermeden önce denetler; kişisel veri görürse göndermez.")
        OutlinedTextField(
            value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Ör. \"kira tespiti\" AND \"hak ve nesafet\"") },
        )
        MAHKEMELER.chunked(3).forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                row.forEach { (k, ad) ->
                    Row(Modifier.selectable(selected = mahkeme == k, onClick = { mahkeme = k }), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = mahkeme == k, onClick = { mahkeme = k })
                        Text(ad)
                    }
                }
            }
        }
        problem?.let { WarningBox("Gönderilemez: $it") }
        Button(onClick = { vm.search(q, mahkeme) }, enabled = !busy && q.isNotBlank() && problem == null) { Text("Ara") }
        Text("Sunucu: ${st.serverUrl}", style = MaterialTheme.typography.bodySmall)
    }
    st.search?.let { r ->
        Section("Sonuçlar (${r.toplam} karar; ilk ${r.kararlar.size})") {
            r.kararlar.forEach { k ->
                Card(Modifier.fillMaxWidth().clickable(enabled = !busy) { vm.openDecision(k.documentId) }) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${k.daire} · ${k.tarih}", style = MaterialTheme.typography.titleSmall)
                        Text("E. ${k.esasNo}  K. ${k.kararNo}  (${k.tur})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
