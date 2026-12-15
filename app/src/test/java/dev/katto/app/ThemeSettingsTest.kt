package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.round

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ThemeSettingsTest {
    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
        val values = listOf(a.luminance(), b.luminance()).sorted()
        return (values[1] + 0.05f) / (values[0] + 0.05f)
    }

    @Test fun `dark error is distinct from the brand across all palettes`() {
        for (palette in ThemePalette.entries) {
            val scheme = paletteScheme(palette, dark = true)
            val brand = DoubleArray(3)
            val error = DoubleArray(3)
            ColorUtils.colorToLAB(scheme.primary.toArgb(), brand)
            ColorUtils.colorToLAB(scheme.error.toArgb(), error)
            val difference = ColorUtils.distanceEuclidean(brand, error)
            assertTrue("$palette needs a CIE76 difference of at least 15 (found $difference)", difference >= 15.0)
        }
    }

    @Test fun `pressed brand foreground override is limited to Mare dark`() {
        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val tokens = nucleoColors(palette, dark)
                if (palette == ThemePalette.MARE && dark) {
                    assertEquals(androidx.compose.ui.graphics.Color(0xFF121417), tokens.onBrandPressed)
                } else {
                    assertEquals("$palette dark=$dark uses the regular on-brand foreground", tokens.onBrand, tokens.onBrandPressed)
                }
            }
        }
    }

    @Test fun `explicit themes override system and system mode follows Android`() {
        assertFalse(ThemeSettings.isDark(ThemeMode.LIGHT,true))
        assertFalse(ThemeSettings.isDark(ThemeMode.LIGHT,false))
        assertTrue(ThemeSettings.isDark(ThemeMode.DARK,false))
        assertTrue(ThemeSettings.isDark(ThemeMode.DARK,true))
        assertFalse(ThemeSettings.isDark(ThemeMode.SYSTEM,false))
        assertTrue(ThemeSettings.isDark(ThemeMode.SYSTEM,true))
    }
    @Test fun `choice persists and invalid saved modes fall back safely`() {
        val context=RuntimeEnvironment.getApplication()
        ThemeSettings.preferences(context).edit().clear().commit()
        assertEquals(ThemeMode.SYSTEM,ThemeSettings.read(context))
        ThemeSettings.save(context,ThemeMode.DARK)
        assertEquals(ThemeMode.DARK,ThemeSettings.read(context))
        ThemeSettings.save(context,ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT,ThemeSettings.read(context))
        ThemeSettings.preferences(context).edit().putString("mode","INVALID").commit()
        assertEquals(ThemeMode.SYSTEM,ThemeSettings.read(context))
    }
    @Test fun `palette persists independently from mode and invalid palette uses original`() {
        val context = RuntimeEnvironment.getApplication()
        ThemeSettings.preferences(context).edit().clear().commit()
        assertEquals(ThemePalette.ORIGINAL, ThemeSettings.readPalette(context))
        ThemeSettings.save(context, ThemeMode.DARK)
        ThemePalette.entries.forEach { palette ->
            ThemeSettings.savePalette(context, palette)
            assertEquals(palette, ThemeSettings.readPalette(context))
            assertEquals(ThemeMode.DARK, ThemeSettings.read(context))
        }
        ThemeSettings.save(context, ThemeMode.LIGHT)
        assertEquals(ThemePalette.MUSGO, ThemeSettings.readPalette(context))
        ThemeSettings.preferences(context).edit().putString("palette", "INVALID").commit()
        assertEquals(ThemePalette.ORIGINAL, ThemeSettings.readPalette(context))
        assertEquals(ThemeMode.LIGHT, ThemeSettings.read(context))
    }

    @Test fun `palette primary text and buttons have accessible contrast`() {
        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val scheme = paletteScheme(palette, dark)
                assertTrue("$palette $dark button", contrast(scheme.primary, scheme.onPrimary) >= 4.5f)
                assertTrue("$palette $dark background", contrast(scheme.primary, scheme.background) >= 4.5f)
                assertTrue("$palette $dark surface", contrast(scheme.primary, scheme.surface) >= 4.5f)
                val tokens = nucleoColors(palette, dark)
                assertEquals("$palette $dark semantic outline token", tokens.border, scheme.outline)
                assertTrue("$palette $dark visible outline variant", contrast(scheme.outlineVariant, scheme.surface) >= 3f)
                assertTrue("$palette $dark text", contrast(scheme.onSurface, scheme.surface) >= 4.5f)
                assertTrue("$palette $dark tinted surface text", contrast(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
                for (status in listOf(tokens.error, tokens.warning, tokens.success)) {
                    assertTrue("$palette $dark status $status", contrast(status, tokens.elevated) >= 4.5f)
                }
                assertTrue("$palette $dark inverse action", contrast(scheme.inversePrimary, scheme.inverseSurface) >= 4.5f)
            }
        }
    }

    @Test fun `all semantic text action status and category colors meet contrast requirements`() {
        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val name = "$palette ${if (dark) "dark" else "light"}"
                val scheme = paletteScheme(palette, dark)
                val tokens = nucleoColors(palette, dark)

                listOf(
                    "primary/background" to (scheme.onBackground to scheme.background),
                    "primary/surface" to (scheme.onSurface to scheme.surface),
                    "primary/soft surface" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "muted/elevated surface" to (scheme.onSurfaceVariant to scheme.surfaceContainerLow),
                    "secondary/surface" to (scheme.onSurfaceVariant to scheme.surface),
                    "secondary/soft surface" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                    "inverse text/surface" to (scheme.inverseOnSurface to scheme.inverseSurface),
                    "error action" to (scheme.onError to scheme.error),
                    "error container" to (scheme.onErrorContainer to scheme.errorContainer),
                    "brand action" to (tokens.onBrand to tokens.brand),
                    "brand hover action" to (tokens.onBrand to tokens.brandHover),
                    "brand pressed action" to (tokens.onBrandPressed to tokens.brandPressed),
                    "error status" to (tokens.error to tokens.elevated),
                    "success status" to (tokens.success to tokens.elevated),
                    "warning status" to (tokens.warning to tokens.elevated),
                ).forEach { (pair, colors) ->
                    val ratio = contrast(colors.first, colors.second)
                    val actual = round(ratio * 100f) / 100f
                    assertTrue("$name $pair: expected at least 4.5:1, got $actual:1", ratio >= 4.5f)
                }
                assertEquals("$name outline follows the border token", tokens.border, scheme.outline)
                assertEquals("$name outlineVariant follows the muted token", tokens.muted, scheme.outlineVariant)
                assertTrue("$name outlineVariant must reach 3:1", contrast(scheme.outlineVariant, scheme.surface) >= 3f)
                assertTrue("$name disabled control text remains readable", contrast(tokens.disabledContent, tokens.disabledContainer) >= 4.5f)
                assertEquals("$name secondary action uses the brand", tokens.brand, scheme.secondary)
                assertEquals("$name tertiary action uses the brand", tokens.brand, scheme.tertiary)
                assertEquals("$name high surface container keeps the elevated token", tokens.elevated, scheme.surfaceContainerHigh)
                assertEquals("$name highest surface container keeps the soft token", tokens.soft, scheme.surfaceContainerHighest)
                assertEquals("$name scrim source is palette independent", androidx.compose.ui.graphics.Color.Black, scheme.scrim)
                for (base in listOf(tokens.brand, tokens.brandHover)) {
                    for (step in 0..10) {
                        val fraction = step / 10f
                        val fill = lerp(base, tokens.brandPressed, fraction)
                        val ink = lerp(tokens.onBrand, tokens.onBrandPressed, fraction)
                        assertTrue("$name action frame $step must reach 4.5:1", contrast(fill, ink) >= 4.5f)
                    }
                }
            }
        }

        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val tokens = nucleoColors(palette, dark)
                AppearanceTone.entries.forEach { storedChoice ->
                    val (background, foreground) = appearanceSwatch(storedChoice, tokens)
                    val ratio = contrast(background, foreground)
                    assertTrue(
                        "$palette ${if (dark) "dark" else "light"} category swatch $storedChoice: expected at least 4.5:1, got ${round(ratio * 100f) / 100f}:1",
                        ratio >= 4.5f,
                    )
                }
            }
        }
    }

    @Test fun `Original light brand and error retain approved colors and documented distinction`() {
        val tokens = nucleoColors(ThemePalette.ORIGINAL, dark = false)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFC92A1D), tokens.brand)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFB42318), tokens.error)

        val brand = DoubleArray(3)
        val error = DoubleArray(3)
        ColorUtils.colorToLAB(tokens.brand.toArgb(), brand)
        ColorUtils.colorToLAB(tokens.error.toArgb(), error)
        val difference = ColorUtils.distanceEuclidean(brand, error)
        assertEquals("the approved Original light pair intentionally remains below the 15 ΔE*ab separation target", 7.42, difference, 0.02)
        assertTrue("this deliberate brand/error proximity does not waive readable error text", contrast(tokens.onError, tokens.error) >= 4.5f)
    }
}
