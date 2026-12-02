package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.compose.ui.graphics.luminance

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ThemeSettingsTest {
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
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val values = listOf(a.luminance(), b.luminance()).sorted()
            return (values[1] + 0.05f) / (values[0] + 0.05f)
        }
        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val scheme = paletteScheme(palette, dark)
                assertTrue("$palette $dark button", contrast(scheme.primary, scheme.onPrimary) >= 4.5f)
                assertTrue("$palette $dark background", contrast(scheme.primary, scheme.background) >= 4.5f)
                assertTrue("$palette $dark surface", contrast(scheme.primary, scheme.surface) >= 4.5f)
                assertTrue("$palette $dark outline", contrast(scheme.outline, scheme.surface) >= 3f)
                assertTrue("$palette $dark text", contrast(scheme.onSurface, scheme.surface) >= 4.5f)
                assertTrue("$palette $dark inverse action", contrast(scheme.inversePrimary, scheme.inverseSurface) >= 4.5f)
            }
        }
    }
}
