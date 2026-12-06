package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LedgerIconAlignmentTest {
    @Test fun groupedMultilineRowsCenterCategoryAndBrandIcons() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            checkCentered("Compra de teste", "bank-shopping", mode)
            checkCentered("Google One", "bank-services", mode)
        }
    }

    private fun checkCentered(title: String, category: String, mode: ThemeMode) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val scheme = paletteScheme(ThemePalette.ORIGINAL, mode == ThemeMode.DARK)
        val canvas = scheme.surfaceContainerLow
        val entry = Entry(title = title, amount = 2399, kind = "expense", date = "2026-12-01",
            category = category, bankAccountId = "test-bank", bankStatus = "PENDING")
        var row = Rect.Zero
        val background = canvas.toArgb()
        val bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        try {
            val activity = controller.get()
            activity.setContent {
                KattoTheme(mode) {
                    Surface(color = canvas) {
                        Box(Modifier.onGloballyPositioned { row = it.boundsInWindow() }) {
                            EntryRow(entry, Snapshot(categories = BankLedger.categories), showDate = false) {}
                        }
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
            val inkRows = (row.top.toInt() until row.bottom.toInt()).filter { y ->
                (16 until 64).any { x -> bitmap.getPixel(x, y) != background }
            }
            val center = (inkRows.first() + inkRows.last() + 1) / 2f
            assertTrue("$title / $mode: artwork center=$center, row midpoint=${row.center.y}",
                abs(center - row.center.y) <= 2f)
            val badgeColor = bitmap.getPixel(20, row.center.y.toInt())
            if (title == "Google One") {
                assertTrue("$mode: Google One has no background tile", badgeColor == background)
                val logoPixels = (30 until 50).flatMap { x ->
                    (row.center.y.toInt() - 12 until row.center.y.toInt() + 12).map { y -> bitmap.getPixel(x, y) }
                }
                assertTrue("$mode: brand logo preserves its colors",
                    logoPixels.count { pixel -> android.graphics.Color.blue(pixel) > android.graphics.Color.red(pixel) + 40 } > 5)
            } else {
                assertTrue("$mode: category icon has a neutral tile",
                    badgeColor == lerp(canvas, scheme.onSurface, 0.09f).toArgb())
            }
        } finally {
            bitmap.recycle()
            controller.destroy()
        }
    }
}
