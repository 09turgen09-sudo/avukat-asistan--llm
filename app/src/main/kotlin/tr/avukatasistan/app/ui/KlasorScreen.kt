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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import tr.avukatasistan.dosya.BelgeTuru
import tr.avukatasistan.dosya.DilekceKiyas
import tr.avukatasistan.dosya.Taraf
import tr.avukatasistan.dosya.YeniIddia
import tr.avukatasistan.export.DocxWriter
import tr.avukatasistan.export.UdfWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dava klasörü: davanın bütün dilekçeleri sırayla. Karşı tarafın yeni dilekçesinde yalnızca yeni kısımlar,
 * dilekçelerimizin kıyası, her belgede yazım denetimi ve yeni kısımlar için Claude'a maskeli devir notu.
 */
@Composable
fun KlasorScreen(st: UiState, vm: AppViewModel) {
    val k = st.klasorler.firstOrNull { it.id == st.aktifKlasorId }
    if (k == null) KlasorListesi(st, vm) else KlasorIcerigi(st, k, vm)
}

@Composable
private fun KlasorListesi(st: UiState, vm: AppViewModel) {
    var ad by rememberSaveable { mutableStateOf("") }
    var silinecek by remember { mutableStateOf<String?>(null) }
    val tarih = remember { SimpleDateFormat("d.MM.yyyy", Locale.forLanguageTag("tr")) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Dava klasörleri", "Yalnızca yeni iddialar · kıyas · yazım", onBack = { vm.go(Screen.HOME) })
        ScreenColumn {
            Text(
                "Her dava için gelen ve verdiğimiz dilekçeler sırayla eklenir. Karşı taraftan yeni dilekçe gelince yalnızca daha önce söylenmemiş kısımlar gösterilir; " +
                    "bunlar için Claude'a maskeli devir notu hazırlanır. Klasörler telefonda şifreli saklanır.",
                style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ad, onValueChange = { ad = it }, modifier = Modifier.weight(1f), singleLine = true,
                    label = { Text("Yeni klasör adı (ör. dosya kısa adı)") }, shape = RoundedCornerShape(12.dp),
                )
                TextButton(onClick = { vm.klasorOlustur(ad); ad = "" }, enabled = ad.isNotBlank()) { Text("Oluştur") }
            }
            if (st.klasorler.isEmpty()) Text("Henüz klasör yok.", style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk)
            st.klasorler.sortedByDescending { it.belgeler.maxOfOrNull { b -> b.eklenme } ?: it.olusturma }.forEach { kl ->
                AppCard(onClick = { vm.klasorAc(kl.id) }) {
                    Text(kl.ad, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${kl.belgeler.size} belge · ${kl.belgeler.lastOrNull()?.tur?.ad ?: "boş"} · ${tarih.format(Date(kl.belgeler.maxOfOrNull { it.eklenme } ?: kl.olusturma))}",
                        style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Aç ›", color = Renk.Lacivert, modifier = Modifier.weight(1f))
                        TextButton(onClick = { silinecek = kl.id }) { Text("Sil", color = Renk.Kirmizi) }
                    }
                }
            }
        }
    }
    silinecek?.let { id ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Klasör silinsin mi?") },
            text = { Text("Klasördeki bütün belgeler telefondan silinir. Geri alınamaz.") },
            confirmButton = { TextButton(onClick = { vm.klasorSil(id); silinecek = null }) { Text("Sil", color = Renk.Kirmizi) } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KlasorIcerigi(st: UiState, k: tr.avukatasistan.dosya.DavaKlasoru, vm: AppViewModel) {
    val busy = st.busy != null
    val belgeSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::klasorBelgeOku) }
    var silinecek by remember { mutableStateOf<String?>(null) }
    val tarih = remember { SimpleDateFormat("d.MM.yyyy HH:mm", Locale.forLanguageTag("tr")) }
    val gorunum = st.klasorGorunum
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(k.ad, "${k.belgeler.size} belge", onBack = { if (gorunum != null) vm.klasorGorunumKapat() else vm.klasorKapat() })
        ScreenColumn {
            when (gorunum) {
                is KlasorGorunum.YeniIddialar -> { YeniIddiaGorunumu(k, gorunum, vm, busy); return@ScreenColumn }
                is KlasorGorunum.Kiyas -> { KiyasGorunumu(gorunum, vm); return@ScreenColumn }
                null -> {}
            }
            st.bekleyenBelge?.let { (ad, metin) -> BelgeEkleKarti(ad, metin, vm) }
            if (st.bekleyenBelge == null) PrimaryButton("Belge ekle", { belgeSec.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy, icon = Ikon.DosyaEkle)

            val bizim = k.belgeler.filter { it.taraf == Taraf.BIZ }
            if (bizim.size >= 2) KiyasSecimi(bizim, vm)

            if (k.belgeler.isEmpty()) Text("Dava dilekçesiyle başlayın; sonra cevabımızı ve gelen her dilekçeyi sırayla ekleyin.", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
            k.belgeler.sortedBy { it.eklenme }.forEachIndexed { i, b ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${i + 1}. ${b.tur.ad}", style = MaterialTheme.typography.titleSmall)
                            Text("${b.ad} · ${tarih.format(Date(b.eklenme))}", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
                        }
                        Pill(b.taraf.ad, if (b.taraf == Taraf.BIZ) Ton.IYI else Ton.BILGI)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val oncekiKarsi = k.belgeler.any { it.taraf == b.taraf && it.eklenme < b.eklenme }
                        if (b.taraf == Taraf.KARSI && oncekiKarsi) TextButton(onClick = { vm.klasorYeniIddialar(b.id) }, enabled = !busy) { Text("Yeni iddialar") }
                        TextButton(onClick = { vm.yazimBaslat(b.metin, b.ad) }, enabled = !busy) { Text("Yazım denetimi") }
                        TextButton(onClick = { silinecek = b.id }, enabled = !busy) { Text("Sil", color = Renk.Kirmizi) }
                    }
                }
            }
        }
    }
    silinecek?.let { id ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Belge klasörden silinsin mi?") },
            text = { Text("Yalnızca klasördeki kopyası silinir.") },
            confirmButton = { TextButton(onClick = { vm.klasorBelgeSil(id); silinecek = null }) { Text("Sil", color = Renk.Kirmizi) } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BelgeEkleKarti(ad: String, metin: String, vm: AppViewModel) {
    var taraf by rememberSaveable { mutableStateOf<Taraf?>(null) }
    var tur by rememberSaveable { mutableStateOf<BelgeTuru?>(null) }
    AppCard {
        SectionLabel("Eklenecek belge")
        Text("$ad · ${metin.length} karakter", style = MaterialTheme.typography.bodySmall)
        Text("Kimden?", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Taraf.entries.forEach { t -> ChoiceChip(t.ad, taraf == t) { taraf = t } } }
        Text("Türü", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BelgeTuru.entries.forEach { t -> ChoiceChip(t.ad, tur == t) { tur = t } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Klasöre ekle", { vm.klasorBelgeEkle(taraf!!, tur!!) }, Modifier.weight(1f), enabled = taraf != null && tur != null)
            SecondaryButton("Vazgeç", vm::klasorBelgeVazgec)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KiyasSecimi(bizim: List<tr.avukatasistan.dosya.KlasorBelgesi>, vm: AppViewModel) {
    // Varsayılan: son iki dilekçemiz (çoğu zaman istenen kıyas budur).
    var eski by rememberSaveable(bizim.size) { mutableStateOf<String?>(bizim[bizim.size - 2].id) }
    var yeni by rememberSaveable(bizim.size) { mutableStateOf<String?>(bizim.last().id) }
    AppCard {
        SectionLabel("Dilekçelerimizi kıyasla")
        Text("Önceki", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bizim.forEach { b -> ChoiceChip(b.tur.ad, eski == b.id) { eski = b.id } }
        }
        Text("Sonraki", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bizim.forEach { b -> ChoiceChip(b.tur.ad, yeni == b.id) { yeni = b.id } }
        }
        SecondaryButton("Kıyasla", { vm.klasorKiyasla(eski!!, yeni!!) }, enabled = eski != null && yeni != null && eski != yeni)
    }
}

@Composable
private fun YeniIddiaGorunumu(k: tr.avukatasistan.dosya.DavaKlasoru, g: KlasorGorunum.YeniIddialar, vm: AppViewModel, busy: Boolean) {
    val context = LocalContext.current
    val b = k.belgeler.firstOrNull { it.id == g.belgeId } ?: return
    val yeni = g.parcalar.filter { it.durum == YeniIddia.Durum.YENI }
    val degismis = g.parcalar.filter { it.durum == YeniIddia.Durum.DEGISMIS }
    var eskileriGoster by rememberSaveable { mutableStateOf(false) }
    Text("${b.tur.ad}: yeni kısımlar", style = MaterialTheme.typography.titleMedium)
    Notice(
        "${yeni.size} yeni, ${degismis.size} değiştirilmiş kısım. ${g.parcalar.count { it.durum == YeniIddia.Durum.ESKI }} cümle karşı tarafın önceki dilekçelerinde zaten vardı. " +
            "Cevapsız iddia ve çelişki tespiti için Claude'a devir notu hazırlayın.",
        Ton.BILGI,
    )
    yeni.forEachIndexed { i, p ->
        Column(Modifier.fillMaxWidth().background(Renk.YesilAcik, RoundedCornerShape(10.dp)).padding(10.dp)) {
            Text("Yeni ${i + 1}", style = MaterialTheme.typography.labelMedium, color = Renk.YesilYazi)
            Text(p.metin, style = MaterialTheme.typography.bodyMedium)
        }
    }
    degismis.forEachIndexed { i, p ->
        Column(Modifier.fillMaxWidth().background(Renk.PirincAcik, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Değiştirilmiş ${i + 1}", style = MaterialTheme.typography.labelMedium, color = Renk.PirincKoyu)
            p.benzerOnceki?.let { KelimeFarki(it, p.metin) } ?: Text(p.metin)
        }
    }
    TextButton(onClick = { eskileriGoster = !eskileriGoster }) { Text(if (eskileriGoster) "Daha önce söylenenleri gizle" else "Daha önce söylenenleri göster") }
    if (eskileriGoster) g.parcalar.filter { it.durum == YeniIddia.Durum.ESKI }.forEach { Text("• " + it.metin, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk) }

    PrimaryButton(if (g.not == null) "Claude için devir notu hazırla" else "Devir notunu yeniden hazırla", vm::klasorDevirNotu, Modifier.fillMaxWidth(), enabled = !busy, icon = Ikon.Paylas)
    g.not?.let { not ->
        AppCard {
            SectionLabel("Claude'a gidecek metin (maskeli)")
            if (not.gonderilebilir) Notice("Sızıntı kontrolü geçti: metinde açık kişisel veri yok.", Ton.IYI)
            else Notice("GÖNDERİLEMEZ: ${not.sizintilar.take(3).joinToString()}", Ton.TEHLIKE)
            Text(not.metin.take(3000) + if (not.metin.length > 3000) "\n…" else "", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Kopyala", { copyToClipboard(context, "Claude devir notu", not.metin) }, enabled = not.gonderilebilir, icon = Ikon.Kopyala)
                PrimaryButton("Claude'a gönder", { shareText(context, "Claude'a gönder", not.metin) }, Modifier.weight(1f), enabled = not.gonderilebilir, icon = Ikon.Paylas)
            }
        }
        ClaudeCevabi(vm, b.tur.ad)
    }
}

/** Claude'un cevabını yapıştırıp klasörün kasasıyla gerçek isimlere çevirme, kaydetme ve yazım denetimi. */
@Composable
private fun ClaudeCevabi(vm: AppViewModel, belgeAdi: String) {
    val context = LocalContext.current
    var cevap by rememberSaveable { mutableStateOf("") }
    var acik by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var kayit by remember { mutableStateOf("") }
    val word = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX_MIME)) { u -> u?.let { writeToUri(context, it, DocxWriter.write(kayit)) } }
    val udf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UDF_MIME)) { u -> u?.let { writeToUri(context, it, UdfWriter.write(kayit)) } }
    AppCard {
        SectionLabel("Claude'un cevabı")
        OutlinedTextField(
            value = cevap, onValueChange = { cevap = it; acik = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
            placeholder = { Text("Claude'un cevabını yapıştırın") }, shape = RoundedCornerShape(12.dp),
        )
        SecondaryButton("Gerçek isimlerle aç", { acik = vm.klasorCevabiniAc(cevap) }, enabled = cevap.isNotBlank())
        acik?.let { (metin, bilinmeyen) ->
            if (bilinmeyen.isNotEmpty()) Notice("Kasada karşılığı olmayan etiketler var (Claude uydurmuş olabilir): ${bilinmeyen.joinToString()}", Ton.DIKKAT)
            Text(metin, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Word", { kayit = metin; word.launch("cevap.docx") }, icon = Ikon.Kaydet)
                SecondaryButton("UDF", { kayit = metin; udf.launch("cevap.udf") }, icon = Ikon.Kaydet)
                SecondaryButton("Yazım", { vm.yazimBaslat(metin, "Claude cevabı ($belgeAdi)") })
            }
        }
    }
}

@Composable
private fun KiyasGorunumu(g: KlasorGorunum.Kiyas, vm: AppViewModel) {
    var ayniGoster by rememberSaveable { mutableStateOf(false) }
    val eklenen = g.bloklar.count { it.tur == DilekceKiyas.Tur.EKLENDI }
    val cikan = g.bloklar.count { it.tur == DilekceKiyas.Tur.CIKARILDI }
    val degisen = g.bloklar.count { it.tur == DilekceKiyas.Tur.DEGISTI }
    Text("Kıyas: ${g.eskiAd} → ${g.yeniAd}", style = MaterialTheme.typography.titleMedium)
    Notice("$eklenen cümle eklendi, $cikan cümle çıkarıldı, $degisen cümle değişti.", Ton.BILGI)
    TextButton(onClick = { ayniGoster = !ayniGoster }) { Text(if (ayniGoster) "Aynı cümleleri gizle" else "Aynı cümleleri de göster") }
    g.bloklar.forEach { b ->
        when (b.tur) {
            DilekceKiyas.Tur.AYNI -> if (ayniGoster) Text(b.yeni.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
            DilekceKiyas.Tur.EKLENDI -> Etiketli("Eklendi", Renk.YesilAcik, Renk.YesilYazi) { Text(b.yeni.orEmpty()) }
            DilekceKiyas.Tur.CIKARILDI -> Etiketli("Çıkarıldı", Renk.KirmiziAcik, Renk.Kirmizi) {
                Text(b.eski.orEmpty(), style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough))
            }
            DilekceKiyas.Tur.DEGISTI -> Etiketli("Değişti", Renk.PirincAcik, Renk.PirincKoyu) { KelimeFarki(b.eski.orEmpty(), b.yeni.orEmpty()) }
        }
    }
    SecondaryButton("Kıyası kapat", vm::klasorGorunumKapat)
}

@Composable
private fun Etiketli(etiket: String, zemin: androidx.compose.ui.graphics.Color, renk: androidx.compose.ui.graphics.Color, icerik: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(zemin, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(etiket, style = MaterialTheme.typography.labelMedium, color = renk)
        icerik()
    }
}

/** Kelime düzeyinde fark: çıkarılan kelimeler kırmızı ve üstü çizili, eklenenler yeşil ve kalın. */
@Composable
private fun KelimeFarki(eski: String, yeni: String) {
    val parcalar = DilekceKiyas.kelimeFarki(eski, yeni)
    Text(buildAnnotatedString {
        parcalar.forEachIndexed { i, p ->
            if (i > 0) append(' ')
            when (p.tur) {
                DilekceKiyas.KelimeTur.AYNI -> append(p.metin)
                DilekceKiyas.KelimeTur.EKLENDI -> withStyle(SpanStyle(color = Renk.YesilYazi, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(p.metin) }
                DilekceKiyas.KelimeTur.CIKARILDI -> withStyle(SpanStyle(color = Renk.Kirmizi, textDecoration = TextDecoration.LineThrough)) { append(p.metin) }
            }
        }
    }, style = MaterialTheme.typography.bodyMedium)
}
