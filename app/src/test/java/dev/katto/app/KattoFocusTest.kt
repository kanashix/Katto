package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h760dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalComposeUiApi::class)
class KattoFocusTest {
    @Test fun keyboardAndDpadMoveVisibleFocusInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                val activity = controller.get()
                val root = activity.window.decorView
                val first = FocusRequester()
                lateinit var input: InputModeManager
                ThemeSettings.savePalette(activity, ThemePalette.ORIGINAL)
                activity.setContent {
                    KattoTheme(mode) {
                        val manager = LocalInputModeManager.current
                        SideEffect { input = manager }
                        Surface {
                            Column {
                                KattoPrimaryButton({}, Modifier.fillMaxWidth().padding(Space.md).focusRequester(first)) {
                                    Text("Novo lançamento")
                                }
                                Column(Modifier.weight(1f)) {
                                    Ledger(
                                        Snapshot(), YearMonth.of(2026, 11), null, "Conexão indisponível", false,
                                        mapOf("Banco de teste" to "2026-11-24T12:41:00Z"), {}, null, {}, {}, onEntry = {},
                                    )
                                }
                                KattoExpandableNavigation(listOf("Resumo", "Extrato", "Agenda", "Planejar"), "Extrato", {})
                            }
                        }
                    }
                }
                root.settle()
                assertTrue(input.requestInputMode(InputMode.Keyboard))
                first.requestFocus()
                root.settle()
                assertEquals("Novo lançamento", root.focusLabel())
                root.capture("${mode.name.lowercase()}-botao")

                root.key(KeyEvent.KEYCODE_TAB)
                assertEquals("Buscar lançamento", root.focusLabel())
                root.key(KeyEvent.KEYCODE_TAB)
                assertEquals("Todos", root.focusLabel())
                val before = root.frame()
                root.key(KeyEvent.KEYCODE_DPAD_RIGHT)
                assertEquals("Receitas", root.focusLabel())
                val after = root.frame()
                try {
                    val ink = nucleoColors(ThemePalette.ORIGINAL, mode == ThemeMode.DARK).brand.toArgb()
                    val added = (140 until 220).sumOf { x ->
                        (0 until 230).count { y -> before.getPixel(x,y) != ink && after.getPixel(x,y) == ink }
                    }
                    assertTrue("$mode: the focused tab should acquire a brand outline", added > 100)
                    System.getenv("KATTO_A3_CAPTURES")?.let { directory ->
                        val folder = File(directory).apply { mkdirs() }
                        folder.resolve("${mode.name.lowercase()}.png").outputStream().use {
                            assertTrue(after.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    }
                } finally {
                    before.recycle()
                    after.recycle()
                }
                repeat(12) {
                    if (root.focusLabel() != "Extrato") root.key(KeyEvent.KEYCODE_TAB)
                }
                assertEquals("Extrato", root.focusLabel())
                root.capture("${mode.name.lowercase()}-navegacao")
            } finally {
                controller.destroy()
            }
        }
    }

    @Test fun tabReachesEntryFieldsAndDisplaysFocusInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            try {
                val activity = controller.get()
                val root = activity.window.decorView
                val first = FocusRequester()
                lateinit var input: InputModeManager
                ThemeSettings.savePalette(activity, ThemePalette.ORIGINAL)
                activity.setContent {
                    KattoTheme(mode) {
                        val manager = LocalInputModeManager.current
                        SideEffect { input = manager }
                        Surface {
                            Column(Modifier.fillMaxWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                                Text("Novo lançamento", style = MaterialTheme.typography.titleLarge)
                                Box(Modifier.focusRequester(first)) {
                                    Choices(listOf("expense" to "Despesa", "income" to "Receita"), "expense", {})
                                }
                                Field("Descrição", "", {})
                                MoneyField("Valor em reais", "", {})
                            }
                        }
                    }
                }
                root.settle()
                assertTrue(input.requestInputMode(InputMode.Keyboard))
                first.requestFocus()
                root.settle()
                assertEquals("Despesa", root.focusLabel())
                root.key(KeyEvent.KEYCODE_TAB)
                assertEquals("Receita", root.focusLabel())
                root.capture("${mode.name.lowercase()}-chip")
                root.key(KeyEvent.KEYCODE_TAB)
                assertEquals("Descrição", root.focusLabel())
                val ink = nucleoColors(ThemePalette.ORIGINAL, mode == ThemeMode.DARK).brand.toArgb()
                root.captureField("${mode.name.lowercase()}-descricao", ink, 138..204)
                root.key(KeyEvent.KEYCODE_TAB)
                assertEquals("Valor em reais", root.focusLabel())
                root.captureField("${mode.name.lowercase()}-valor", ink, 214..280)
            } finally {
                controller.destroy()
            }
        }
    }

    private fun View.settle() {
        repeat(4) {
            measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(760, View.MeasureSpec.EXACTLY))
            layout(0, 0, 360, 760)
            shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
        }
    }

    private fun View.key(code: Int) {
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        settle()
    }

    private fun View.frame(): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun View.capture(name: String) {
        val directory = System.getenv("KATTO_A3_CAPTURES") ?: return
        val frame = frame()
        try {
            frame.saveCapture(directory, name)
        } finally {
            frame.recycle()
        }
    }

    private fun View.captureField(name: String, ink: Int, fieldRows: IntRange) {
        val directory = System.getenv("KATTO_A3_CAPTURES") ?: return
        repeat(8) {
            settle()
            val frame = frame()
            try {
                if (fieldRows.any { y -> (160..300).all { x -> frame.getPixel(x, y) == ink } }) {
                    frame.saveCapture(directory, name)
                    return
                }
            } finally {
                frame.recycle()
            }
        }
        error("$name: native focus border did not render")
    }

    private fun Bitmap.saveCapture(directory: String, name: String) {
        File(directory).apply { mkdirs() }.resolve("$name.png").outputStream().use {
            assertTrue(compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun View.focusLabel(): String? = nodes()
        .firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }
        ?.let { semanticLabels(it).firstOrNull() }

    private fun semanticLabels(node: SemanticsNode): Sequence<String> = descendants(node).flatMap {
        (it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { label -> label.text }).asSequence()
    }

    private fun View.nodes(): Sequence<SemanticsNode> {
        val owner = javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }?.invoke(this) as? SemanticsOwner
        return if (owner != null) descendants(owner.rootSemanticsNode)
        else if (this is ViewGroup) (0 until childCount).asSequence().flatMap { getChildAt(it).nodes() }
        else emptySequence()
    }

    private fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
        sequenceOf(node) + node.children.asSequence().flatMap(::descendants)
}
