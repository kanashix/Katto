package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OdometerMotionTest {
    private val initial = 482_025L
    private val target = 536_840L
    private val transition = MoneyAmountTransition(initial, target)

    @Test fun retargetingStartsAtTheSampledAmount() {
        val sampled = transition.frameAt(120_000_000L)
        val next = 609_900L
        val retargeted = transition.retargetAt(120_000_000L, next)
        assertEquals(sampled, retargeted.frameAt(0))
        assertEquals(next, retargeted.valueAt(Long.MAX_VALUE))
        assertEquals(next, retargeted.valueAt(0, reducedMotion = true))
    }

    @Test fun everyIntermediateValueIsRealBoundedAndMonotonicIncludingSignChanges() {
        for ((start, end) in listOf(
            482_025L to 536_840L,
            536_840L to 482_025L,
            99_999L to 100_000L,
            999_999L to 1_000_000L,
            99_999_999_999L to 100_000_000_000L,
            -12_345L to 23_456L,
            23_456L to -12_345L,
        )) {
            val animation = MoneyAmountTransition(start, end)
            val minimum = minOf(start, end)
            val maximum = maxOf(start, end)
            val frames = (0..120).map { index ->
                animation.frameAt(animation.durationNanos * index / 120)
            }
            assertEquals(MoneyRollFrame(start), frames.first())
            assertEquals(MoneyRollFrame(end), frames.last())
            assertTrue(frames.all { it.lower in minimum..maximum && it.upper in minimum..maximum && it.upper - it.lower <= 1 })
            val deltas = frames.zipWithNext { a, b -> b.position - a.position }
            if (end >= start) assertTrue(deltas.all { it >= 0 })
            else assertTrue(deltas.all { it <= 0 })
        }
    }

    @Test fun intermediateDurationScalesChangeOdometerClockInTheExpectedDirection() {
        assertEquals(200_000_000L, scaledMotionNanos(100_000_000L, 0.5f))
        assertEquals(50_000_000L, scaledMotionNanos(100_000_000L, 2f))
        assertEquals(10_000_000L, scaledMotionNanos(100_000_000L, 10f))
        assertEquals(100_000_000L, scaledMotionNanos(100_000_000L, 0f))
    }

    @Test fun systemMotionScaleHonorsZeroFromEachSettingAndAnimatorSpeedOtherwise() {
        assertEquals(1f, effectiveMotionScale(listOf(1f, 1f, 1f)))
        assertEquals(0f, effectiveMotionScale(listOf(1f, 0f, 1f)))
        assertEquals(0f, effectiveMotionScale(listOf(1f, 1f, 0f)))
        assertEquals(0f, effectiveMotionScale(listOf(0f, 1f, 1f)))
        assertEquals(0.5f, effectiveMotionScale(listOf(0.5f, 1f, 1f)))
        assertEquals(2f, effectiveMotionScale(listOf(2f, 1f, 1f)))
        assertEquals(1f, effectiveMotionScale(listOf(Float.NaN, 1f, Float.POSITIVE_INFINITY)))
    }

    @Test fun countUpFramesAreDeterministicAndReducedMotionIsTheFinalAmountInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val first = capture(mode, reducedMotion = false, millis = 0)
            val intermediate = capture(mode, reducedMotion = false, millis = 120)
            val rollingFrame = transition.frameAt(120_000_000L)
            assertFalse(intermediate.contentEquals(
                capture(mode, reducedMotion = false, millis = 120, stillFrame = true, writeCapture = false),
            ))
            assertTrue(rollingFrame.fraction > 0f)
            capture(mode, reducedMotion = false, millis = 240)
            val settled = capture(mode, reducedMotion = false, millis = 3200)
            assertFalse(first.contentEquals(intermediate))
            assertFalse(first.contentEquals(settled))
            assertTrue(settled.contentEquals(capture(mode, reducedMotion = false, millis = 400)))
            assertTrue(intermediate.contentEquals(capture(mode, reducedMotion = false, millis = 120)))
            assertTrue(settled.contentEquals(capture(mode, reducedMotion = true, millis = 0)))
            assertTrue(settled.contentEquals(capture(mode, reducedMotion = true, millis = 120)))
            assertTrue(settled.contentEquals(capture(mode, reducedMotion = true, millis = 240)))
            assertTrue(settled.contentEquals(capture(mode, reducedMotion = true, millis = 400)))
            for (palette in ThemePalette.entries) {
                assertTrue(
                    capture(mode, reducedMotion = true, millis = 0, palette = palette, writeCapture = false)
                        .contentEquals(capture(mode, reducedMotion = true, millis = 400, palette = palette, writeCapture = false)),
                )
            }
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

    @Test fun reducedMotionBusyLineAddsVisibleLabelInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            assertFalse(captureBusyLine(mode, showLabel = true)
                .contentEquals(captureBusyLine(mode, showLabel = false)))
        }
    }

    @Test fun groupingAndNegativeAmountsSettleAndExposeTheDestinationInAnotherPalette() {
        val examples = mapOf(
            "milhar" to MoneyAmountTransition(99_999L, 100_000L),
            "negativo" to MoneyAmountTransition(12_345L, -12_345L),
        )
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            for ((name, animation) in examples) {
                val start = capture(mode, false, 0, palette = ThemePalette.BRASA, animation = animation, example = name)
                val midway = capture(mode, false, 120, palette = ThemePalette.BRASA, animation = animation, example = name)
                val end = capture(mode, false, 400, palette = ThemePalette.BRASA, animation = animation, example = name)
                val snap = capture(mode, true, 0, palette = ThemePalette.BRASA, animation = animation, example = name)
                assertFalse("$name/$mode: transition must change the picture", start.contentEquals(end))
                assertFalse("$name/$mode: 120ms frame must differ from the destination", midway.contentEquals(end))
                assertTrue("$name/$mode: reduced motion must show the destination", end.contentEquals(snap))
                assertTrue("$name/$mode: seeking backwards must reproduce the frame", midway.contentEquals(
                    capture(mode, false, 120, palette = ThemePalette.BRASA, animation = animation, writeCapture = false),
                ))
                assertEquals(MoneyRollFrame(animation.targetCents), animation.frameAt(400_000_000L))
            }
        }
    }

    private fun capture(
        mode: ThemeMode, reducedMotion: Boolean, millis: Int,
        nanos: Long = millis * 1_000_000L, file: File? = null,
        palette: ThemePalette = ThemePalette.ORIGINAL,
        stillFrame: Boolean = false,
        writeCapture: Boolean = true,
        animation: MoneyAmountTransition = transition,
        example: String? = null,
    ): IntArray {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val resolver = activity.contentResolver
        val scaleKeys = listOf(Settings.Global.ANIMATOR_DURATION_SCALE,
            Settings.Global.WINDOW_ANIMATION_SCALE, Settings.Global.TRANSITION_ANIMATION_SCALE)
        val previousScales = scaleKeys.associateWith { Settings.Global.getFloat(resolver, it, 1f) }
        val bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        try {
            scaleKeys.forEach { key -> Settings.Global.putFloat(resolver, key, if (reducedMotion) 0f else 1f) }
            ThemeSettings.savePalette(activity, palette)
            var effectiveScale = -1f
            var composeHost: View? = null
            val frame = animation.frameAt(nanos, reducedMotion)
            activity.setContent {
                KattoTheme(mode) {
                    effectiveScale = LocalKattoMotionScale.current
                    composeHost = LocalView.current
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Surface(Modifier.padding(Space.lg).fillMaxWidth(), shape = ShapeTokens.card,
                            color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                                Text("Saldo manual realizado hoje", style = MaterialTheme.typography.bodyMedium)
                                MoneyRollText(if (stillFrame) MoneyRollFrame(frame.visibleCents) else frame,
                                    animation.startCents, animation.targetCents, MaterialTheme.typography.displaySmall)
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
            val host = checkNotNull(composeHost)
            val owner = host.javaClass.methods.first { it.name == "getSemanticsOwner" }.invoke(host) as SemanticsOwner
            val labels = owner.rootSemanticsNode.textLabels()
            val finalAmount = money(animation.targetCents)
            assertTrue("The destination $finalAmount must be announced", finalAmount in labels)
            if (frame.visibleCents != animation.targetCents) assertFalse(money(frame.visibleCents) in labels)
            root.draw(Canvas(bitmap))
            val outputFile = file ?: System.getenv("KATTO_PHASE3_CAPTURES")?.takeIf { writeCapture }?.let { directory ->
                val prefix = if (reducedMotion) "reduzido" else "movimento"
                val scenario = example?.let { "$it-${palette.name.lowercase()}-" }.orEmpty()
                File(File(directory).apply { mkdirs() }, "$scenario$prefix-${mode.name.lowercase()}-$millis.png")
            }
            outputFile?.outputStream()?.use { output -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) }
            if (outputFile != null && file == null) {
                println("KATTO_ROLL|${outputFile.name}|${money(frame.visibleCents)}|${frame.fraction}")
            }
            val pixels = IntArray(360 * 640)
            bitmap.getPixels(pixels, 0, 360, 0, 0, 360, 640)
            return pixels
        } finally {
            bitmap.recycle()
            controller.destroy()
            previousScales.forEach { (key, value) -> Settings.Global.putFloat(resolver, key, value) }
        }
    }

    private fun SemanticsNode.textLabels(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.textLabels() }

    private fun captureBusyLine(mode: ThemeMode, showLabel: Boolean): IntArray {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val bitmap = Bitmap.createBitmap(360, 80, Bitmap.Config.ARGB_8888)
        try {
            activity.setContent {
                KattoTheme(mode) {
                    CompositionLocalProvider(LocalKattoMotionScale provides 0f) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            if (showLabel) KattoBusyLine(Modifier.fillMaxWidth())
                            else Box(Modifier.fillMaxWidth().height(Space.xs)
                                .background(MaterialTheme.colorScheme.primary))
                        }
                    }
                }
            }
            val root = activity.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(80, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 360, 80)
            root.draw(Canvas(bitmap))
            val pixels = IntArray(360 * 80)
            bitmap.getPixels(pixels, 0, 360, 0, 0, 360, 80)
            return pixels
        } finally {
            bitmap.recycle()
            controller.destroy()
        }
    }
}
