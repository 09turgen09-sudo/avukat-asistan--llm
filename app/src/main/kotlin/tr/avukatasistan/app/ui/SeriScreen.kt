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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tr.avukatasistan.export.DocxWriter
import tr.avukatasistan.export.UdfWriter
import tr.avukatasistan.seri.Alan
import tr.avukatasistan.seri.Kiyas
import tr.avukatasistan.seri.SeriSonuc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Seri dava: aynı işleme karşı yalnızca davacıları farklı olan davalarda, bir kez hazırlanmış cevap dilekçesini
 * her yeni dava dilekçesi için davacı bilgileri değiştirilerek üretir. Önce dilekçeler örnekle kıyaslanır.
 */
@Composable
fun SeriScreen(st: UiState, vm: AppViewModel) {
    val kurulum = st.seriKurulum
    val aktif = st.seriler.firstOrNull { it.id == st.aktifSeriId }
    when {
        kurulum != null -> SeriKurulumEkrani(st, kurulum, vm)
        aktif != null -> SeriIslemEkrani(st, aktif, vm)
        else -> SeriListesi(st, vm)
    }
}

@Composable
private fun SeriListesi(st: UiState, vm: AppViewModel) {
    var silinecek by remember { mutableStateOf<String?>(null) }
    val tarih = remember { SimpleDateFormat("d.MM.yyyy", Locale.forLanguageTag("tr")) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Seri dava", "Aynı cevap, farklı davacı · telefonda", onBack = { vm.go(Screen.HOME) })
        ScreenColumn {
            Text(
                "Aynı işleme karşı açılan, yalnızca davacıları farklı davalarda: örnek dava dilekçesi ve Claude'un hazırladığı nihai cevap bir kez kaydedilir. " +
                    "Her yeni dava dilekçesi önce örnekle kıyaslanır, sonra cevapta yalnızca davacı bilgileri değiştirilir. Yapay zekâ kullanılmaz.",
                style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
            )
            PrimaryButton("Yeni seri", vm::seriYeni, Modifier.fillMaxWidth(), enabled = st.busy == null, icon = Ikon.Arti)
            if (st.seriler.isEmpty()) Text("Henüz seri yok.", style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk)
            st.seriler.sortedByDescending { it.olusturma }.forEach { s ->
                AppCard(onClick = { vm.seriAc(s.id) }) {
                    Text(s.ad, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Örnek davacı: ${s.ornekAlanlar[Alan.AD].orEmpty()} · ${tarih.format(Date(s.olusturma))}",
                        style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Aç ›", style = MaterialTheme.typography.bodyMedium, color = Renk.Lacivert, modifier = Modifier.weight(1f))
                        TextButton(onClick = { silinecek = s.id }) { Text("Sil", color = Renk.Kirmizi) }
                    }
                }
            }
        }
    }
    silinecek?.let { id ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Seri silinsin mi?") },
            text = { Text("Örnek dilekçe ve cevap şablonu telefondan silinir. Kaydettiğiniz cevap dilekçeleri etkilenmez.") },
            confirmButton = { TextButton(onClick = { vm.seriSil(id); silinecek = null }) { Text("Sil", color = Renk.Kirmizi) } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun SeriKurulumEkrani(st: UiState, k: SeriKurulum, vm: AppViewModel) {
    val busy = st.busy != null
    val davaSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::seriDavaSec) }
    val cevapSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::seriCevapSec) }
    var yapistir by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Yeni seri", "Örnek dava + nihai cevap", onBack = vm::seriKurulumKapat)
        ScreenColumn {
            OutlinedTextField(
                value = k.ad, onValueChange = vm::seriAdi, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Seri adı (ör. Ek ödeme kesintisi davaları)") }, shape = RoundedCornerShape(12.dp),
            )
            AppCard {
                SectionLabel("1. Örnek dava dilekçesi")
                Text(if (k.davaAdi.isBlank()) "Cevabı hazırlanmış davanın dava dilekçesi (PDF, Word, UDF)." else "✓ ${k.davaAdi}", style = MaterialTheme.typography.bodySmall)
                SecondaryButton(if (k.davaAdi.isBlank()) "Dava dilekçesini seç" else "Değiştir", { davaSec.launch(arrayOf("*/*")) }, enabled = !busy, icon = Ikon.DosyaEkle)
            }
            AppCard {
                SectionLabel("2. Claude'un nihai cevap dilekçesi")
                Text(if (k.cevapAdi.isBlank()) "Gerçek isimlerle açılmış, son hâli (Word ya da UDF olarak kaydettiğiniz dosya ya da metin)." else "✓ ${k.cevapAdi}", style = MaterialTheme.typography.bodySmall)
                SecondaryButton(if (k.cevapAdi.isBlank()) "Cevap dosyasını seç" else "Değiştir", { cevapSec.launch(arrayOf("*/*")) }, enabled = !busy, icon = Ikon.DosyaEkle)
                OutlinedTextField(
                    value = yapistir, onValueChange = { yapistir = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp),
                    placeholder = { Text("…ya da cevap metnini buraya yapıştırın") }, shape = RoundedCornerShape(12.dp), maxLines = 6,
                )
                if (yapistir.isNotBlank()) SecondaryButton("Yapıştırılan metni kullan", { vm.seriCevapYapistir(yapistir); yapistir = "" })
            }
            if (k.davaMetni.isNotBlank() && k.cevapMetni.isNotBlank()) {
                AppCard {
                    SectionLabel("3. Değişecek bilgiler")
                    Text(
                        "Davacı bilgileri dava dilekçesinden, mahkeme ve esas no cevaptan çekildi. Cevapta yazıldığı biçimle aynı olmalı; gerekirse düzeltin.",
                        style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                    )
                    Alan.entries.forEach { alan ->
                        val n = k.bulunan[alan] ?: 0
                        OutlinedTextField(
                            value = k.alanlar[alan].orEmpty(), onValueChange = { vm.seriKurulumAlan(alan, it) }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(alan.ad) }, shape = RoundedCornerShape(12.dp), maxLines = 3,
                            supportingText = {
                                Text(
                                    if (k.alanlar[alan].isNullOrBlank()) "Boş: değiştirilmeyecek" else if (n == 0) "Cevapta bulunamadı: değiştirilmeyecek" else "Cevapta $n yerde değişecek",
                                    color = if (n == 0) Renk.Kirmizi else Renk.Soluk,
                                )
                            },
                        )
                    }
                }
                PrimaryButton("Seriyi kaydet", vm::seriKaydet, Modifier.fillMaxWidth(), enabled = !busy && (k.bulunan[Alan.AD] ?: 0) > 0, icon = Ikon.Kaydet)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriIslemEkrani(st: UiState, seri: tr.avukatasistan.seri.SeriKaydi, vm: AppViewModel) {
    val context = LocalContext.current
    val busy = st.busy != null
    var udf by rememberSaveable { mutableStateOf(false) }
    val dilekceSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) vm.seriTopluIsle(it) }
    val klasorSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { u -> vm.seriKlasoreKaydet(u, udf) } }
    var tekMetin by remember { mutableStateOf("") }
    val tekKaydet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(if (udf) UDF_MIME else DOCX_MIME)) { uri ->
        uri?.let { writeToUri(context, it, if (udf) UdfWriter.write(tekMetin) else DocxWriter.write(tekMetin)) }
    }
    val sonuclar = st.seriSonuclari
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(seri.ad, "Örnek davacı: ${seri.ornekAlanlar[Alan.AD].orEmpty()}", onBack = vm::seriKapat)
        ScreenColumn {
            PrimaryButton("Dava dilekçelerini seç (birden çok)", { dilekceSec.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy, icon = Ikon.DosyaEkle)
            if (sonuclar.isNotEmpty()) {
                val hazir = sonuclar.count { it.hazir }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Biçim:", style = MaterialTheme.typography.bodyMedium)
                    ChoiceChip("Word", !udf) { udf = false }
                    ChoiceChip("UDF", udf) { udf = true }
                }
                PrimaryButton("Hazır olanları klasöre kaydet ($hazir)", { klasorSec.launch(null) }, Modifier.fillMaxWidth(), enabled = !busy && hazir > 0, icon = Ikon.Kaydet)
                TumuneUygula(seri, vm, busy)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${sonuclar.size} dilekçe · ${sonuclar.count { it.kiyas.durum == Kiyas.Durum.AYNI && it.hata == null }} aynı · $hazir hazır",
                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                    )
                    var temizleOnay by remember { mutableStateOf(false) }
                    TextButton(onClick = { if (hazir > 0) temizleOnay = true else vm.seriSonuclariTemizle() }, enabled = !busy) { Text("Temizle") }
                    if (temizleOnay) AlertDialog(
                        onDismissRequest = { temizleOnay = false },
                        title = { Text("Sonuçlar temizlensin mi?") },
                        text = { Text("$hazir hazır cevap dilekçesi listeden silinir. Klasöre kaydetmediyseniz yeniden üretmeniz gerekir.") },
                        confirmButton = { TextButton(onClick = { temizleOnay = false; vm.seriSonuclariTemizle() }) { Text("Temizle", color = Renk.Kirmizi) } },
                        dismissButton = { TextButton(onClick = { temizleOnay = false }) { Text("Vazgeç") } },
                    )
                }
                sonuclar.forEachIndexed { i, r ->
                    SonucKarti(i, r, tr.avukatasistan.seri.SablonMotoru.alanlar(seri.sablon), vm, busy) { metin, ad ->
                        tekMetin = metin
                        tekKaydet.launch(ad.substringBeforeLast('.') + "-cevap" + if (udf) ".udf" else ".docx")
                    }
                }
            } else {
                Text(
                    "Dava dilekçeleri telefonda okunur ve örnek dilekçeyle kıyaslanır. Mahkeme ve esas no dava dilekçesinde yoksa (nöbetçi mahkemeye yazılmışsa) tebligattan girilir.",
                    style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                )
            }
        }
    }
}

