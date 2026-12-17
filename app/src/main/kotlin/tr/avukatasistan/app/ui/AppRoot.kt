package tr.avukatasistan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private data class Sekme(val screen: Screen, val ad: String, val ikon: ImageVector)

private val Sekmeler = listOf(
    Sekme(Screen.HOME, "Ana sayfa", Ikon.Ev),
    Sekme(Screen.DOCUMENT, "Dosya", Ikon.Dosya),
    Sekme(Screen.CHAT, "Sohbet", Ikon.Sohbet),
    Sekme(Screen.DRAFT, "Yeni belge", Ikon.Kalem),
    Sekme(Screen.CASELAW, "İçtihat", Ikon.Ara),
)

/** Alt menüde hangi sekmenin seçili görüneceği. */
private fun Screen.sekme(): Screen = when (this) {
    Screen.SUMMARY -> Screen.DOCUMENT
    Screen.SETTINGS, Screen.SURE, Screen.SERI, Screen.KLASOR, Screen.YAZIM -> Screen.HOME
    else -> this
}

@OptIn(ExperimentalLayoutApi::class)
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
    AvukatTheme {
        // Ana sayfada geri tuşu uygulamayı kapatır ve süren işi (özet, dilekçe, arama) yarıda keser; iş sürerken uyarılır.
        BackHandler(enabled = st.screen == Screen.HOME && busy) { vm.uyar("İş sürüyor. Bitmesini bekleyin ya da önce \"Durdur\"a basın; geri tuşu uygulamayı kapatıp işi yarıda keser.") }
        BackHandler(enabled = st.screen != Screen.HOME) {
            when {
                // Klasörde önce açık görünüm, sonra klasör kapanır; yazım denetimi geldiği ekrana döner.
                st.screen == Screen.KLASOR && st.klasorGorunum != null -> vm.klasorGorunumKapat()
                st.screen == Screen.KLASOR && st.aktifKlasorId != null -> vm.klasorKapat()
                st.screen == Screen.YAZIM -> vm.yazimKapat()
                st.screen == Screen.CASELAW && st.decisionText != null -> vm.closeDecision()
                st.screen == Screen.SERI && st.seriKurulum != null -> vm.seriKurulumKapat()
                st.screen == Screen.SERI && st.aktifSeriId != null -> vm.seriKapat()
                else -> vm.go(if (st.screen == Screen.SUMMARY) Screen.DOCUMENT else Screen.HOME)
            }
        }
        Scaffold(
            containerColor = Renk.Zemin,
            bottomBar = {
                Column {
                    HorizontalDivider(color = Renk.Cizgi)
                    NavigationBar(containerColor = Renk.Yuzey, tonalElevation = 0.dp) {
                        Sekmeler.forEach { s ->
                            NavigationBarItem(
                                selected = st.screen.sekme() == s.screen,
                                onClick = { vm.go(s.screen) },
                                icon = { Icon(s.ikon, null, Modifier.size(22.dp)) },
                                label = { Text(s.ad, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = MaterialTheme.typography.bodySmall.letterSpacing)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Renk.Lacivert, selectedTextColor = Renk.Lacivert,
                                    indicatorColor = Renk.LacivertAcik,
                                    unselectedIconColor = Renk.Soluk, unselectedTextColor = Renk.Soluk,
                                ),
                            )
                        }
                    }
                }
            },
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
                st.message?.let { m ->
                    Notice(m, Ton.DIKKAT, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        TextButton(onClick = vm::dismissMessage) { Text("Tamam", color = Renk.PirincKoyu, fontWeight = FontWeight.SemiBold) }
                    }
                }
                // Sohbet kendi akışını gösterir; diğer ekranlarda süren iş kartı üstte.
                st.busy?.let { if (st.screen != Screen.CHAT || st.chatStreaming == null) BusyCard(it, vm::cancel) }
                Box(Modifier.weight(1f)) {
                    when (st.screen) {
                        Screen.HOME -> HomeScreen(st, vm)
                        Screen.DOCUMENT -> DocumentScreen(st, vm)
                        Screen.SUMMARY -> SummaryScreen(st, vm)
                        Screen.CHAT -> ChatScreen(st, vm)
                        Screen.DRAFT -> DraftScreen(st, vm)
                        Screen.CASELAW -> CaseLawScreen(st, vm)
                        Screen.SETTINGS -> SettingsScreen(st, vm)
                        Screen.SURE -> SureScreen(vm)
                        Screen.SERI -> SeriScreen(st, vm)
                        Screen.KLASOR -> KlasorScreen(st, vm)
                        Screen.YAZIM -> YazimScreen(st, vm)
                    }
                }
                // Büyük modele gidecek maskeli metin avukata gösterilir; onaysız hiçbir şey gitmez.
                st.buyukOnay?.let { istek ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = vm::buyukVazgec,
                        title = { Text("Büyük modele gönderilsin mi? (${istek.baslik})") },
                        text = {
                            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Model: ${st.buyukModelAdi}. Yalnızca aşağıdaki maskeli metin OpenRouter'a gider (yalnız veri saklamayan sağlayıcılar). " +
                                        "Model arama için Kendi Yargı" + (if (st.doktrinUrl.isNotBlank()) " ve Doktrin" else "") +
                                        " sunucularınızı telefon üzerinden kullanır" + (if (istek.belgeyiKullan) "; dosyanın maskeli metninde de arayabilir" else "") + ". Ücretlidir.",
                                    style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                                )
                                Text(istek.metin, style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        confirmButton = { TextButton(onClick = vm::buyukGonder) { Text("Gönder") } },
                        dismissButton = { TextButton(onClick = vm::buyukVazgec) { Text("Vazgeç") } },
                    )
                }
            }
        }
    }
}

