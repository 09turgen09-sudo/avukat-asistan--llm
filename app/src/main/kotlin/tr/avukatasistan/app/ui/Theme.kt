package tr.avukatasistan.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Arayüz renkleri (tasarım: kâğıt zemin, lacivert ana renk, pirinç vurgu). */
object Renk {
    val Zemin = Color(0xFFF6F5F1)
    val Yuzey = Color(0xFFFFFFFF)
    val Murekkep = Color(0xFF16202E)
    val Soluk = Color(0xFF5B6472)
    val Lacivert = Color(0xFF1F3A5F)
    val LacivertAcik = Color(0xFFE6ECF4)
    val Pirinc = Color(0xFF8A6D3B)
    val PirincKoyu = Color(0xFF6B4E16)
    val PirincAcik = Color(0xFFFFF8EB)
    val PirincCizgi = Color(0xFFF0DFBC)
    val Cizgi = Color(0xFFE7E4DC)
    val CizgiKoyu = Color(0xFFD5D1C6)
    val Yesil = Color(0xFF2E7D57)
    val YesilAcik = Color(0xFFE3EFE8)
    val YesilYazi = Color(0xFF1E5A3F)
    val Kirmizi = Color(0xFFB3261E)
    val KirmiziAcik = Color(0xFFFCEDEC)
    val Gri = Color(0xFFEAE7DF)
}

private val Colors = lightColorScheme(
    primary = Renk.Lacivert,
    onPrimary = Color.White,
    primaryContainer = Renk.LacivertAcik,
    onPrimaryContainer = Renk.Lacivert,
    secondary = Renk.Pirinc,
    onSecondary = Color.White,
    secondaryContainer = Renk.LacivertAcik,
    onSecondaryContainer = Renk.Lacivert,
    background = Renk.Zemin,
    onBackground = Renk.Murekkep,
    surface = Renk.Zemin,
    onSurface = Renk.Murekkep,
    surfaceVariant = Renk.Gri,
    onSurfaceVariant = Renk.Soluk,
    surfaceContainer = Renk.Yuzey,
    surfaceContainerLow = Renk.Yuzey,
    surfaceContainerHigh = Renk.Yuzey,
    surfaceContainerHighest = Renk.Gri,
    outline = Renk.CizgiKoyu,
    outlineVariant = Renk.Cizgi,
    error = Renk.Kirmizi,
)

private val Baslik = FontFamily.Serif

private val Type = Typography().let { t ->
    t.copy(
        headlineSmall = TextStyle(fontFamily = Baslik, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontFamily = Baslik, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = t.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
        labelSmall = t.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
    )
}

@Composable
fun AvukatTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Colors, typography = Type, content = content)
