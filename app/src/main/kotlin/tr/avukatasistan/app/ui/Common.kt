package tr.avukatasistan.app.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import tr.avukatasistan.mask.MaskingVault

// ───────────────────────── Yapı taşları ─────────────────────────

/** Beyaz, ince çerçeveli kart. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    color: Color = Renk.Yuzey,
    border: Color = Renk.Cizgi,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val m = modifier.fillMaxWidth()
    val body: @Composable () -> Unit = { Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) }
    if (onClick != null) Surface(onClick = onClick, modifier = m, shape = shape, color = color, border = BorderStroke(1.dp, border), content = body)
    else Surface(modifier = m, shape = shape, color = color, border = BorderStroke(1.dp, border), content = body)
}

/** Küçük büyük harfli bölüm etiketi ("AÇIK DOSYA"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Renk.Soluk) {
    Text(text.uppercase(TR), modifier = modifier, style = MaterialTheme.typography.labelSmall, color = color)
}

/** Başlıklı kart (eski "Section" ile aynı kullanım). */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    AppCard(modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

enum class Ton { BILGI, IYI, DIKKAT, TEHLIKE }

private fun Ton.renkler(): Pair<Color, Color> = when (this) {
    Ton.BILGI -> Renk.LacivertAcik to Renk.Lacivert
    Ton.IYI -> Renk.YesilAcik to Renk.YesilYazi
    Ton.DIKKAT -> Renk.PirincAcik to Renk.PirincKoyu
    Ton.TEHLIKE -> Renk.KirmiziAcik to Renk.Kirmizi
}

/** Yuvarlak durum etiketi. */
@Composable
fun Pill(text: String, ton: Ton = Ton.BILGI, icon: ImageVector? = null, dot: Boolean = false) {
    val (bg, fg) = ton.renkler()
    Row(
        Modifier.background(bg, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) Box(Modifier.size(7.dp).background(if (ton == Ton.IYI) Renk.Yesil else fg, CircleShape))
        icon?.let { Icon(it, null, Modifier.size(13.dp), tint = fg) }
        Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

/** Kutu içinde uyarı/bilgi notu. */
@Composable
fun Notice(text: String, ton: Ton = Ton.DIKKAT, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    val (bg, fg) = ton.renkler()
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = bg) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (ton == Ton.IYI) Ikon.KalkanTik else Ikon.Uyari, null, Modifier.size(18.dp), tint = fg)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
                actions?.let { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = it) }
            }
        }
    }
}

@Composable
fun WarningBox(text: String) = Notice(text, Ton.DIKKAT, Modifier.padding(vertical = 4.dp))

/** Ana eylem düğmesi (lacivert, 50 dp). */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 18.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** İkincil düğme (beyaz, çerçeveli). */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFC9D3E1)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Renk.Yuzey, contentColor = Renk.Lacivert),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** Ekran başlığı; [onBack] verilirse geri düğmesi gösterilir. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let { IconButton(onClick = it) { Icon(Ikon.Geri, "Geri", tint = Renk.Murekkep) } }
        Column(Modifier.weight(1f)) {
            Text(title, style = if (onBack != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk) }
        }
        actions()
    }
}

/** Seçim çipi (kategori, mahkeme filtresi). */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(999.dp),
        color = if (selected) Renk.Lacivert else Renk.Yuzey,
        border = BorderStroke(1.dp, if (selected) Renk.Lacivert else Renk.CizgiKoyu),
        modifier = Modifier.heightIn(min = 36.dp),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                text, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.White else Color(0xFF2B3646),
            )
        }
    }
}

/** Liste satırı (başlık + alt satır + sağda ok). */
@Composable
fun ListRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk) }
        }
        if (trailing != null) trailing() else if (onClick != null) Icon(Ikon.Ileri, null, Modifier.size(18.dp), tint = Color(0xFF8A93A0))
    }
}

/** Süren iş kartı: ilerleme, akan çıktı, durdur. */
@Composable
fun BusyCard(b: Busy, onCancel: () -> Unit) {
    AppCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Renk.LacivertAcik, border = Color(0xFFC9D3E1)) {
        Text(b.label + if (b.total > 1) " (${b.step}/${b.total})" else "", style = MaterialTheme.typography.titleSmall, color = Renk.Lacivert)
        if (b.total > 1) LinearProgressIndicator(progress = { b.step.toFloat() / b.total }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        if (b.partial.isNotBlank()) Text(b.partial.takeLast(600), style = MaterialTheme.typography.bodySmall, color = Renk.Murekkep, maxLines = 8)
        if (b.cancellable) Row { Spacer(Modifier.weight(1f)); TextButton(onClick = onCancel) { Text("Durdur", color = Renk.Kirmizi) } }
    }
}

// ───────────────────────── Metin yardımcıları ─────────────────────────

val TR: java.util.Locale = java.util.Locale.forLanguageTag("tr-TR")

private val EtiketStili = SpanStyle(background = Renk.LacivertAcik, color = Renk.Lacivert, fontWeight = FontWeight.SemiBold)
private val GercekStili = SpanStyle(background = Color(0xFFFBEFD5), color = Renk.PirincKoyu)

/** Maskeli metinde [KISI_1] gibi etiketleri vurgular. */
fun highlightTags(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in MaskingVault.PLACEHOLDER.findAll(text)) {
        append(text, last, m.range.first)
        withStyle(EtiketStili) { append(m.value) }
        last = m.range.last + 1
    }
    append(text, last, text.length)
}

/** Gerçek metinde maskelenen değerleri (kasadaki karşılıkları) vurgular. */
fun highlightValues(text: String, values: Collection<String>): AnnotatedString {
    val ranges = mutableListOf<IntRange>()
    for (v in values.filter { it.length >= 3 }.sortedByDescending { it.length }) {
        var i = text.indexOf(v)
        while (i >= 0) {
            val r = i until i + v.length
            if (ranges.none { it.first <= r.last && r.first <= it.last }) ranges += r
            i = text.indexOf(v, i + v.length)
        }
    }
    ranges.sortBy { it.first }
    return buildAnnotatedString {
        var last = 0
        for (r in ranges) {
            append(text, last, r.first)
            withStyle(GercekStili) { append(text.substring(r)) }
            last = r.last + 1
        }
        append(text, last, text.length)
    }
}

// ───────────────────────── Android yardımcıları ─────────────────────────

/** Panoya kopyalar; Android 13+ "hassas içerik" olarak işaretler (pano önizlemesinde görünmez). */
fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    cm.setPrimaryClip(clip)
}

/** Metni Android paylaşım menüsüyle gönderir (ör. Claude uygulamasına). Yalnızca MASKELİ metin verilmelidir. */
fun shareText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, title)
    }
    context.startActivity(Intent.createChooser(send, title))
}

fun displayName(context: Context, uri: android.net.Uri): String =
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "dosya"

/** Kullanıcının seçtiği yere bayt yazar (Belgeyi kaydet). */
fun writeToUri(context: Context, uri: android.net.Uri, bytes: ByteArray) {
    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
}

const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

/** UYAP UDF için kayıtlı bir MIME türü yok; uzantı dosya adından gelir. */
const val UDF_MIME = "application/octet-stream"

/** Ekran alt boşluğu. */
@Composable
fun BottomGap() = Spacer(Modifier.height(24.dp))
