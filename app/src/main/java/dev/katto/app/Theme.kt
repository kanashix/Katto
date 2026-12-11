package dev.katto.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.sqrt

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Escuro") }
enum class ThemePalette(val label: String) { ORIGINAL("Original"), BRASA("Brasa"), MARE("Maré"), MUSGO("Musgo") }
object ThemeSettings {
    private const val HIDE_BALANCES = "hide_balances"
    fun preferences(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("katto-appearance",Context.MODE_PRIVATE)
    fun read(context: Context): ThemeMode = runCatching { ThemeMode.valueOf(preferences(context).getString("mode",ThemeMode.SYSTEM.name)!!) }.getOrDefault(ThemeMode.SYSTEM)
    fun save(context: Context,mode: ThemeMode) { preferences(context).edit().putString("mode",mode.name).apply() }
    fun readPalette(context: Context): ThemePalette = runCatching { ThemePalette.valueOf(preferences(context).getString("palette", ThemePalette.ORIGINAL.name)!!) }.getOrDefault(ThemePalette.ORIGINAL)
    fun savePalette(context: Context, palette: ThemePalette) { preferences(context).edit().putString("palette", palette.name).apply() }
    internal fun balancesHidden(context: Context): Boolean = preferences(context).getBoolean(HIDE_BALANCES, false)
    internal fun saveBalancesHidden(context: Context, hidden: Boolean) {
        preferences(context).edit().putBoolean(HIDE_BALANCES, hidden).apply()
    }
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
    val scheme = MaterialTheme.colorScheme
    val segmentColors = SegmentedButtonDefaults.colors(
        activeContainerColor = scheme.primary,
        activeContentColor = scheme.onPrimary,
        activeBorderColor = scheme.primary,
    )
    Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text("Aparência",style=MaterialTheme.typography.titleLarge)
        Text("Escolha o tema ou acompanhe a configuração do Android.",style=MaterialTheme.typography.bodyMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { index, option ->
                val interaction = remember { MutableInteractionSource() }
                SegmentedButton(
                    selected = mode == option,
                    onClick = { ThemeSettings.save(context, option) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    colors = segmentColors,
                    modifier = Modifier.kattoPressScale(interaction).kattoFocusRing(),
                    interactionSource = interaction,
                ) {
                    Text(option.label, maxLines = 1)
                }
            }
        }
        Text("Paleta de cores", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemePalette.entries.forEachIndexed { index, option ->
                val interaction = remember { MutableInteractionSource() }
                SegmentedButton(
                    selected = palette == option,
                    onClick = { ThemeSettings.savePalette(context, option) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemePalette.entries.size),
                    colors = segmentColors,
                    modifier = Modifier.kattoPressScale(interaction).kattoFocusRing(),
                    interactionSource = interaction,
                ) {
                    Text(option.label, maxLines = 1)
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
    val mini=RoundedCornerShape(14.dp)
    val card=RoundedCornerShape(20.dp)
    val wallet=RoundedCornerShape(24.dp)
    val sheet=RoundedCornerShape(32.dp)
}
object ElevationTokens { val none=0.dp;val raised=4.dp;val modal=8.dp }
object MotionTokens {
    const val pressScale = 0.96f
    private const val settleStiffness = 90f
    private const val settleDamping = 15f

    private fun ratio(damping: Float, stiffness: Float): Float = damping / (2f * sqrt(stiffness))
    fun <T> response() = spring<T>(dampingRatio = ratio(30f, 520f), stiffness = 520f)
    fun <T> settle() = spring<T>(dampingRatio = ratio(settleDamping, settleStiffness), stiffness = settleStiffness)
    fun <T> panel() = spring<T>(dampingRatio = ratio(24f, 120f), stiffness = 120f)

    internal val digitSpring = FloatSpringSpec(ratio(settleDamping, settleStiffness), settleStiffness)
}
object Space { val xs=4.dp; val sm=8.dp; val md=16.dp; val lg=24.dp; val xl=32.dp; val xxl=48.dp; val huge=64.dp }
enum class InvoiceStatus(val label: String, val symbol: String) {
    OPEN("Em aberto", "clock"),
    PAID("Paga", "check"),
}

val br = Locale.forLanguageTag("pt-BR")
fun money(value: Long): String = NumberFormat.getCurrencyInstance(br).format(BigDecimal.valueOf(value, 2))
/** New presentation palette; legacy stored values are translated only at render time. */
object KattoPalette {
    const val tealHex = "#F22F16"
    const val barleyHex = "#E2E7EA"
    const val mercuryHex = "#3F3F3F"
    const val fireflyHex = "#0A0A11"
    val hexes = listOf(tealHex, barleyHex, mercuryHex, fireflyHex)
}
fun paletteHex(value: String): String = when (val hex = value.uppercase()) {
    "#04704E" -> KattoPalette.tealHex
    "#FFF3C3" -> KattoPalette.barleyHex
    "#DEE9E3" -> KattoPalette.mercuryHex
    "#032F32" -> KattoPalette.fireflyHex
    else -> if (hex in KattoPalette.hexes) hex else KattoPalette.hexes[Math.floorMod(hex.hashCode(), KattoPalette.hexes.size)]
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val figtree = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map { weight ->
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
    displaySmall = materialType.displaySmall.copy(fontFamily = figtree, fontWeight = FontWeight.ExtraBold,
        fontSize = 34.sp, letterSpacing = (-0.03).em).withTabularDigits(),
    headlineLarge = materialType.headlineLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    headlineMedium = materialType.headlineMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    headlineSmall = materialType.headlineSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Bold),
    titleLarge = materialType.titleLarge.copy(fontFamily = figtree, fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp, letterSpacing = (-0.025).em),
    titleMedium = materialType.titleMedium.copy(fontFamily = figtree, fontWeight = FontWeight.Bold, fontSize = 15.5.sp),
    titleSmall = materialType.titleSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    bodyLarge = materialType.bodyLarge.copy(fontFamily = figtree),
    bodyMedium = materialType.bodyMedium.copy(fontFamily = figtree),
    bodySmall = materialType.bodySmall.copy(fontFamily = figtree),
    labelLarge = materialType.labelLarge.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
    labelMedium = materialType.labelMedium.copy(fontFamily = figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, letterSpacing = 0.04.em),
    labelSmall = materialType.labelSmall.copy(fontFamily = figtree, fontWeight = FontWeight.Medium),
)

internal fun paletteScheme(palette: ThemePalette, dark: Boolean): ColorScheme {
    val colors = nucleoColors(palette, dark)
    val inverse = nucleoColors(palette, !dark)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = colors.brand, onPrimary = colors.onBrand,
        primaryContainer = colors.soft, onPrimaryContainer = colors.ink,
        secondary = colors.ink, onSecondary = colors.background,
        secondaryContainer = colors.soft, onSecondaryContainer = colors.ink,
        tertiary = colors.ink, onTertiary = colors.background,
        tertiaryContainer = colors.soft, onTertiaryContainer = colors.ink,
        background = colors.background, onBackground = colors.ink,
        surface = colors.elevated, onSurface = colors.ink,
        surfaceVariant = colors.soft, onSurfaceVariant = colors.muted,
        surfaceTint = colors.brand, inverseSurface = inverse.background,
        inverseOnSurface = inverse.ink, inversePrimary = inverse.brand,
        surfaceBright = colors.elevated, surfaceDim = colors.background,
        outline = colors.muted, outlineVariant = colors.border,
        surfaceContainer = colors.elevated, surfaceContainerLowest = colors.background,
        surfaceContainerLow = colors.elevated, surfaceContainerHigh = colors.soft,
        surfaceContainerHighest = colors.soft,
        error = colors.error, onError = colors.onBrand,
        errorContainer = colors.elevated, onErrorContainer = colors.ink,
        scrim = nucleoColors(palette, true).onBrand,
    )
}

@Composable
fun KattoTheme(mode: ThemeMode? = null, content: @Composable () -> Unit) {
    val preference = mode ?: currentThemeMode()
    val palette = currentThemePalette()
    val dark = ThemeSettings.isDark(preference, isSystemInDarkTheme())
    val motionScale = rememberAndroidMotionScale()
    CompositionLocalProvider(
        LocalTonalElevationEnabled provides false,
        LocalNucleoColors provides nucleoColors(palette, dark),
        LocalKattoMotionScale provides motionScale,
    ) {
        MaterialTheme(
            colorScheme = paletteScheme(palette, dark),
            typography = kattoType,
            shapes = Shapes(extraSmall = ShapeTokens.small, small = ShapeTokens.mini, medium = ShapeTokens.surface, large = ShapeTokens.card, extraLarge = ShapeTokens.sheet),
            content = content,
        )
    }
}
