package tr.avukatasistan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import tr.avukatasistan.export.DocxWriter
import tr.avukatasistan.export.UdfWriter
import tr.avukatasistan.yazim.YazimBulgusu

/** Yazım hatası ve tapaj denetimi: bulgular listelenir, avukat seçer, düzeltilmiş metin ve yapılan düzeltmeler listesi. */
@Composable
fun YazimScreen(st: UiState, vm: AppViewModel) {
    val y = st.yazim
    val context = LocalContext.current
    val dosyaSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::yazimDosyaSec) }
    var kayit by remember { mutableStateOf("") }
    val word = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX_MIME)) { u -> u?.let { writeToUri(context, it, DocxWriter.write(kayit)) } }
    val udf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UDF_MIME)) { u -> u?.let { writeToUri(context, it, UdfWriter.write(kayit)) } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Yazım denetimi", y?.kaynak ?: "Sözlük ve kurallar · telefonda", onBack = vm::yazimKapat)
        ScreenColumn {
            if (y == null) {
                Text(
                    "Dilekçe, mütalaa, bilgi notu ya da herhangi bir evrakı seçin. Yazım hataları ve tapaj (yinelenen kelime, boşluk, noktalama, " +
                        "kapanmamış parantez, cümle başı küçük harf) bulunur; düzeltmeler siz onaylayınca uygulanır.",
                    style = MaterialTheme.typography.bodySmall, color = Renk.Soluk,
                )
                PrimaryButton("Belge seç", { dosyaSec.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = st.busy == null, icon = Ikon.DosyaEkle)
                return@ScreenColumn
            }
            val duzeltilebilir = y.bulgular.count { it.oneri != null }
            Notice(
                if (y.bulgular.isEmpty()) "Hata bulunamadı." else "${y.bulgular.size} bulgu: $duzeltilebilir düzeltme önerisi, ${y.bulgular.size - duzeltilebilir} uyarı. " +
                    "Özel isimler ve hukuk terimleri sözlükte olmayabilir; öneriyi onaylamadan önce bakın.",
                if (y.bulgular.isEmpty()) Ton.IYI else Ton.BILGI,
            )
            YazimBulgusu.Tur.entries.forEach { tur ->
                val grup = y.bulgular.withIndex().filter { it.value.tur == tur }
                if (grup.isEmpty()) return@forEach
                Text("${tur.ad} (${grup.size})", style = MaterialTheme.typography.titleSmall)
                grup.forEach { (i, b) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (b.oneri != null) Checkbox(checked = i in y.secili, onCheckedChange = { vm.yazimSecim(i, it) })
                        Column(Modifier.weight(1f).padding(start = if (b.oneri == null) 12.dp else 0.dp)) {
                            Text(buildAnnotatedString {
                                val (once, sonra) = onizleme(y.metin, b)
                                withStyle(SpanStyle(color = Renk.Kirmizi, textDecoration = if (b.oneri != null) TextDecoration.LineThrough else null)) { append(once) }
                                sonra?.let { append("  →  "); withStyle(SpanStyle(color = Renk.YesilYazi, fontWeight = FontWeight.Bold)) { append(it) } }
                            }, style = MaterialTheme.typography.bodyMedium)
                            Text("${b.aciklama} · …${baglam(y.metin, b)}…", style = MaterialTheme.typography.bodySmall, color = Renk.Soluk, maxLines = 2)
                        }
                    }
                }
            }
            if (duzeltilebilir > 0) PrimaryButton("Seçilen düzeltmeleri uygula (${y.secili.size})", vm::yazimUygula, Modifier.fillMaxWidth(), enabled = y.secili.isNotEmpty())
            y.duzeltilmis?.let { d ->
                AppCard {
                    SectionLabel("Yapılan düzeltmeler (${y.uygulananlar.size})")
                    y.uygulananlar.forEach { b -> val (once, sonra) = onizleme(y.metin, b); Text("• $once → ${sonra.orEmpty()}  (${b.tur.ad})", style = MaterialTheme.typography.bodySmall) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Kopyala", { copyToClipboard(context, "Düzeltilmiş metin", d) }, icon = Ikon.Kopyala)
                    SecondaryButton("Word", { kayit = d; word.launch("duzeltilmis.docx") }, icon = Ikon.Kaydet)
                    SecondaryButton("UDF", { kayit = d; udf.launch("duzeltilmis.udf") }, icon = Ikon.Kaydet)
                }
                if (y.taslagaYaz) PrimaryButton("Taslağa uygula", vm::yazimTaslagaYaz, Modifier.fillMaxWidth())
                AppCard { Text(d, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/** Boşluk düzeltmelerinin listede görünür olması için. */
private fun gorunur(s: String) = s.replace(" ", "·").replace("\t", "→")

private fun baglam(metin: String, b: YazimBulgusu): String =
    metin.substring(maxOf(0, b.baslangic - 25), minOf(metin.length, b.bitis + 25)).replace(Regex("\\s+"), " ")


/**
 * Noktalama ve boşluk düzeltmelerinde yalnızca "." görmek anlamsız: bulguyu çevreleyen kelimelerle birlikte gösterir
 * ("sabittir.Ayrıca → sabittir. Ayrıca").
 */
private fun onizleme(metin: String, b: YazimBulgusu): Pair<String, String?> {
    if (b.tur == YazimBulgusu.Tur.YAZIM || b.tur == YazimBulgusu.Tur.BUYUK_HARF) return b.metin to b.oneri
    fun sola(i: Int): Int { var k = i; while (k > 0 && !metin[k - 1].isWhitespace() && i - k < 30) k--; return k }
    fun saga(i: Int): Int { var k = i; while (k < metin.length && !metin[k].isWhitespace() && k - i < 30) k++; return k }
    // Bulgu boşlukla başlıyor ya da bitiyorsa (çift boşluk, " ,") bir önceki / sonraki kelime de alınır.
    val s = sola(b.baslangic).let { if (it == b.baslangic) sola(it - metin.substring(0, it).takeLastWhile { c -> c == ' ' }.length) else it }
    val e = saga(b.bitis).let { if (it == b.bitis) saga(it + metin.substring(it).takeWhile { c -> c == ' ' }.length) else it }
    val once = metin.substring(s, e)
    val sonra = b.oneri?.let { metin.substring(s, b.baslangic) + it + metin.substring(b.bitis, e) }
    // Boşluk bulgularında boşluklar "·" ile görünür kılınır; diğerlerinde metin olduğu gibi okunur.
    val goster = { t: String -> t.replace('\n', ' ').let { if (b.tur == YazimBulgusu.Tur.BOSLUK) gorunur(it) else it } }
    return goster(once) to sonra?.let(goster)
}
