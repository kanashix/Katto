package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager.LayoutParams
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardFormInsetsTest {
    @Test fun saveButtonRemainsAboveNavigationAndKeyboard() = checkInsets(motionScale = 1f)

    @Test fun saveButtonRemainsReachableWithReducedMotion() = checkInsets(motionScale = 0f)

    private fun checkInsets(motionScale: Float) {
        for (dark in listOf(false, true)) {
            val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            val activity = controller.get()
            val resolver = activity.contentResolver
            val previous = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            try {
                Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, motionScale)
                ThemeSettings.savePalette(activity, ThemePalette.ORIGINAL)
                activity.setContent {
                    KattoTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        CardForm(null, {}) {}
                    }
                }
                val root = activity.window.decorView
                repeat(4) { layout(root) }
                val dialog = checkNotNull(ShadowDialog.getLatestDialog())
                val window = checkNotNull(dialog.window)
                assertEquals(0, window.attributes.fitInsetsTypes)
                assertEquals(LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
                    window.attributes.softInputMode and LayoutParams.SOFT_INPUT_MASK_ADJUST)
                val decor = window.decorView
                val primary = paletteScheme(ThemePalette.ORIGINAL, dark).primary.toArgb()

                for (navigation in listOf(24, 48)) {
                    val closed = buttonBottom(decor, primary, navigation, keyboard = 0)
                    val typing = buttonBottom(decor, primary, navigation, keyboard = 256)
                    assertTrue("$dark/$navigation: botão atrás da navegação em $closed", closed < 640 - navigation)
                    assertTrue("$dark/$navigation: botão atrás do teclado em $typing", typing < 640 - 256)
                    assertTrue("$dark/$navigation: o rodapé gastou espaço extra com a navegação", typing >= 640 - 256 - 44)
                }
            } finally {
                controller.destroy()
                Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previous)
            }
        }
    }

    private fun buttonBottom(view: View, color: Int, navigation: Int, keyboard: Int): Int {
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 24, 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, navigation))
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, keyboard))
            .setVisible(WindowInsets.Type.systemBars(), true)
            .setVisible(WindowInsets.Type.ime(), keyboard > 0)
            .build()
        view.dispatchApplyWindowInsets(insets)
        repeat(8) { layout(view) }
        val bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        return try {
            view.draw(Canvas(bitmap))
            (639 downTo 0).firstOrNull { y -> bitmap.getPixel(238, y) == color }
                ?: error("Save button not painted for navigation=$navigation, keyboard=$keyboard")
        } finally {
            bitmap.recycle()
        }
    }

    private fun layout(view: View) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 360, 640)
        shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
    }
}
