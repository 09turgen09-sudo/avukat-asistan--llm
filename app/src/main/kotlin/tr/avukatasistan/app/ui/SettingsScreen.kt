package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importModel(it, displayName(context, it)) }
    }

    Section("Model dosyası") {
        Text(if (st.modelPath == null) "Seçili model yok." else "Seçili: ${st.modelInfo}")
        Text(
            "En hızlı yol: bilgisayarda\nadb push gemma-4-E2B-it.litertlm /sdcard/Android/data/tr.avukatasistan.app/files/models/\nsonra \"Yenile\". Ya da telefondaki dosyayı seçip içeri kopyalayın (2-3 GB, birkaç dakika).",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pick.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Model dosyası seç") }
            OutlinedButton(onClick = vm::refreshModel, enabled = !busy) { Text("Yenile") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = st.useGpu, onCheckedChange = vm::setGpu, enabled = !busy)
            Text("  GPU kullan (deneysel; A33'te CPU daha hızlı ölçüldü)")
        }
    }

    var url by rememberSaveable(st.serverUrl) { mutableStateOf(st.serverUrl) }
    var token by rememberSaveable { mutableStateOf("") }
    Section("Kendi Yargı sunucusu (içtihat araması)") {
        Text("Yalnızca https adresi. Telefon başka hiçbir sunucuya bağlanmaz. Erişim anahtarı telefonda şifreli saklanır.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Adres (ör. https://sunucum.example/mcp)") }, singleLine = true)
        OutlinedTextField(
            value = token, onValueChange = { token = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (st.serverTokenSet) "Erişim anahtarı (kayıtlı; değiştirmek için yazın)" else "Erişim anahtarı (varsa)") },
            visualTransformation = PasswordVisualTransformation(),
        )
        Button(onClick = { vm.saveServer(url, token.ifBlank { null }); token = "" }, enabled = !busy) { Text("Kaydet") }
    }

    Section("Öz test") {
        Text("Uygulamanın içindeki uydurma örnek dilekçeyle aç → maskele → özetle → dilekçe akışını dener ve süreleri ölçer (birkaç dakika).", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = vm::selfTest, enabled = !busy && st.modelPath != null) { Text("Öz testi çalıştır") }
        st.selfTestReport?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }

    Section("Gizlilik") {
        Text(
            "• Belgeler, özetler ve dilekçeler telefondan çıkmaz.\n• Kasa ve oturum, telefonun güvenli donanımındaki anahtarla şifreli.\n• Bulut yedeği, ekran görüntüsü ve analitik kapalı.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            onClick = vm::wipeEverything, enabled = !busy,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB00020)),
        ) { Text("Tüm verileri sil") }
    }
}
