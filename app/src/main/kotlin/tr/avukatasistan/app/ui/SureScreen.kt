package tr.avukatasistan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tr.avukatasistan.sure.SureHesaplayici
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val GIRIS = DateTimeFormatter.ofPattern("d.M.uuuu")

/** Usul süresi hesaplayıcı: tamamen telefonda, kesin kurallarla (dil modeli kullanılmaz). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SureScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var turId by rememberSaveable { mutableStateOf(SureHesaplayici.TURLER.first().id) }
    var tarihMetni by rememberSaveable { mutableStateOf("") }
    var tatileTabi by rememberSaveable { mutableStateOf(true) }
    val tur = SureHesaplayici.TURLER.first { it.id == turId }
    val tarih = remember(tarihMetni) { runCatching { LocalDate.parse(tarihMetni.trim(), GIRIS) }.getOrNull() }
    val sonuc = remember(tur, tarih, tatileTabi) { tarih?.let { SureHesaplayici.hesapla(tur, it, tatileTabi) } }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Süre hesapla", "Kanundaki kurallarla · telefonda", onBack = { vm.go(Screen.HOME) })
        ScreenColumn {
            Text("Süre türü", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SureHesaplayici.TURLER.forEach { t -> ChoiceChip(t.ad, t.id == turId) { turId = t.id } }
            }
            Text("${tur.miktar} ${when (tur.birim) { SureHesaplayici.Birim.GUN -> "gün"; SureHesaplayici.Birim.HAFTA -> "hafta"; SureHesaplayici.Birim.AY -> "ay" }} · ${tur.dayanak}",
                style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)

            OutlinedTextField(
                value = tarihMetni, onValueChange = { v -> tarihMetni = v.filter { it.isDigit() || it == '.' }.take(10) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tur.baslangic) }, placeholder = { Text("gg.aa.yyyy") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = tarihMetni.isNotBlank() && tarih == null,
                trailingIcon = { TextButton(onClick = { tarihMetni = LocalDate.now().format(GIRIS) }) { Text("Bugün") } },
            )
            if (tur.rejim == SureHesaplayici.Rejim.HMK || tur.rejim == SureHesaplayici.Rejim.CMK || tur.rejim == SureHesaplayici.Rejim.IYUK) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Adli tatile tabi iş", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            when (tur.rejim) {
                                SureHesaplayici.Rejim.CMK -> "Tutuklu işlerde kapatın"
                                SureHesaplayici.Rejim.IYUK -> "Tek idare/vergi mahkemesi olan yerlerde ara verme yoktur (İYUK 61)"
                                else -> "İşçinin açtığı davalar, nafaka, tedbir gibi HMK 103 işlerinde kapatın"
                            },
                            style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                        )
                    }
                    Switch(checked = tatileTabi, onCheckedChange = { tatileTabi = it })
                }
            }

            sonuc?.let { s ->
                AppCard {
                    Text("Son gün", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                    Text(SureHesaplayici.yaz(s.sonGun), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Renk.Lacivert)
                    Text("Mesai bitimine kadar · ${s.dayanak}", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                }
                AppCard {
                    Text("Hesap adımları", style = MaterialTheme.typography.titleSmall)
                    s.adimlar.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
                s.uyarilar.forEach { Notice(it, Ton.DIKKAT) }
                SecondaryButton("Kopyala", {
                    copyToClipboard(context, "Süre", "${tur.ad} (${tur.dayanak})\n" + s.adimlar.joinToString("\n") + "\n" + s.uyarilar.joinToString("\n") { "Not: $it" })
                }, Modifier.fillMaxWidth(), icon = Ikon.Kopyala)
            }
            if (sonuc == null) Text(
                "Tarihi gg.aa.yyyy biçiminde girin. Hesap HMK 92-93 ve 102-104, İİK 19, CMK 331, İYUK 8 hükümlerine ve resmî tatillere göre yapılır.",
                style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
            )
        }
    }
}

