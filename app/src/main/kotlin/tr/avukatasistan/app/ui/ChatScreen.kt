package tr.avukatasistan.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val HazirSorular = listOf(
    "Süreleri ve son günleri çıkar",
    "Tarafların iddialarını karşılaştır",
    "Eksik belge ve delilleri say",
    "Müvekkile sade dille anlat",
    "Kararın gerekçesini madde madde yaz",
)

/** Telefondaki modelle sohbet. İnternet kullanmaz; soru modele gitmeden maskelenir. */
@Composable
fun ChatScreen(st: UiState, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    val s = st.session
    var useDoc by rememberSaveable { mutableStateOf(true) }
    var input by rememberSaveable { mutableStateOf("") }
    // Kendi Yargı ile kaynaklı cevap: sunucu ayarlıysa varsayılan açık.
    var kaynakli by rememberSaveable { mutableStateOf(true) }
    val kaynakliAcik = kaynakli && st.serverUrl.isNotBlank()
    val listState = rememberLazyListState()
    val count = st.chat.size + (if (st.chatStreaming != null) 1 else 0)
    LaunchedEffect(count, st.chatStreaming?.length) { if (count > 0) listState.animateScrollToItem(count - 1) }

    fun send(text: String, kaynakIste: Boolean = kaynakliAcik) {
        if (text.isBlank() || busy) return
        if (kaynakIste) vm.kaynakliSor(text, useDoc) else vm.chatSend(text, useDoc)
        input = ""
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Sohbet", if (kaynakliAcik) "Gemma 4 · telefonda · kaynaklar Kendi Yargı'dan" else "Gemma 4 · telefonda · internetsiz") {
            if (st.chat.isNotEmpty()) IconButton(onClick = vm::chatClear, enabled = !busy) { Icon(Ikon.Arti, "Yeni sohbet", tint = Renk.Murekkep) }
        }
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(12.dp), color = Renk.Yuzey,
            border = androidx.compose.foundation.BorderStroke(1.dp, Renk.Cizgi),
        ) {
            Row(Modifier.padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ikon.Dosya, null, Modifier.size(16.dp), tint = Renk.Lacivert)
                Text(
                    if (!s.hasDocument) "Bağlam: açık belge yok" else if (useDoc) "Bağlam: ${s.docName} (maskeli${if (s.summaryMasked.isNotBlank()) " özet" else ""})" else "Bağlam: belge kullanılmıyor",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp), maxLines = 1,
                )
                if (s.hasDocument) Switch(checked = useDoc, onCheckedChange = { useDoc = it })
            }
        }
        // Kendi Yargı'dan eklenen kararlar ve maddeler: Gemma yalnızca bunlara dayanarak cevap verir.
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = RoundedCornerShape(12.dp),
            color = if (st.kaynaklar.isEmpty()) Renk.Yuzey else Renk.LacivertAcik,
            border = androidx.compose.foundation.BorderStroke(1.dp, Renk.Cizgi),
        ) {
            Row(Modifier.padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ikon.Ara, null, Modifier.size(16.dp), tint = Renk.Lacivert)
                Text(
                    when {
                        st.serverUrl.isBlank() -> "Kendi Yargı sunucusu ayarlı değil: cevaplar kaynaksız (zayıf)"
                        st.kaynaklar.isNotEmpty() && !(kaynakliAcik && st.kaynakOtomatik) -> "Kaynak: " + st.kaynaklar.joinToString("; ") { it.kunye }
                        kaynakliAcik -> "Kaynaklı: her soruda Kendi Yargı'da karar ve madde aranır" +
                            (if (st.kaynaklar.isNotEmpty()) " (son: " + st.kaynaklar.joinToString("; ") { it.kunye } + ")" else "")
                        else -> "Kaynaksız: cevap yalnızca modelin bilgisine dayanır (zayıf)"
                    },
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp), maxLines = 3,
                )
                if (st.kaynaklar.isNotEmpty() && !st.kaynakOtomatik) TextButton(onClick = vm::kaynaklariTemizle, enabled = !busy) { Text("Temizle") }
                else if (st.serverUrl.isNotBlank()) Switch(checked = kaynakli, onCheckedChange = { kaynakli = it })
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = listState,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (st.chat.isEmpty() && st.chatStreaming == null) item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Ikon.Sohbet, null, Modifier.size(36.dp), tint = Renk.Lacivert)
                    Text("Gemma'ya dosya hakkında soru sorun", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Sorunuzdaki isimler modele gitmeden etiketlenir; cevapta gerçek hâlini görürsünüz. Sohbet telefonda kalır ve uygulama kapanınca silinir. " +
                            "Hukuki araştırma gerektiren sorularda \"Claude'a sor (maskeli)\"ye dokunun; Claude'un cevabını kopyalayıp buraya yapıştırın ve \"Claude'un cevabını ekle\"yi seçin.",
                        style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    )
                }
            }
            items(st.chat) { m ->
                val text = vm.unmask(m.masked)
                if (m.fromUser) UserBubble(text)
                else if (m.claudeyaGitti) ModelBubble(text, kim = "Claude'a gönderildi") {}
                else ModelBubble(text, m.uyarilar, if (m.buyukModel != null) 0 else m.kaynakSayisi, kim = m.buyukModel?.let { "Büyük model · $it" } ?: if (m.claudeCevabi) "Claude'un cevabı" else null) {
                    TextButton(onClick = { copyToClipboard(context, "Cevap", text) }) { Text("Kopyala") }
                    if (!m.claudeCevabi && m.buyukModel == null) TextButton(onClick = {
                        vm.checkedForShare(m.masked)?.let { shareText(context, "Claude'a sor", it) }
                    }) { Text("Claude'a sor (maskeli)") }
                }
            }
            st.chatStreaming?.let { partial ->
                item {
                    ModelBubble(partial.ifBlank { "Düşünüyor…" }) {
                        Text("Yazıyor…", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk, modifier = Modifier.padding(start = 12.dp))
                        TextButton(onClick = vm::cancel) { Text("Durdur", color = Renk.Kirmizi) }
                    }
                }
            }
        }

        HorizontalDivider(color = Renk.Cizgi)
        // Hukuki araştırma Claude'da (kullanıcı kararı, 2026-12-17): soru maskelenip paylaşılır, cevap buraya yapıştırılır.
        if (input.isNotBlank()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (st.buyukAnahtarVar) FilledTonalButton(onClick = { vm.buyukModeleSor(input, useDoc); input = "" }, enabled = !busy) { Text("Büyük modele sor") }
            FilledTonalButton(onClick = {
                vm.claudeSorusuHazirla(input, useDoc)?.let { shareText(context, "Claude'a sor", it); input = "" }
            }, enabled = !busy) { Text("Claude'a sor") }
            OutlinedButton(onClick = { vm.claudeCevabiEkle(input); input = "" }, enabled = !busy) { Text("Cevabı ekle") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Hazır sorular açık belgeyle ilgili: Kendi Yargı araması yapılmaz.
            items(HazirSorular) { q -> ChoiceChip(q, false) { send(q, kaynakIste = false) } }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                placeholder = { Text("Gemma'ya sorun…") }, maxLines = 5, shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Renk.Yuzey, focusedContainerColor = Renk.Yuzey),
            )
            FilledIconButton(
                onClick = { send(input) }, enabled = input.isNotBlank() && !busy, modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Renk.Lacivert, contentColor = Color.White),
            ) { Icon(Ikon.Gonder, "Gönder", Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text, color = Color.White, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.widthIn(max = 300.dp)
                .background(Renk.Lacivert, RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ModelBubble(text: String, uyarilar: List<String> = emptyList(), kaynakSayisi: Int = 0, kim: String? = null, actions: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp), color = Renk.Yuzey,
            border = androidx.compose.foundation.BorderStroke(1.dp, Renk.Cizgi), modifier = Modifier.widthIn(max = 330.dp),
        ) {
            Column {
                if (kim != null) Text(kim, style = MaterialTheme.typography.labelSmall, color = Renk.Lacivert, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = if (kim != null) 4.dp else 12.dp, bottom = 4.dp))
                if (kaynakSayisi > 0) Text(
                    "$kaynakSayisi kaynağa dayanarak", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                )
                uyarilar.forEach { u ->
                    Text(
                        "⚠ $u", style = MaterialTheme.typography.bodySmall, color = Renk.Kirmizi,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                }
                HorizontalDivider(color = Renk.Cizgi, modifier = Modifier.padding(horizontal = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { actions() }
            }
        }
    }
}