/** Mahkemeyi (ya da başka bir bilgiyi) bütün dilekçelere birden uygulamak için. */
@Composable
private fun TumuneUygula(seri: tr.avukatasistan.seri.SeriKaydi, vm: AppViewModel, busy: Boolean) {
    if (Alan.MAHKEME !in tr.avukatasistan.seri.SablonMotoru.alanlar(seri.sablon)) return
    var mahkeme by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = mahkeme, onValueChange = { mahkeme = it }, modifier = Modifier.weight(1f), singleLine = true,
            label = { Text("Mahkeme (tümüne)") }, shape = RoundedCornerShape(12.dp),
        )
        // Odak alanda kalırsa liste her güncellendiğinde ekran bu alana geri kayıyor: uygulayınca odak bırakılır.
        val odak = androidx.compose.ui.platform.LocalFocusManager.current
        TextButton(onClick = { vm.seriTumuneUygula(Alan.MAHKEME, mahkeme); odak.clearFocus() }, enabled = !busy && mahkeme.isNotBlank()) { Text("Uygula") }
    }
}

@Composable
private fun SonucKarti(i: Int, r: SeriSonuc, sablonAlanlari: Set<Alan>, vm: AppViewModel, busy: Boolean, kaydet: (String, String) -> Unit) {
    var acik by rememberSaveable(r.dosyaAdi, i) { mutableStateOf(r.kiyas.durum != Kiyas.Durum.AYNI || r.doldurma.eksik.isNotEmpty()) }
    var onizle by rememberSaveable(r.dosyaAdi, i) { mutableStateOf(false) }
    val (durum, ton) = when {
        r.hata != null -> "Okunamadı" to Ton.TEHLIKE
        r.kiyas.durum == Kiyas.Durum.FARKLI && !r.onaylandi -> "Farklı (%${(r.kiyas.benzerlik * 100).toInt()})" to Ton.TEHLIKE
        r.kiyas.durum == Kiyas.Durum.KUCUK_FARK && !r.onaylandi -> "Küçük fark (%${(r.kiyas.benzerlik * 100).toInt()})" to Ton.DIKKAT
        r.doldurma.eksik.isNotEmpty() -> "Bilgi eksik" to Ton.DIKKAT
        r.hazir -> (if (r.onaylandi) "Hazır (farka rağmen)" else "Aynı · hazır") to Ton.IYI
        else -> "Bekliyor" to Ton.DIKKAT
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.alanlar[Alan.AD] ?: r.dosyaAdi, style = MaterialTheme.typography.titleSmall)
                Text(r.dosyaAdi, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
            }
            Pill(durum, ton)
        }
        r.hata?.let { Notice("Dilekçe okunamadı: $it", Ton.TEHLIKE); return@AppCard }
        TextButton(onClick = { acik = !acik }) { Text(if (acik) "Ayrıntıları gizle" else "Ayrıntılar") }
        if (!acik) return@AppCard

        // Farklar: örnekte olup yenide olmayan / yenide olup örnekte olmayan cümleler.
        if (r.kiyas.farklar.isNotEmpty()) {
            Text("Örnek dilekçeden farklar (${r.kiyas.farklar.size})", style = MaterialTheme.typography.titleSmall)
            r.kiyas.farklar.take(20).forEach { f ->
                Column(
                    Modifier.fillMaxWidth().background(Renk.Zemin, RoundedCornerShape(10.dp)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (f.ornek.isNotEmpty()) Text("Örnekte: " + f.ornek.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = Renk.Kirmizi)
                    if (f.yeni.isNotEmpty()) Text("Bu dilekçede: " + f.yeni.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = Renk.YesilYazi)
                }
            }
            if (r.kiyas.farklar.size > 20) Text("… ve ${r.kiyas.farklar.size - 20} fark daha", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
            if (!r.onaylandi) SecondaryButton("Yine de üret", { vm.seriYineDeUret(i) }, enabled = !busy)
        }

        // Çekilen bilgiler: eksikler ve düzeltmeler.
        Text("Davacı bilgileri", style = MaterialTheme.typography.titleSmall)
        val gerekli = sablonAlanlari + r.doldurma.eksik
        // Davaya özgü bilgiler (esas no, mahkeme) önce: yüzlerce dilekçede çoğunlukla yalnızca bunlar doldurulur.
        // Sıra sabit kalmalı; değere göre sıralansa yazarken alan yer değiştirip odak kaçardı.
        Alan.entries.filter { it in gerekli }.sortedBy { if (it == Alan.ESAS) 0 else if (it == Alan.MAHKEME) 1 else 2 }.forEach { alan ->
            // Yazılan değer hemen uygulanır (yüzlerce dilekçede ayrı "Uygula" düğmesi yorucu olurdu).
            OutlinedTextField(
                value = r.alanlar[alan].orEmpty(), onValueChange = { vm.seriSonucAlan(i, alan, it) }, modifier = Modifier.fillMaxWidth(), maxLines = 3,
                label = { Text(alan.ad) }, shape = RoundedCornerShape(12.dp),
                isError = alan in r.doldurma.eksik,
            )
        }
        if (r.doldurma.eskiKalanlar.isNotEmpty()) Notice(
            "Örnek davacıya ait bilgi cevapta hâlâ geçiyor: ${r.doldurma.eskiKalanlar.joinToString()}. Önizlemede kontrol edip düzeltin.", Ton.TEHLIKE,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(if (onizle) "Önizlemeyi kapat" else "Önizle", { onizle = !onizle })
            if (r.hazir) PrimaryButton("Kaydet", { kaydet(r.doldurma.metin, r.dosyaAdi) }, icon = Ikon.Kaydet)
        }
        if (onizle) Text(
            r.doldurma.metin, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth().background(Renk.Zemin, RoundedCornerShape(10.dp)).padding(10.dp),
        )
    }
}
