package tr.avukatasistan.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tr.avukatasistan.draft.PetitionTemplate
import tr.avukatasistan.draft.PetitionTemplates
import tr.avukatasistan.handoff.YargiKolu

/** Menüde yargı kollarının sırası ve kısa adları. */
val KolSirasi = listOf(YargiKolu.IDARI, YargiKolu.CEZA, YargiKolu.HUKUK, YargiKolu.GENEL)

fun YargiKolu.kisaAd(): String = when (this) {
    YargiKolu.IDARI -> "İdari"
    YargiKolu.CEZA -> "Ceza"
    YargiKolu.HUKUK -> "Hukuk"
    YargiKolu.GENEL -> "Mütalaa ve diğer"
}

private val AltGrupSirasi = listOf(
    "Dava ve cevap", "Soruşturma", "Koruma tedbirleri", "Kovuşturma", "Yargılama sırasında", "Başvuru ve ara kararlar",
    "Aile", "İş", "Kira ve taşınmaz", "Tazminat ve tüketici", "İcra", "Kanun yolu", "İnfaz", "Mütalaa ve not", "Başvurular",
)

/** Şablonları alt gruplara ayırır (menü sırasıyla). */
fun gruplar(list: List<PetitionTemplate>): List<Pair<String, List<PetitionTemplate>>> =
    list.groupBy { it.altGrup }.toList().sortedBy { (g, _) -> AltGrupSirasi.indexOf(g).let { if (it < 0) 99 else it } }

/** Ada ya da dayanağa göre arama (Türkçe küçük harf). */
fun ara(list: List<PetitionTemplate>, q: String): List<PetitionTemplate> {
    val k = q.trim().lowercase(TR)
    if (k.isEmpty()) return list
    return list.filter { "${it.ad} ${it.dayanak} ${it.altGrup}".lowercase(TR).contains(k) }
}

/** Gruplanmış şablon listesi (kart içinde radyo satırları). */
@Composable
fun TemplateGroups(templates: List<PetitionTemplate>, selectedId: String?, onSelect: (PetitionTemplate) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        gruplar(templates).forEach { (grup, items) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(grup)
                AppCard(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Column {
                        items.forEachIndexed { i, t ->
                            TemplateRow(t, t.id == selectedId) { onSelect(t) }
                            if (i < items.lastIndex) HorizontalDivider(color = Renk.Cizgi)
                        }
                    }
                }
            }
        }
        if (templates.isEmpty()) Text("Eşleşen şablon yok.", style = MaterialTheme.typography.bodyMedium, color = Renk.Soluk)
    }
}

@Composable
private fun TemplateRow(t: PetitionTemplate, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Renk.Lacivert))
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t.ad, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            if (t.dayanak.isNotBlank()) Text(t.dayanak, style = MaterialTheme.typography.bodySmall, color = Renk.Soluk)
        }
    }
}

/** Yargı kolu çipleri + arama + gruplu liste. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateBrowser(selectedId: String?, onSelect: (PetitionTemplate) -> Unit, initialKol: YargiKolu? = null) {
    var kol by rememberSaveable { mutableStateOf(initialKol ?: selectedId?.let { PetitionTemplates.byId(it).kol } ?: YargiKolu.HUKUK) }
    var q by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KolSirasi.forEach { k -> ChoiceChip("${k.kisaAd()} · ${PetitionTemplates.byKol(k).size}", kol == k && q.isBlank()) { kol = k; q = "" } }
        }
        OutlinedTextField(
            value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Tüm şablonlarda ara (ör. istinaf, CMK 173, tahliye)") },
            leadingIcon = { Icon(Ikon.Ara, null, Modifier.size(20.dp)) }, shape = RoundedCornerShape(14.dp),
        )
        val list = if (q.isBlank()) PetitionTemplates.byKol(kol) else ara(PetitionTemplates.all, q)
        TemplateGroups(list, selectedId, onSelect)
    }
}

/** Ürün seçme penceresi (özet ekranında Claude ürünü için). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatePickerDialog(selectedId: String?, onDismiss: () -> Unit, onSelect: (PetitionTemplate) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var kol by rememberSaveable { mutableStateOf(selectedId?.let { PetitionTemplates.byId(it).kol } ?: YargiKolu.HUKUK) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Ne hazırlansın?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KolSirasi.forEach { k -> ChoiceChip(k.kisaAd().substringBefore(' '), kol == k && q.isBlank()) { kol = k; q = "" } }
                }
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Ara") })
                val list = if (q.isBlank()) PetitionTemplates.byKol(kol) else ara(PetitionTemplates.all, q)
                val flat = gruplar(list).flatMap { (g, items) -> listOf<Any>(g) + items }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(flat) { item ->
                        if (item is String) SectionLabel(item, Modifier.padding(top = 10.dp, bottom = 4.dp))
                        else (item as PetitionTemplate).let { t -> TemplateRow(t, t.id == selectedId) { onSelect(t) } }
                    }
                }
            }
        },
    )
}
