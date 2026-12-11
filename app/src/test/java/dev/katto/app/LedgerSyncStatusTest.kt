package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.File
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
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
@Config(sdk = [35], qualifiers = "w360dp-h760dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LedgerSyncStatusTest {
    @Test fun lightThemePreservesLastCopyOnFailure() = checkStatus(ThemeMode.LIGHT)
    @Test fun darkThemePreservesLastCopyOnFailure() = checkStatus(ThemeMode.DARK)

    @Test fun failedStatusAndPrimaryActionRenderInAllPalettes() {
        val captureDir = System.getenv("KATTO_A1_CAPTURES")?.let { File(it).apply { mkdirs() } }
        val copy = LocalDateTime.of(2026, 11, 24, 9, 41)
        for (palette in ThemePalette.entries) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val file = captureDir?.resolve("${palette.name.lowercase()}-${mode.name.lowercase()}.png")
                val frame = render(
                    mode, "Falha ao atualizar", copy, issue = "Conexão indisponível",
                    comparisonPalette = palette, capture = file,
                )
                assertTrue("Conexão indisponível" in frame.labels)
                assertTrue("Nova compra" in frame.labels)
            }
        }
    }

    private fun checkStatus(mode: ThemeMode) {
        val copy = LocalDateTime.of(2026, 11, 24, 9, 41)
        val originalTime = "Última cópia · 24/11 às 09:41"
        val refreshed = render(mode, "Atualizado", copy)
        assertTrue(originalTime in refreshed.labels)
        val updating = render(mode, "Atualizando…", copy, phase = BankSyncPhase.TRANSACTIONS)
        assertTrue(originalTime in updating.labels)
        assertEquals(true, updating.buttonDisabled)
        assertEquals(refreshed.buttonBounds, updating.buttonBounds)

        val failed = render(mode, "Falha ao atualizar", copy, issue = "Conexão indisponível")
        assertTrue(originalTime in failed.labels)
        assertTrue("Conexão indisponível" in failed.labels)
        assertEquals(false, failed.buttonDisabled)
        assertEquals(refreshed.buttonBounds, failed.buttonBounds)

        val recovered = render(mode, "Atualizado", copy.plusHours(1))
        assertFalse(originalTime in recovered.labels)
        assertTrue("Última cópia · 24/11 às 10:41" in recovered.labels)
    }

    private data class LedgerFrame(
        val labels: Set<String>,
        val buttonDisabled: Boolean,
        val buttonBounds: Rect,
    )

    private fun render(
        mode: ThemeMode, expected: String, copy: LocalDateTime,
        phase: BankSyncPhase? = null, issue: String? = null,
        comparisonPalette: ThemePalette? = null, capture: File? = null,
    ): LedgerFrame {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val dates = mapOf("Banco de teste" to copy.atZone(ZoneId.systemDefault()).toInstant().toString())
        val root = controller.get().window.decorView
        try {
            ThemeSettings.savePalette(controller.get(), comparisonPalette ?: ThemePalette.ORIGINAL)
            controller.get().setContent {
                KattoTheme(mode) {
                    Surface {
                        Column {
                            if (comparisonPalette != null) {
                                KattoPrimaryButton({}, Modifier.padding(Space.md)) { Text("Nova compra") }
                            }
                            Ledger(
                                Snapshot(), YearMonth.of(2026, 11), phase, issue, false,
                                dates, {}, null, {}, {}, onEntry = {},
                            )
                        }
                    }
                }
            }
            repeat(4) {
                root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(760, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, 360, 760)
                shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
            }
            val labels = root.labels()
            val status = labels.getValue("Extrato bancário · $expected")
            assertEquals(LiveRegionMode.Polite, status.config.getOrNull(SemanticsProperties.LiveRegion))
            val button = labels.getValue("Sincronizar extrato bancário")
            if (comparisonPalette != null) {
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                try {
                    root.draw(Canvas(bitmap))
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    val colors = nucleoColors(comparisonPalette, mode == ThemeMode.DARK)
                    assertTrue("$comparisonPalette $mode: missing error tint", colors.error.toArgb() in pixels)
                    assertTrue("$comparisonPalette $mode: missing brand fill", colors.brand.toArgb() in pixels)
                    capture?.outputStream()?.use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally {
                    bitmap.recycle()
                }
            }
            return LedgerFrame(labels.keys, button.config.getOrNull(SemanticsProperties.Disabled) != null, button.boundsInRoot)
        } finally {
            controller.destroy()
        }
    }

    private fun View.labels(): Map<String, SemanticsNode> {
        fun nodes(view: View): Sequence<SemanticsNode> = sequence {
            val provider = view.javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }
            val owner = provider?.invoke(view) as? SemanticsOwner
            if (owner != null) yieldAll(descendants(owner.rootSemanticsNode))
            if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(nodes(view.getChildAt(index)))
        }
        return nodes(this).flatMap { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val descriptions = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            (text + descriptions).map { it to node }
        }.toMap()
    }

    private fun descendants(node: SemanticsNode): Sequence<SemanticsNode> = sequence {
        yield(node)
        node.children.forEach { yieldAll(descendants(it)) }
    }
}
