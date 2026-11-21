package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
}
