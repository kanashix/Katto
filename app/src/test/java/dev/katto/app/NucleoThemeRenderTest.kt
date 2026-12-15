package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import java.io.File
import java.time.YearMonth
import java.util.concurrent.TimeUnit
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NucleoThemeRenderTest {
    @Test fun disabledActionVariantsRenderNeutralTokensInEveryPaletteAndMode() {
        val captureDir = System.getenv("KATTO_COMPONENT_CAPTURES")?.let { File(it).apply { mkdirs() } }
        for (palette in ThemePalette.entries) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
                try {
                    val activity = controller.get()
                    ThemeSettings.savePalette(activity, palette)
                    activity.setContent {
                        KattoTheme(mode) {
                            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                                    Text("Ações indisponíveis", style = MaterialTheme.typography.headlineSmall)
                                    KattoPrimaryButton(enabled = false, onClick = {}) { Text("Salvar") }
                                    KattoTonalButton(enabled = false, onClick = {}) { Text("Adicionar cartão") }
                                    KattoOutlinedButton(enabled = false, onClick = {}) { Text("Pagar fatura") }
                                    KattoTextButton(enabled = false, onClick = {}) { Text("Descer") }
                                }
                            }
                        }
                    }
                    val root = activity.window.decorView
                    settle(root)
                    val fourActions = root.findDisabledActions()
                    val tokens = nucleoColors(palette, mode == ThemeMode.DARK)
                    assertEquals(4, fourActions.size)
                    assertRenderedActions(root, fourActions, tokens,
                        captureDir?.resolve("${palette.name.lowercase()}-${mode.name.lowercase()}-desabilitados.png"))
                } finally {
                    controller.destroy()
                }
            }
        }
    }

    private fun View.findDisabledActions(): List<SemanticsNode> {
        fun SemanticsNode.disabledNodes(): List<SemanticsNode> =
            if (config.contains(SemanticsProperties.Disabled)) listOf(this)
            else children.flatMap { it.disabledNodes() }

        val owner = javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }?.invoke(this) as? SemanticsOwner
        if (owner != null) return owner.rootSemanticsNode.disabledNodes()
        return if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).findDisabledActions() }
        else emptyList()
    }

    private fun assertRenderedActions(root: View, actions: List<SemanticsNode>, tokens: NucleoColors, file: File?) {
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        try {
            root.draw(Canvas(bitmap))
            for (action in actions) {
                val bounds = action.boundsInRoot
                assertTrue("Visible action must be at least 48 × 48 dp", bounds.width >= 48 && bounds.height >= 48)
                val pixels = IntArray(bounds.width.toInt() * bounds.height.toInt())
                bitmap.getPixels(pixels, 0, bounds.width.toInt(), bounds.left.toInt(), bounds.top.toInt(),
                    bounds.width.toInt(), bounds.height.toInt())
                assertTrue("Disabled action must use the neutral background", pixels.count { it == tokens.disabledContainer.toArgb() } > 100)
                assertTrue("Disabled action must use the neutral text", pixels.any { it == tokens.disabledContent.toArgb() })
            }
            file?.outputStream()?.use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun tokenControlsRenderInEveryPaletteAndMode() {
        val captureDir = System.getenv("KATTO_TOKEN_CAPTURES")?.let { File(it).apply { mkdirs() } }
        for (palette in ThemePalette.entries) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
                try {
                    val activity = controller.get()
                    ThemeSettings.savePalette(activity, palette)
                    val feedback = BankFeedback("Falha na atualização", "A última cópia continua disponível.", BankFeedbackTone.ERROR)
                    activity.setContent {
                        KattoTheme(mode) {
                            val colors = MaterialTheme.colorScheme
                            Surface(Modifier.fillMaxSize(), color = colors.background) {
                                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                                    Text("Controles do tema", style = MaterialTheme.typography.headlineSmall)
                                    KattoTabs(listOf("Reservas", "Metas"), 0, {}, KattoTabStyle.SEGMENT)
                                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                        FilterChip(selected = true, onClick = {}, label = { Text("Despesas") })
                                        FilterChip(selected = false, onClick = {}, label = { Text("Pendentes") })
                                    }
                                    FilledTonalButton(onClick = {}) { Text("Ver atualização") }
                                    BankFeedbackPanel(feedback)
                                }
                                AlertDialog(
                                    onDismissRequest = {},
                                    title = { Text("Atualização bancária") },
                                    text = { BankFeedbackPanel(feedback) },
                                    confirmButton = { TextButton(onClick = {}) { Text("Fechar") } },
                                )
                            }
                        }
                    }
                    val root = activity.window.decorView
                    val stem = "${palette.name.lowercase()}-${mode.name.lowercase()}"
                    val tokens = nucleoColors(palette, mode == ThemeMode.DARK)
                    renderTokenFixture(root, captureDir?.resolve("$stem-controles.png"), tokens.errorContainer.toArgb())
                    val dialog = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
                    renderTokenFixture(dialog, captureDir?.resolve("$stem-dialogo.png"), tokens.errorContainer.toArgb())
                } finally {
                    controller.destroy()
                }
            }
        }
    }

    private fun renderTokenFixture(view: View, file: File?, errorBackground: Int) {
        settle(view)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            assertTrue("The error surface must use the theme token", pixels.count { it == errorBackground } > 100)
            file?.outputStream()?.use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun settle(view: View) {
        repeat(4) {
            view.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 360, 640)
            shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
        }
    }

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
                    settle(root)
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
