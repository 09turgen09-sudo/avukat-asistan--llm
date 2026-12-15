package tr.avukatasistan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Colors = lightColorScheme(primary = Color(0xFF1F3A5F), secondary = Color(0xFF8A6D3B))

@Composable
fun AppRoot(vm: AppViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    val busy = st.busy != null
    // Uzun işlerde ekran kapanmasın (model çalışırken uygulama arka plana düşmesin).
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }
    MaterialTheme(colorScheme = Colors) {
        Surface(Modifier.fillMaxSize()) {
            BackHandler(enabled = st.screen != Screen.HOME) { vm.go(Screen.HOME) }
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row {
                    if (st.screen != Screen.HOME) TextButton(onClick = { vm.go(Screen.HOME) }, enabled = !busy) { Text("‹ Geri") }
                    Text(
                        when (st.screen) {
                            Screen.HOME -> "Avukat Asistanı"
                            Screen.DOCUMENT -> "Belge: maskele ve özetle"
                            Screen.DRAFT -> "Dilekçe taslağı"
                            Screen.CASELAW -> "İçtihat ara (kendi sunucu)"
                            Screen.SETTINGS -> "Ayarlar"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
                st.message?.let { m ->
                    WarningBox(m)
                    TextButton(onClick = vm::dismissMessage) { Text("Tamam") }
                }
                st.busy?.let { BusyCard(it, vm::cancel) }
                when (st.screen) {
                    Screen.HOME -> HomeScreen(st, vm)
                    Screen.DOCUMENT -> DocumentScreen(st, vm)
                    Screen.DRAFT -> DraftScreen(st, vm)
                    Screen.CASELAW -> CaseLawScreen(st, vm)
                    Screen.SETTINGS -> SettingsScreen(st, vm)
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun HomeScreen(st: UiState, vm: AppViewModel) {
    val busy = st.busy != null
    Section("Model (telefonda çalışır)") {
        Text(
            when (st.modelState) {
                ModelState.NONE -> "Model dosyası yok. Ayarlar'dan Gemma 4 E2B (.litertlm) dosyasını ekleyin."
                ModelState.NOT_LOADED -> "Hazır, ilk işte belleğe yüklenecek: ${st.modelInfo}"
                ModelState.LOADING -> "Yükleniyor…"
                ModelState.READY -> "Yüklü: ${st.modelInfo}" + if (st.useGpu) " · GPU" else " · CPU"
                ModelState.ERROR -> "Model yüklenemedi. Ayarlar'dan dosyayı kontrol edin."
            },
        )
        if (st.modelState == ModelState.NOT_LOADED) OutlinedButton(onClick = vm::loadModel, enabled = !busy) { Text("Şimdi yükle") }
    }
    Section("Açık dosya") {
        if (st.session.hasDocument) {
            Text(st.session.docName, style = MaterialTheme.typography.bodyLarge)
            Text("${st.session.vault.size} kişisel veri maskeli" + if (st.session.summaryMasked.isNotBlank()) " · özet hazır" else "")
            OutlinedButton(onClick = vm::clearSession, enabled = !busy) { Text("Oturumu kapat ve sil") }
        } else {
            Text("Açık belge yok.")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
        Button(onClick = { vm.go(Screen.DOCUMENT) }, modifier = Modifier.fillMaxWidth()) { Text("Belge aç, maskele, özetle") }
        Button(onClick = { vm.go(Screen.DRAFT) }, modifier = Modifier.fillMaxWidth()) { Text("Dilekçe taslağı yaz") }
        Button(onClick = { vm.go(Screen.CASELAW) }, modifier = Modifier.fillMaxWidth()) { Text("İçtihat ara (maskeli sorgu)") }
        OutlinedButton(onClick = { vm.go(Screen.SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("Ayarlar") }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        "Belgeler yalnızca bu telefonda işlenir. İnternete yalnızca içtihat aramasında, yalnızca sizin sunucunuza ve yalnızca kişisel veri içermeyen sorgu gider.",
        style = MaterialTheme.typography.bodySmall,
    )
}
