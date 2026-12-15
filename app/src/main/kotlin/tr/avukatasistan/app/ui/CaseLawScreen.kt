package tr.avukatasistan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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

/** İçtihat araması: yalnızca kullanıcının kendi Kendi Yargı sunucusuna, kişisel veri denetiminden geçmiş sorgu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaseLawScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    Column(Modifier.fillMaxSize()) {
        val decision = st.decisionText
        if (decision != null) {
            ScreenHeader("Karar metni", null, onBack = vm::closeDecision) {
                androidx.compose.material3.TextButton(onClick = { copyToClipboard(context, "Karar", decision) }) { Text("Kopyala") }
            }
            ScreenColumn {
                AppCard { Text(decision, style = MaterialTheme.typography.bodyMedium) }
            }
            return@Column
        }
        ScreenHeader("İçtihat ara", "Yalnızca sizin Kendi Yargı sunucunuza · HTTPS")
        ScreenColumn {
            if (st.serverUrl.isBlank()) {
                Notice("İçtihat araması yalnızca sizin Kendi Yargı sunucunuza yapılır. Önce Ayarlar'dan adresini girin.", Ton.BILGI) {
                    SecondaryButton("Ayarlar", { vm.go(Screen.SETTINGS) })
                }
                return@ScreenColumn
            }
            var q by rememberSaveable { mutableStateOf("") }
            var mahkeme by rememberSaveable { mutableStateOf("hepsi") }
            val problem = remember(q, st.session.vault.size) { if (q.isBlank()) null else vm.checkQuery(q) }

            OutlinedTextField(
                value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Ör. \"kira tespiti\" AND \"hak ve nesafet\"") },
                leadingIcon = { Icon(Ikon.Ara, null, Modifier.size(20.dp)) }, shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Renk.Yuzey, focusedContainerColor = Renk.Yuzey),
            )
            when {
                q.isBlank() -> Text("Sorguya isim, T.C. no, adres, dosya numarası yazmayın. Telefon her sorguyu göndermeden önce denetler.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                problem != null -> Notice("Gönderilemez: $problem", Ton.TEHLIKE)
                else -> Notice("Sorgu temiz: kişisel veri yok, gönderilebilir", Ton.IYI)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MAHKEMELER.forEach { (k, ad) -> ChoiceChip(ad, mahkeme == k) { mahkeme = k } }
            }
            PrimaryButton("Ara", { vm.search(q, mahkeme) }, Modifier.fillMaxWidth(), enabled = !busy && q.isNotBlank() && problem == null, icon = Ikon.Ara)

            st.search?.let { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sonuçlar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("${r.toplam} karar · ilk ${r.kararlar.size}", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                }
                r.kararlar.forEach { k ->
                    AppCard(onClick = { if (!busy) vm.openDecision(k.documentId) }) {
                        Row {
                            Text(k.daire, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(k.tarih, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                        }
                        Text("E. ${k.esasNo} · K. ${k.kararNo} · ${k.tur}", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                        Text("Metni aç ›", style = MaterialTheme.typography.bodyMedium, color = Renk.Lacivert)
                    }
                }
            }
            Text("Sunucu: ${st.serverUrl}", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
        }
    }
}
