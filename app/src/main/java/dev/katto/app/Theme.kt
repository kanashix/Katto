package dev.katto.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Escuro") }
enum class ThemePalette(val label: String) { ORIGINAL("Original"), BRASA("Brasa"), MARE("Maré"), MUSGO("Musgo") }
object ThemeSettings {
    fun preferences(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("katto-appearance",Context.MODE_PRIVATE)
    fun read(context: Context): ThemeMode = runCatching { ThemeMode.valueOf(preferences(context).getString("mode",ThemeMode.SYSTEM.name)!!) }.getOrDefault(ThemeMode.SYSTEM)
    fun save(context: Context,mode: ThemeMode) { preferences(context).edit().putString("mode",mode.name).apply() }
    fun readPalette(context: Context): ThemePalette = runCatching { ThemePalette.valueOf(preferences(context).getString("palette", ThemePalette.ORIGINAL.name)!!) }.getOrDefault(ThemePalette.ORIGINAL)
    fun savePalette(context: Context, palette: ThemePalette) { preferences(context).edit().putString("palette", palette.name).apply() }
    fun isDark(mode: ThemeMode,systemDark: Boolean): Boolean = when(mode) { ThemeMode.SYSTEM->systemDark;ThemeMode.LIGHT->false;ThemeMode.DARK->true }
}
@Composable fun currentThemeMode(): ThemeMode {
    val context=LocalContext.current
    var mode by remember(context) { mutableStateOf(ThemeSettings.read(context)) }
    DisposableEffect(context) {
        val preferences=ThemeSettings.preferences(context)
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,key -> if(key=="mode") mode=ThemeSettings.read(context) }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return mode
}
@Composable fun currentThemePalette(): ThemePalette {
    val context = LocalContext.current
    var palette by remember(context) { mutableStateOf(ThemeSettings.readPalette(context)) }
    DisposableEffect(context) {
        val preferences = ThemeSettings.preferences(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "palette") palette = ThemeSettings.readPalette(context)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return palette
}
@Composable fun AppearanceSettings() {
    val context=LocalContext.current
    val mode=currentThemeMode()
    val palette = currentThemePalette()
    Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text("Aparência",style=MaterialTheme.typography.titleLarge)
        Text("Escolha o tema ou acompanhe a configuração do Android.",style=MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
            ThemeMode.entries.forEach { option -> FilterChip(selected=mode==option,onClick={ThemeSettings.save(context,option)},label={Text(option.label)}) }
        }
        Text("Paleta de cores", style = MaterialTheme.typography.titleMedium)
        ThemePalette.entries.chunked(2).forEach { options ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                options.forEach { option ->
                    FilterChip(
                        selected = palette == option,
                        onClick = { ThemeSettings.savePalette(context, option) },
                        label = { Text(option.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}
object ShapeTokens {
    val micro=RoundedCornerShape(4.dp)
    val small=RoundedCornerShape(8.dp)
    val control=RoundedCornerShape(12.dp)
    val surface=RoundedCornerShape(16.dp)
    val card=RoundedCornerShape(24.dp)
    val sheet=RoundedCornerShape(32.dp)
}
object ElevationTokens { val none=0.dp;val raised=4.dp;val modal=8.dp }
object MotionTokens { const val fast=120;const val standard=180;const val enter=220;const val exit=160;const val cardPanel=250 }
object Space { val xs=4.dp; val sm=8.dp; val md=16.dp; val lg=24.dp; val xl=32.dp; val xxl=48.dp; val huge=64.dp }
enum class InvoiceStatus(val label: String, val symbol: String) {
    OPEN("Em aberto", "clock"),
    PAID("Paga", "check"),
}

internal object InvoiceStatusColors {
    val openFill = Color(0xFFFFDEA3)
    val openInk = Color(0xFF563400)
    val paidFill = Color(0xFFBCE9D0)
    val paidInk = Color(0xFF103B28)
}
val br = Locale.forLanguageTag("pt-BR")
fun money(value: Long): String = NumberFormat.getCurrencyInstance(br).format(BigDecimal.valueOf(value, 2))
/** New presentation palette; legacy stored values are translated only at render time. */
object KattoPalette {
    const val tealHex = "#F22F16"
    const val barleyHex = "#E2E7EA"
    const val mercuryHex = "#3F3F3F"
    const val fireflyHex = "#0A0A11"
    val teal = Color(0xFFF22F16)
    val barley = Color(0xFFE2E7EA)
    val mercury = Color(0xFF3F3F3F)
    val firefly = Color(0xFF0A0A11)
    val hexes = listOf(tealHex, barleyHex, mercuryHex, fireflyHex)
}
fun paletteHex(value: String): String = when (val hex = value.uppercase()) {
    "#04704E" -> KattoPalette.tealHex
    "#FFF3C3" -> KattoPalette.barleyHex
    "#DEE9E3" -> KattoPalette.mercuryHex
    "#032F32" -> KattoPalette.fireflyHex
    else -> if (hex in KattoPalette.hexes) hex else KattoPalette.hexes[Math.floorMod(hex.hashCode(), KattoPalette.hexes.size)]
}
fun hexColor(value: String): Color = when (paletteHex(value)) {
    KattoPalette.barleyHex -> KattoPalette.barley
    KattoPalette.mercuryHex -> KattoPalette.mercury
    KattoPalette.fireflyHex -> KattoPalette.firefly
    else -> KattoPalette.teal
}
fun paletteForeground(background: Color): Color =
    if (background == KattoPalette.barley || background == KattoPalette.teal) KattoPalette.firefly else KattoPalette.barley

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val figtree = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            R.font.figtree,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

internal fun TextStyle.withTabularDigits(): TextStyle = copy(fontFeatureSettings = "tnum")

private val materialType = Typography()
private val kattoType = Typography(
    displayLarge = materialType.displayLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    displayMedium = materialType.displayMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    displaySmall = materialType.displaySmall.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    headlineLarge = materialType.headlineLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    headlineMedium = materialType.headlineMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    headlineSmall = materialType.headlineSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    titleLarge = materialType.titleLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    titleMedium = materialType.titleMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    titleSmall = materialType.titleSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    bodyLarge = materialType.bodyLarge.copy(fontFamily = figtree),
    bodyMedium = materialType.bodyMedium.copy(fontFamily = figtree),
    bodySmall = materialType.bodySmall.copy(fontFamily = figtree),
    labelLarge = materialType.labelLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    labelMedium = materialType.labelMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    labelSmall = materialType.labelSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
)

private data class PaletteColors(
    val primary: Color,
    val onPrimary: Color,
    val background: Color,
    val surface: Color,
    val container: Color,
    val ink: Color,
    val muted: Color,
    val outline: Color,
)

private fun paletteColors(palette: ThemePalette, dark: Boolean): PaletteColors = when (palette) {
    ThemePalette.ORIGINAL -> if (dark) PaletteColors(
        Color(0xFFFF9988), Color(0xFF260B09), Color(0xFF0A0A11), Color(0xFF0A0A11),
        Color(0xFF1F1F24), Color(0xFFE2E7EA), Color(0xFFE2E7EA), Color(0xFF3F3F3F),
    ) else PaletteColors(
        Color(0xFFAA261A), Color.White, Color(0xFFE2E7EA), Color(0xFFE2E7EA),
        Color(0xFFD5DADD), Color(0xFF0A0A11), Color(0xFF3F3F3F), Color(0xFF3F3F3F),
    )
    ThemePalette.BRASA -> if (dark) PaletteColors(
        Color(0xFFFF9988), Color(0xFF260B09), Color(0xFF0A0A11), Color(0xFF1C1B22),
        Color(0xFF26242C), Color(0xFFF0EDF2), Color(0xFFBCB7C7), Color(0xFF86818F),
    ) else PaletteColors(
        Color(0xFFAA261A), Color.White, Color(0xFFE4E5E8), Color(0xFFFAF9FA),
        Color(0xFFEEEDEF), Color(0xFF15151C), Color(0xFF51505C), Color(0xFF777581),
    )
    ThemePalette.MARE -> if (dark) PaletteColors(
        Color(0xFFA0CFFF), Color(0xFF12273D), Color(0xFF0D1723), Color(0xFF162537),
        Color(0xFF203248), Color(0xFFE8F2FF), Color(0xFFB6C8DD), Color(0xFF7993AC),
    ) else PaletteColors(
        Color(0xFF1B548C), Color.White, Color(0xFFE3E9EF), Color(0xFFFBFDFF),
        Color(0xFFEEF3F8), Color(0xFF112239), Color(0xFF465C73), Color(0xFF6B8299),
    )
    ThemePalette.MUSGO -> if (dark) PaletteColors(
        Color(0xFFBDDB9F), Color(0xFF222D17), Color(0xFF141912), Color(0xFF20281C),
        Color(0xFF2A3425), Color(0xFFEEF2E5), Color(0xFFB5C4A8), Color(0xFF89977D),
    ) else PaletteColors(
        Color(0xFF3C602E), Color.White, Color(0xFFE6E9DC), Color(0xFFFCFCF4),
        Color(0xFFEEF0E3), Color(0xFF242A1F), Color(0xFF525B49), Color(0xFF7B826C),
    )
}

internal fun paletteScheme(palette: ThemePalette, dark: Boolean): ColorScheme {
    val colors = paletteColors(palette, dark)
    val inverseBackground = if (dark) Color(0xFFE2E7EA) else Color(0xFF0A0A11)
    val inverseInk = if (dark) Color(0xFF0A0A11) else Color(0xFFE2E7EA)
    val colorScheme = if (dark) darkColorScheme() else lightColorScheme()
    val original = palette == ThemePalette.ORIGINAL
    return colorScheme.copy(
        primary = colors.primary, onPrimary = colors.onPrimary,
        primaryContainer = colors.container, onPrimaryContainer = colors.ink,
        secondary = colors.ink, onSecondary = colors.background,
        secondaryContainer = colors.container, onSecondaryContainer = colors.ink,
        tertiary = colors.ink, onTertiary = colors.background,
        tertiaryContainer = colors.container, onTertiaryContainer = colors.ink,
        background = colors.background, onBackground = colors.ink,
        surface = colors.surface, onSurface = colors.ink,
        surfaceVariant = colors.container, onSurfaceVariant = colors.muted,
        surfaceTint = if (original && dark) colors.background else colors.primary, inverseSurface = inverseBackground,
        inverseOnSurface = inverseInk, inversePrimary = paletteColors(palette, !dark).primary,
        surfaceBright = if (original && dark) colors.container else colors.surface,
        surfaceDim = if (original && !dark) colors.container else colors.background,
        outline = if (original && dark) colors.ink else colors.outline,
        outlineVariant = colors.outline,
        surfaceContainer = colors.container, surfaceContainerLowest = colors.background,
        surfaceContainerLow = if (original) colors.container else colors.surface, surfaceContainerHigh = colors.container,
        surfaceContainerHighest = colors.container,
        error = if (dark) Color(0xFFFF9988) else Color(0xFFAA261A),
        onError = if (dark) Color(0xFF260B09) else Color.White,
        errorContainer = colors.container, onErrorContainer = colors.ink,
        scrim = Color(0xFF0A0A11),
    )
}

@Composable
fun KattoTheme(mode: ThemeMode? = null, content: @Composable () -> Unit) {
    val preference = mode ?: currentThemeMode()
    val palette = currentThemePalette()
    val dark = ThemeSettings.isDark(preference, isSystemInDarkTheme())
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        MaterialTheme(
            colorScheme = paletteScheme(palette, dark),
            typography = kattoType,
            shapes = Shapes(extraSmall = ShapeTokens.small, small = ShapeTokens.control, medium = ShapeTokens.surface, large = ShapeTokens.card, extraLarge = ShapeTokens.sheet),
            content = content,
        )
    }
}
