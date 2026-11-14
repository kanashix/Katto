package dev.katto.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
/** The user's four swatches are the complete app palette, including semantic roles. */
object KattoPalette {
    const val tealHex = "#04704E"
    const val barleyHex = "#FFF3C3"
    const val mercuryHex = "#DEE9E3"
    const val fireflyHex = "#032F32"
    val teal = Color(0xFF04704E)
    val barley = Color(0xFFFFF3C3)
    val mercury = Color(0xFFDEE9E3)
    val firefly = Color(0xFF032F32)
    val hexes = listOf(tealHex, barleyHex, mercuryHex, fireflyHex)
}

// Older backups retain their original color strings. Render them in the approved
// palette without changing category IDs, entries, or the stored backup format.
fun paletteHex(value: String): String = value.uppercase().let { hex ->
    if (hex in KattoPalette.hexes) hex else KattoPalette.hexes[Math.floorMod(hex.hashCode(), KattoPalette.hexes.size)]
}
fun hexColor(value: String): Color = when (paletteHex(value)) {
    KattoPalette.barleyHex -> KattoPalette.barley
    KattoPalette.mercuryHex -> KattoPalette.mercury
    KattoPalette.fireflyHex -> KattoPalette.firefly
    else -> KattoPalette.teal
}
fun paletteForeground(background: Color): Color =
    if (background == KattoPalette.barley || background == KattoPalette.mercury) KattoPalette.firefly else KattoPalette.barley

private val satoshi = FontFamily(
    Font(R.font.satoshi_regular, FontWeight.Normal),
    Font(R.font.satoshi_medium, FontWeight.Medium),
    Font(R.font.satoshi_bold, FontWeight.Bold),
)
private val materialType = Typography()
private val kattoType = Typography(
    displayLarge = materialType.displayLarge.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    displayMedium = materialType.displayMedium.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    displaySmall = materialType.displaySmall.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    headlineLarge = materialType.headlineLarge.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    headlineMedium = materialType.headlineMedium.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    headlineSmall = materialType.headlineSmall.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    titleLarge = materialType.titleLarge.copy(fontFamily = satoshi, fontWeight = FontWeight.Bold),
    titleMedium = materialType.titleMedium.copy(fontFamily = satoshi, fontWeight = FontWeight.Medium),
    titleSmall = materialType.titleSmall.copy(fontFamily = satoshi, fontWeight = FontWeight.Medium),
    bodyLarge = materialType.bodyLarge.copy(fontFamily = satoshi),
    bodyMedium = materialType.bodyMedium.copy(fontFamily = satoshi),
    bodySmall = materialType.bodySmall.copy(fontFamily = satoshi),
    labelLarge = materialType.labelLarge.copy(fontFamily = satoshi, fontWeight = FontWeight.Medium),
    labelMedium = materialType.labelMedium.copy(fontFamily = satoshi, fontWeight = FontWeight.Medium),
    labelSmall = materialType.labelSmall.copy(fontFamily = satoshi, fontWeight = FontWeight.Medium),
)

@Composable
fun KattoTheme(content: @Composable () -> Unit) {
    val light = lightColorScheme(
        primary = KattoPalette.teal, onPrimary = KattoPalette.barley,
        primaryContainer = KattoPalette.mercury, onPrimaryContainer = KattoPalette.firefly,
        inversePrimary = KattoPalette.barley,
        secondary = KattoPalette.firefly, onSecondary = KattoPalette.barley,
        secondaryContainer = KattoPalette.mercury, onSecondaryContainer = KattoPalette.firefly,
        tertiary = KattoPalette.teal, onTertiary = KattoPalette.barley,
        tertiaryContainer = KattoPalette.barley, onTertiaryContainer = KattoPalette.firefly,
        background = KattoPalette.barley, onBackground = KattoPalette.firefly,
        surface = KattoPalette.barley, onSurface = KattoPalette.firefly,
        surfaceVariant = KattoPalette.mercury, onSurfaceVariant = KattoPalette.firefly,
        surfaceTint = KattoPalette.teal, inverseSurface = KattoPalette.firefly, inverseOnSurface = KattoPalette.barley,
        surfaceBright = KattoPalette.barley, surfaceDim = KattoPalette.mercury,
        outline = KattoPalette.teal, outlineVariant = KattoPalette.mercury,
        surfaceContainer = KattoPalette.mercury, surfaceContainerLowest = KattoPalette.barley,
        surfaceContainerLow = KattoPalette.mercury, surfaceContainerHigh = KattoPalette.mercury,
        surfaceContainerHighest = KattoPalette.mercury,
        error = KattoPalette.firefly, onError = KattoPalette.barley,
        errorContainer = KattoPalette.barley, onErrorContainer = KattoPalette.firefly,
        scrim = KattoPalette.firefly,
    )
    val dark = darkColorScheme(
        primary = KattoPalette.barley, onPrimary = KattoPalette.firefly,
        primaryContainer = KattoPalette.mercury, onPrimaryContainer = KattoPalette.firefly,
        inversePrimary = KattoPalette.teal,
        secondary = KattoPalette.mercury, onSecondary = KattoPalette.firefly,
        secondaryContainer = KattoPalette.teal, onSecondaryContainer = KattoPalette.barley,
        tertiary = KattoPalette.barley, onTertiary = KattoPalette.firefly,
        tertiaryContainer = KattoPalette.teal, onTertiaryContainer = KattoPalette.barley,
        background = KattoPalette.firefly, onBackground = KattoPalette.barley,
        surface = KattoPalette.firefly, onSurface = KattoPalette.barley,
        surfaceVariant = KattoPalette.teal, onSurfaceVariant = KattoPalette.barley,
        surfaceTint = KattoPalette.firefly, inverseSurface = KattoPalette.barley, inverseOnSurface = KattoPalette.firefly,
        surfaceBright = KattoPalette.teal, surfaceDim = KattoPalette.firefly,
        outline = KattoPalette.mercury, outlineVariant = KattoPalette.teal,
        surfaceContainer = KattoPalette.teal, surfaceContainerLowest = KattoPalette.firefly,
        surfaceContainerLow = KattoPalette.teal, surfaceContainerHigh = KattoPalette.teal,
        surfaceContainerHighest = KattoPalette.teal,
        error = KattoPalette.barley, onError = KattoPalette.firefly,
        errorContainer = KattoPalette.mercury, onErrorContainer = KattoPalette.firefly,
        scrim = KattoPalette.firefly,
    )
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = kattoType, content = content)
    }
}
