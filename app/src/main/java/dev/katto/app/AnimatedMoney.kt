package dev.katto.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.roundToInt

private fun String.digits() = filter { it in '0'..'9' }.map(Char::digitToInt)
private fun String.digitPattern() = map { if (it in '0'..'9') '0' else it }.joinToString("")

internal class OdometerTransition(start: List<Float>, target: String) {
    private val from = start.map { it.mod(10f) }
    private val destination = restingDigits(target)
    private val to = destination.zip(from).map { (digit, position) ->
        position + (digit - position + 5f).mod(10f) - 5f
    }
    private val spring = MotionTokens.digitSpring
    val durationNanos = from.zip(to).maxOfOrNull { (a, b) ->
        if (a == b) 0L else spring.getDurationNanos(a, b, 0f)
    } ?: 0L

    fun renderAt(nanos: Long, reducedMotion: Boolean = false): List<Float> = when {
        reducedMotion || nanos >= durationNanos -> destination
        nanos <= 0L -> from
        else -> from.zip(to).map { (a, b) -> spring.getValueFromNanos(nanos, a, b, 0f).mod(10f) }
    }
}

internal fun restingDigits(value: String): List<Float> = value.digits().map(Int::toFloat)

@Composable
internal fun AnimatedMoney(value: Long, style: TextStyle) {
    val amount = money(value)
    val tabular = style.withTabularDigits()
    val scale = LocalKattoMotionScale.current
    if (scale == 0f) {
        OdometerColumns(amount, tabular) { restingDigits(amount) }
        return
    }
    val pattern = amount.digitPattern()
    Box(Modifier.clearAndSetSemantics { text = AnnotatedString(amount) }) {
        Crossfade(targetState = pattern, animationSpec = MotionTokens.panel(), label = "Formato do saldo") { layer ->
            var retained by remember(layer) { mutableStateOf(amount) }
            val shown = if (layer == pattern) amount else retained
            SideEffect { if (layer == pattern) retained = amount }
            RollingAmount(shown, tabular, scale)
        }
    }
}

@Composable
private fun RollingAmount(amount: String, style: TextStyle, durationScale: Float) {
    var motion by remember { mutableStateOf(OdometerTransition(restingDigits(amount), amount)) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(amount, durationScale) {
        motion = OdometerTransition(motion.renderAt(elapsed), amount)
        elapsed = 0L
        if (motion.durationNanos > 0L) {
            val start = withFrameNanos { it }
            do {
                elapsed = withFrameNanos { ((it - start) / durationScale.toDouble()).toLong() }
            } while (elapsed < motion.durationNanos)
        }
    }
    OdometerColumns(amount, style) { motion.renderAt(elapsed) }
}

@Composable
internal fun OdometerColumns(amount: String, style: TextStyle, positions: () -> List<Float>) {
    val color = LocalContentColor.current
    val measurer = rememberTextMeasurer(cacheSize = 10)
    val masks = remember(amount) {
        buildAnnotatedString {
            append(amount)
            amount.forEachIndexed { index, char ->
                if (char in '0'..'9') addStyle(SpanStyle(color = Color.Transparent), index, index + 1)
            }
        }
    }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        masks,
        style = style.withTabularDigits(),
        onTextLayout = { textLayout = it },
        modifier = Modifier.drawWithContent {
            drawContent()
            val layout = textLayout ?: return@drawWithContent
            val frame = positions()
            var digitIndex = 0
            amount.forEachIndexed { index, char ->
                if (char !in '0'..'9') return@forEachIndexed
                val position = frame.getOrElse(digitIndex++) { char.digitToInt().toFloat() }
                val digit = position.roundToInt()
                val offset = (digit - position) * Space.xs.toPx()
                val bounds = layout.getBoundingBox(index)
                val line = layout.getLineForOffset(index)
                clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
                    val glyph = measurer.measure((digit % 10).toString(), style.withTabularDigits(), softWrap = false)
                    drawText(
                        glyph, color,
                        topLeft = Offset(bounds.center.x - glyph.size.width / 2f,
                            layout.getLineBaseline(line) - glyph.firstBaseline + offset),
                    )
                }
            }
        },
    )
}
