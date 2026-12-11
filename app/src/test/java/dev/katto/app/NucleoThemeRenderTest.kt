package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import java.io.File
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NucleoThemeRenderTest {
    @Test fun overviewRendersEveryPaletteInBothModes() {
        val captureDir = System.getenv("KATTO_THEME_CAPTURES")?.let { File(it).apply { mkdirs() } }
        for (palette in ThemePalette.entries) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
                val bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
                try {
                    val activity = controller.get()
                    ThemeSettings.savePalette(activity, palette)
                    ThemeSettings.save(activity, mode)
                    activity.setContent {
                        KattoTheme {
                            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                                Overview(Snapshot(bankBalance = 128450), YearMonth.of(2026, 12), {}, {})
                            }
                        }
                    }
                    val root = activity.window.decorView
                    repeat(4) {
                        root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY))
                        root.layout(0, 0, 360, 640)
                        shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
                    }
                    root.draw(Canvas(bitmap))
                    val pixels = IntArray(360 * 640)
                    bitmap.getPixels(pixels, 0, 360, 0, 0, 360, 640)
                    val colors = nucleoColors(palette, mode == ThemeMode.DARK)
                    for (color in listOf(colors.background, colors.elevated, colors.soft, colors.ink)) {
                        assertTrue("$palette / $mode: missing rendered color $color",
                            pixels.count { it == color.toArgb() } > 20)
                    }
                    assertTrue("$palette / $mode: error color leaked into the overview",
                        pixels.none { it == colors.error.toArgb() })
                    captureDir?.let {
                        File(it, "${palette.name.lowercase()}-${mode.name.lowercase()}.png").outputStream().use { output ->
                            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                        }
                    }
                } finally {
                    bitmap.recycle()
                    controller.destroy()
                }
            }
        }
    }
}
