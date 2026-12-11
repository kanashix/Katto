package dev.katto.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp

@Composable
internal fun Modifier.kattoFocusRing(shape: Shape = ShapeTokens.small): Modifier {
    val focused = remember { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    val colors = LocalNucleoColors.current
    return onFocusChanged { focused.value = it.isFocused }.drawWithCache {
        val stroke = 2.dp.toPx()
        // Keep the ring inside clipped scrolling rows and off the control's edge.
        val inset = 3.dp.toPx()
        val outline = shape.createOutline(
            Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f)),
            layoutDirection,
            this,
        )
        onDrawWithContent {
            drawContent()
            if (focused.value && input.inputMode == InputMode.Keyboard) {
                translate(inset, inset) {
                    // The contrasting edge separates the brand ring from a selected brand fill.
                    drawOutline(outline, colors.onBrand, style = Stroke(stroke * 2))
                    drawOutline(outline, colors.brand, style = Stroke(stroke))
                }
            }
        }
    }
}
