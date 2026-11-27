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
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Escuro") }
object ThemeSettings {
    fun preferences(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("katto-appearance",Context.MODE_PRIVATE)
    fun read(context: Context): ThemeMode = runCatching { ThemeMode.valueOf(preferences(context).getString("mode",ThemeMode.SYSTEM.name)!!) }.getOrDefault(ThemeMode.SYSTEM)
    fun save(context: Context,mode: ThemeMode) { preferences(context).edit().putString("mode",mode.name).apply() }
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
@Composable fun AppearanceSettings() {
    val context=LocalContext.current
    val mode=currentThemeMode()
    Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text("Aparência",style=MaterialTheme.typography.titleLarge)
        Text("Escolha o tema ou acompanhe a configuração do Android.",style=MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
            ThemeMode.entries.forEach { option -> FilterChip(selected=mode==option,onClick={ThemeSettings.save(context,option)},label={Text(option.label)}) }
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
object MotionTokens { const val fast=120;const val standard=180;const val enter=220;const val exit=160 }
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
fun amountOf(text: String): Long {
    val clean = text.trim().replace("R$", "").replace(" ", "")
    require(clean.matches(Regex("[0-9]+([,.][0-9]{1,2})?"))) { "Use um valor como 1234,56, sem separador de milhar." }
    return BigDecimal(clean.replace(',', '.')).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact().also {
        require(it in 1..999_999_999_99L) { "O valor deve ser maior que zero e menor que R$ 1 bilhão." }
    }
}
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

@Composable
fun KattoTheme(mode: ThemeMode? = null, content: @Composable () -> Unit) {
    val preference=mode ?: currentThemeMode()
    val red = KattoPalette.teal
    val ink = KattoPalette.firefly
    val lightText = KattoPalette.barley
    val lightSurface = Color(0xFFD5DADD)
    val darkSurface = Color(0xFF1F1F24)
    val light = lightColorScheme(
        primary=red,onPrimary=ink,primaryContainer=lightSurface,onPrimaryContainer=ink,
        secondary=ink,onSecondary=lightText,secondaryContainer=lightSurface,onSecondaryContainer=ink,
        tertiary=ink,onTertiary=lightText,tertiaryContainer=lightSurface,onTertiaryContainer=ink,
        background=lightText,onBackground=ink,surface=lightText,onSurface=ink,
        surfaceVariant=lightSurface,onSurfaceVariant=KattoPalette.mercury,
        surfaceTint=red,inverseSurface=ink,inverseOnSurface=lightText,inversePrimary=red,
        surfaceBright=lightText,surfaceDim=lightSurface,outline=KattoPalette.mercury,outlineVariant=KattoPalette.mercury,
        surfaceContainer=lightSurface,surfaceContainerLowest=lightText,surfaceContainerLow=lightSurface,
        surfaceContainerHigh=lightSurface,surfaceContainerHighest=lightSurface,
        error=ink,onError=lightText,errorContainer=lightSurface,onErrorContainer=ink,scrim=ink,
    )
    val dark = darkColorScheme(
        primary=red,onPrimary=ink,primaryContainer=darkSurface,onPrimaryContainer=lightText,
        secondary=lightText,onSecondary=ink,secondaryContainer=darkSurface,onSecondaryContainer=lightText,
        tertiary=lightText,onTertiary=ink,tertiaryContainer=darkSurface,onTertiaryContainer=lightText,
        background=ink,onBackground=lightText,surface=ink,onSurface=lightText,
        surfaceVariant=darkSurface,onSurfaceVariant=lightText,surfaceTint=ink,
        inverseSurface=lightText,inverseOnSurface=ink,inversePrimary=red,
        surfaceBright=darkSurface,surfaceDim=ink,outline=lightText,outlineVariant=KattoPalette.mercury,
        surfaceContainer=darkSurface,surfaceContainerLowest=ink,surfaceContainerLow=darkSurface,
        surfaceContainerHigh=darkSurface,surfaceContainerHighest=darkSurface,
        error=lightText,onError=ink,errorContainer=darkSurface,onErrorContainer=lightText,scrim=ink,
    )
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        MaterialTheme(colorScheme = if (ThemeSettings.isDark(preference,isSystemInDarkTheme())) dark else light, typography = kattoType, shapes=Shapes(extraSmall=ShapeTokens.small,small=ShapeTokens.control,medium=ShapeTokens.surface,large=ShapeTokens.card,extraLarge=ShapeTokens.sheet),content = content)
    }
}
