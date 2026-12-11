package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OdometerMotionTest {
    private val initial = money(482025)
    private val target = money(536840)
    private val transition = OdometerTransition(restingDigits(initial), target)

    @Test fun retargetingStartsAtTheSampledPosition() {
        val position = transition.renderAt(120_000_000L)
        val next = money(609900)
        val retargeted = OdometerTransition(position, next)
        assertEquals(position, retargeted.renderAt(0))
        assertEquals(restingDigits(next), retargeted.renderAt(4_000_000_000L))
        assertEquals(restingDigits(next), retargeted.renderAt(0, reducedMotion = true))
    }

    @Test fun backwardsScrubbingAndReducedMotionRenderIdenticalFramesAcrossBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val first = capture(mode, reducedMotion = false, millis = 0)
            val intermediate = capture(mode, reducedMotion = false, millis = 400)
            val settled = capture(mode, reducedMotion = false, millis = 3200)
            assertFalse(first.contentEquals(intermediate))
            assertFalse(first.contentEquals(settled))
            assertArrayEquals(intermediate, capture(mode, reducedMotion = false, millis = 400))
            assertArrayEquals(settled, capture(mode, reducedMotion = true, millis = 0))
            assertArrayEquals(settled, capture(mode, reducedMotion = true, millis = 400))
            capture(mode, reducedMotion = false, millis = 120)
            capture(mode, reducedMotion = false, millis = 240)
            System.getenv("KATTO_PHASE3_VIDEO_FRAMES")?.let { directory ->
                val frames = File(directory, mode.name.lowercase()).apply { mkdirs() }
                for (frame in 0..59) {
                    capture(mode, reducedMotion = false, millis = 0,
                        nanos = frame * 1_000_000_000L / 60,
                        file = File(frames, "%03d.png".format(frame)))
                }
            }
        }
    }

    private fun capture(
        mode: ThemeMode, reducedMotion: Boolean, millis: Int,
        nanos: Long = millis * 1_000_000L, file: File? = null,
    ): IntArray {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val resolver = activity.contentResolver
        val previousScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        try {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (reducedMotion) 0f else 1f)
            ThemeSettings.savePalette(activity, ThemePalette.ORIGINAL)
            var effectiveScale = -1f
            activity.setContent {
                KattoTheme(mode) {
                    effectiveScale = LocalKattoMotionScale.current
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Surface(Modifier.padding(Space.lg).fillMaxWidth(), shape = ShapeTokens.card,
                            color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                                Text("Saldo manual realizado hoje", style = MaterialTheme.typography.bodyMedium)
                                OdometerColumns(target, MaterialTheme.typography.displaySmall) {
                                    transition.renderAt(nanos, effectiveScale == 0f)
                                }
                            }
                        }
                    }
                }
            }
            val root = activity.window.decorView
            repeat(5) {
                root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, 360, 640)
                shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
            }
            assertEquals(if (reducedMotion) 0f else 1f, effectiveScale)
            root.draw(Canvas(bitmap))
            val outputFile = file ?: System.getenv("KATTO_PHASE3_CAPTURES")?.let { directory ->
                val prefix = if (reducedMotion) "reduzido" else "movimento"
                File(File(directory).apply { mkdirs() }, "$prefix-${mode.name.lowercase()}-$millis.png")
            }
            outputFile?.outputStream()?.use { output -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) }
            val pixels = IntArray(360 * 640)
            bitmap.getPixels(pixels, 0, 360, 0, 0, 360, 640)
            return pixels
        } finally {
            bitmap.recycle()
            controller.destroy()
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
        }
    }
}
