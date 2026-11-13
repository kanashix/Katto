package dev.katto.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

object Space { val xs=4.dp; val sm=8.dp; val md=16.dp; val lg=24.dp; val xl=32.dp; val xxl=48.dp; val huge=64.dp }
val br = Locale.forLanguageTag("pt-BR")
fun money(value: Long): String = NumberFormat.getCurrencyInstance(br).format(BigDecimal.valueOf(value, 2))
fun amountOf(text: String): Long {
    val clean = text.trim().replace("R$", "").replace(" ", "")
    require(clean.matches(Regex("[0-9]+([,.][0-9]{1,2})?"))) { "Use um valor como 1234,56, sem separador de milhar." }
    return BigDecimal(clean.replace(',', '.')).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact().also {
        require(it in 1..999_999_999_99L) { "O valor deve ser maior que zero e menor que R$ 1 bilhão." }
    }
}
fun hexColor(value: String): Color = runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(Color(0xFF607D6A))
@Composable
fun KattoTheme(content: @Composable () -> Unit) {
    val light = lightColorScheme(
        primary = Color(0xFF235A43), onPrimary = Color.White,
        primaryContainer = Color(0xFFDDEDE3), onPrimaryContainer = Color(0xFF173D2C),
        secondary = Color(0xFF705A91), onSecondary = Color.White,
        secondaryContainer = Color(0xFFEAE4F4), onSecondaryContainer = Color(0xFF382A4F),
        tertiary = Color(0xFF865342), tertiaryContainer = Color(0xFFF5DFD2),
        background = Color(0xFFF5F6F3), onBackground = Color(0xFF1D2923),
        surface = Color(0xFFF5F6F3), onSurface = Color(0xFF1D2923),
        surfaceVariant = Color(0xFFE6EAE4), onSurfaceVariant = Color(0xFF536158),
        outline = Color(0xFF748178), outlineVariant = Color(0xFFDCE3DB),
        surfaceContainer = Color(0xFFEDF1EB), surfaceContainerLow = Color.White,
        surfaceContainerHigh = Color(0xFFE7EDE5), surfaceContainerHighest = Color(0xFFE0E8DE),
        error = Color(0xFFA92F2B),
    )
    val dark = darkColorScheme(
        primary = Color(0xFFA8D5B7), onPrimary = Color(0xFF133B28),
        primaryContainer = Color(0xFF274D39), onPrimaryContainer = Color(0xFFDDEDE3),
        secondary = Color(0xFFD0BDEB), onSecondary = Color(0xFF392951),
        secondaryContainer = Color(0xFF49385F), onSecondaryContainer = Color(0xFFEAE4F4),
        tertiary = Color(0xFFE9B99E), tertiaryContainer = Color(0xFF624534),
        background = Color(0xFF141C17), onBackground = Color(0xFFE2EAE1),
        surface = Color(0xFF141C17), onSurface = Color(0xFFE2EAE1),
        surfaceVariant = Color(0xFF2A382F), onSurfaceVariant = Color(0xFFC1CCC1),
        outline = Color(0xFF8A998B), outlineVariant = Color(0xFF3B4B3F),
        surfaceContainer = Color(0xFF1E2B22), surfaceContainerLow = Color(0xFF1A261E),
        surfaceContainerHigh = Color(0xFF27362B), surfaceContainerHighest = Color(0xFF304133),
        error = Color(0xFFFFB4AB),
    )
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
