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
@Composable fun KattoTheme(content: @Composable () -> Unit) {
    val light = lightColorScheme(primary=Color(0xFF275C45), onPrimary=Color.White, primaryContainer=Color(0xFFDCEBDC), onPrimaryContainer=Color(0xFF123723), secondary=Color(0xFF79533E), secondaryContainer=Color(0xFFF9DCCB), onSecondaryContainer=Color(0xFF382617), background=Color(0xFFF8F8F4), onBackground=Color(0xFF202B24), surface=Color(0xFFF8F8F4), onSurface=Color(0xFF202B24), surfaceVariant=Color(0xFFE4E8DF), onSurfaceVariant=Color(0xFF48554B), outline=Color(0xFF737E74), surfaceContainer=Color(0xFFF0F1EA), surfaceContainerLow=Color(0xFFF3F4EF), surfaceContainerHigh=Color(0xFFE9ECE3), surfaceContainerHighest=Color(0xFFE4E8DF), error=Color(0xFFA92F2B))
    val dark = darkColorScheme(primary=Color(0xFFA8D5B7), onPrimary=Color(0xFF0F3824), primaryContainer=Color(0xFF274C35), onPrimaryContainer=Color(0xFFDCEBDC), secondary=Color(0xFFECA98B), secondaryContainer=Color(0xFF503A2D), onSecondaryContainer=Color(0xFFFFDBC7), background=Color(0xFF141C17), surface=Color(0xFF141C17), onBackground=Color(0xFFE1E9DF), onSurface=Color(0xFFE1E9DF), surfaceVariant=Color(0xFF28352C), onSurfaceVariant=Color(0xFFBFCABE), outline=Color(0xFF899789), surfaceContainer=Color(0xFF1C2820), surfaceContainerLow=Color(0xFF19231D), surfaceContainerHigh=Color(0xFF243128), surfaceContainerHighest=Color(0xFF2D3A31), error=Color(0xFFFFB4AB))
    MaterialTheme(colorScheme=if(isSystemInDarkTheme()) dark else light, content=content)
}