/** Kaydırılabilir ekran gövdesi. */
@Composable
fun ScreenColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        content()
        BottomGap()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(st: UiState, vm: AppViewModel) {
    val busy = st.busy != null
    val s = st.session
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(tr.avukatasistan.app.R.drawable.ic_launcher_foreground), null,
                Modifier.size(40.dp).background(Renk.Lacivert, RoundedCornerShape(11.dp)),
            )
            Text("Avukat Asistanı", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 10.dp).weight(1f))
            IconButton(onClick = { vm.go(Screen.SETTINGS) }) { Icon(Ikon.Ayarlar, "Ayarlar", tint = Renk.Murekkep) }
        }
        ScreenColumn {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (st.modelState) {
                    ModelState.READY -> Pill("Gemma 4 · telefonda hazır", Ton.IYI, dot = true)
                    ModelState.NOT_LOADED -> Pill("Gemma 4 · ilk işte yüklenecek", Ton.BILGI, dot = true)
                    ModelState.LOADING -> Pill("Model yükleniyor…", Ton.BILGI, dot = true)
                    ModelState.NONE -> Pill("Model dosyası yok", Ton.DIKKAT, dot = true)
                    ModelState.ERROR -> Pill("Model yüklenemedi", Ton.TEHLIKE, dot = true)
                }
                Pill("Veri telefondan çıkmaz", Ton.BILGI, icon = Ikon.Kalkan)
            }
            if (st.modelState == ModelState.NONE || st.modelState == ModelState.ERROR) {
                Notice("Gemma 4 E2B model dosyasını Ayarlar'dan ekleyin.", Ton.DIKKAT) {
                    SecondaryButton("Ayarlar", { vm.go(Screen.SETTINGS) })
                }
            }

            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Açık dosya", Modifier.weight(1f))
                    // Geri alınamaz: belge, özet, taslak ve sohbet gider; önce sorulur.
                    var kapatOnay by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    if (s.hasDocument) TextButton(onClick = { kapatOnay = true }, enabled = !busy) { Text("Kapat ve sil", color = Renk.Kirmizi) }
                    if (kapatOnay) androidx.compose.material3.AlertDialog(
                        onDismissRequest = { kapatOnay = false },
                        title = { Text("Açık dosya kapatılsın mı?") },
                        text = { Text("Açık belge, özetler, dilekçe taslağı, sohbet ve bu belgenin kasası (gerçek isimler) telefondan silinir. Dava klasörleri ve seri davalar kalır. Geri alınamaz.") },
                        confirmButton = { TextButton(onClick = { kapatOnay = false; vm.clearSession() }) { Text("Kapat ve sil", color = Renk.Kirmizi) } },
                        dismissButton = { TextButton(onClick = { kapatOnay = false }) { Text("Vazgeç") } },
                    )
                }
                if (s.hasDocument) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 40.dp, height = 48.dp).background(androidx.compose.ui.graphics.Color(0xFFF1ECE0), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                            Text(s.docName.substringAfterLast('.', "").uppercase(TR).take(4), style = MaterialTheme.typography.labelSmall, color = Renk.PirincKoyu)
                        }
                        Text(s.docName, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    }
                    Durum("${s.vault.size} kişisel veri maskelendi", true)
                    Durum(if (s.summaryMasked.isNotBlank()) "Özet hazır" else "Özet henüz yok", s.summaryMasked.isNotBlank())
                    Durum(if (s.devirNotu.isNotBlank()) "Claude devir notu hazır" else "Claude devir notu henüz yok", s.devirNotu.isNotBlank())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(if (s.summaryMasked.isNotBlank()) "Özete git" else "Maskelemeyi gözden geçir", {
                            vm.go(if (s.summaryMasked.isNotBlank()) Screen.SUMMARY else Screen.DOCUMENT)
                        }, Modifier.weight(1f))
                    }
                } else {
                    Text("Açık belge yok. PDF, Word, UDF ya da fotoğraf açabilirsiniz.", style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk)
                    PrimaryButton("Belge aç", { vm.go(Screen.DOCUMENT) }, Modifier.fillMaxWidth(), icon = Ikon.DosyaEkle)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kisayol("Belge aç", "PDF · Word · UDF", Ikon.DosyaEkle, Modifier.weight(1f)) { vm.go(Screen.DOCUMENT) }
                Kisayol("Yeni belge", "Dilekçe · mütalaa · not", Ikon.Kalem, Modifier.weight(1f)) { vm.go(Screen.DRAFT) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kisayol("Gemma ile sohbet", "Belge hakkında soru", Ikon.Sohbet, Modifier.weight(1f)) { vm.go(Screen.CHAT) }
                Kisayol("İçtihat ara", "Kendi sunucunuz", Ikon.Ara, Modifier.weight(1f)) { vm.go(Screen.CASELAW) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kisayol("Süre hesapla", "İstinaf · temyiz · itiraz", Ikon.Saat, Modifier.weight(1f)) { vm.go(Screen.SURE) }
                Kisayol("Seri dava", "Aynı cevap · farklı davacı", Ikon.Kopyala, Modifier.weight(1f)) { vm.go(Screen.SERI) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kisayol("Dava klasörü", "Yeni iddialar · kıyas", Ikon.Dosya, Modifier.weight(1f)) { vm.go(Screen.KLASOR) }
                Kisayol("Yazım denetimi", "Yazım hatası · tapaj", Ikon.Kalem, Modifier.weight(1f)) { vm.yazimAc() }
            }
            Text(
                "Belgeler yalnızca bu telefonda işlenir. İnternete yalnızca içtihat aramasında, yalnızca sizin sunucunuza ve kişisel veri içermeyen sorgu gider. Claude'a yalnızca siz paylaşırsanız ve yalnızca maskeli metin gider.",
                style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
            )
        }
    }
}

@Composable
private fun Durum(text: String, ok: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Ikon.Tik else Ikon.Saat, null, Modifier.size(16.dp), tint = if (ok) Renk.Yesil else Renk.Pirinc)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Kisayol(title: String, sub: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, padding = androidx.compose.foundation.layout.PaddingValues(14.dp), onClick = onClick) {
        Icon(icon, null, Modifier.size(24.dp), tint = Renk.Lacivert)
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk, maxLines = 1)
    }
}
