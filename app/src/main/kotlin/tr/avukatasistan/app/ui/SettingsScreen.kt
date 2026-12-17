package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importModel(it, displayName(context, it)) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ayarlar", null, onBack = { vm.go(Screen.HOME) })
        ScreenColumn {
            AppCard {
                SectionLabel("Model dosyası")
                Text(if (st.modelPath == null) "Seçili model yok." else st.modelInfo, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "En hızlı yol: bilgisayarda\nadb push gemma-4-E2B-it.litertlm /sdcard/Android/data/tr.avukatasistan.app/files/models/\nsonra \"Yenile\". Ya da telefondaki dosyayı seçip içeri kopyalayın (2-3 GB, birkaç dakika).",
                    style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Model dosyası seç", { pick.launch(arrayOf("*/*")) }, enabled = !busy)
                    SecondaryButton("Yenile", vm::refreshModel, enabled = !busy)
                }
                if (st.modelState == ModelState.NOT_LOADED) SecondaryButton("Şimdi belleğe yükle", vm::loadModel, enabled = !busy)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("GPU kullan (deneysel; A33'te CPU daha hızlı ölçüldü)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = st.useGpu, onCheckedChange = vm::setGpu, enabled = !busy)
                }
            }

            AppCard {
                SectionLabel("Ekran paylaşımı")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ekran paylaşımına izin ver", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = st.ekranPaylasimi, onCheckedChange = vm::setEkranPaylasimi)
                }
                Text(
                    if (st.ekranPaylasimi) "AÇIK: ekran görüntüsü, kayıt ve bilgisayara yansıtma (scrcpy) mümkün. İşiniz bitince kapatın; uygulama yeniden açılınca kendiliğinden kapanır."
                    else "Kapalı: ekran görüntüsü, ekran kaydı ve yansıtma engelli (müvekkil verisi görünmesin). Telefonu USB ile bilgisayara yansıtmak için açın.",
                    style = MaterialTheme.typography.bodySmall, color = if (st.ekranPaylasimi) Renk.Kirmizi else Renk.Soluk,
                )
            }

            var url by rememberSaveable(st.serverUrl) { mutableStateOf(st.serverUrl) }
            var token by rememberSaveable { mutableStateOf("") }
            AppCard {
                SectionLabel("Kendi Yargı sunucusu (içtihat araması)")
                Text("Yalnızca https adresi. Telefon başka hiçbir sunucuya bağlanmaz. Erişim anahtarı telefonda şifreli saklanır.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Adres (ör. https://sunucum.example/mcp)") }, singleLine = true, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None))
                OutlinedTextField(
                    value = token, onValueChange = { token = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text(if (st.serverTokenSet) "Erişim anahtarı (kayıtlı; değiştirmek için yazın)" else "Erişim anahtarı (varsa)") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Kaydet", { vm.saveServer(url, token.ifBlank { null }); token = "" }, enabled = !busy)
                    SecondaryButton("Bağlantıyı sına", vm::baglantiSina, enabled = !busy && st.serverUrl.isNotBlank())
                }
                st.baglantiRaporu?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }

            var orAnahtar by rememberSaveable { mutableStateOf("") }
            var orModel by rememberSaveable(st.buyukModelAdi) { mutableStateOf(st.buyukModelAdi) }
            var dkUrl by rememberSaveable(st.doktrinUrl) { mutableStateOf(st.doktrinUrl) }
            var dkToken by rememberSaveable { mutableStateOf("") }
            AppCard {
                SectionLabel("Büyük model (OpenRouter, isteğe bağlı)")
                Text(
                    "Yalnızca maskeli not ya da soru gönderilir, her gönderimden önce metni görüp onaylarsınız. Yalnız veri saklamayan (ZDR) sağlayıcılar kullanılır. " +
                        "Model, Kendi Yargı ve Doktrin aramalarını telefon üzerinden yapar. Kullandıkça OpenRouter hesabınızdan ücret alınır.",
                    style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                )
                OutlinedTextField(
                    value = orAnahtar, onValueChange = { orAnahtar = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text(if (st.buyukAnahtarVar) "OpenRouter anahtarı (kayıtlı; değiştirmek için yazın)" else "OpenRouter anahtarı") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                OutlinedTextField(value = orModel, onValueChange = { orModel = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text("Model (ör. anthropic/claude-sonnet-4.5)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None))
                OutlinedTextField(value = dkUrl, onValueChange = { dkUrl = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text("Doktrin sunucusu adresi (varsa, https)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None))
                OutlinedTextField(
                    value = dkToken, onValueChange = { dkToken = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                    label = { Text(if (st.doktrinTokenSet) "Doktrin erişim anahtarı (kayıtlı; değiştirmek için yazın)" else "Doktrin erişim anahtarı (varsa)") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                PrimaryButton("Kaydet", { vm.saveBuyuk(orAnahtar.ifBlank { null }, orModel, dkUrl, dkToken.ifBlank { null }); orAnahtar = ""; dkToken = "" }, enabled = !busy)
            }

            AppCard {
                SectionLabel("Öz test")
                Text("Uygulamanın içindeki uydurma örnek dilekçeyle aç → maskele → özetle → dilekçe akışını dener ve süreleri ölçer (birkaç dakika).", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                SecondaryButton("Öz testi çalıştır", vm::selfTest, enabled = !busy && st.modelPath != null)
                st.selfTestReport?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }

            AppCard {
                SectionLabel("Gizlilik")
                Text(
                    "• Belgeler, özetler, sohbet ve dilekçeler telefondan çıkmaz.\n• Claude'a yalnızca siz paylaşırsanız, yalnızca sızıntı kontrolünden geçmiş maskeli metin gider.\n• Kasa ve oturum, telefonun güvenli donanımındaki anahtarla şifreli.\n• Bulut yedeği, ekran görüntüsü ve analitik kapalı.",
                    style = MaterialTheme.typography.bodySmall,
                )
                // Geri alınamaz: tek dokunuşla silinmesin, önce sorulsun.
                var silOnay by remember { mutableStateOf(false) }
                Button(
                    onClick = { silOnay = true }, enabled = !busy, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Renk.Kirmizi),
                ) { Text("Tüm verileri sil") }
                if (silOnay) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { silOnay = false },
                    title = { Text("Tüm veriler silinsin mi?") },
                    text = { Text("Açık belge, özetler, sohbet, kasa (gerçek isimler), seri davalar ve dava klasörleri kalıcı olarak silinir. Kendi Yargı sunucu ayarı ve model dosyası kalır. Geri alınamaz.") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { silOnay = false; vm.wipeEverything() }) { Text("Sil", color = Renk.Kirmizi) }
                    },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { silOnay = false }) { Text("Vazgeç") } },
                )
            }
        }
    }
}
