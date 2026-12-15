package dev.katto.app

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.roundToLong

internal data class MoneyRollFrame(val lower: Long, val upper: Long = lower, val fraction: Float = 0f) {
    val visibleCents: Long get() = if (fraction < 0.5f) lower else upper
    val position: Double get() = lower.toDouble() + fraction
}

/** Interpolates the amount as a whole so every visible intermediate value is a real amount. */
internal class MoneyAmountTransition(
    val startCents: Long,
    val targetCents: Long,
    private val startFrame: MoneyRollFrame = MoneyRollFrame(startCents),
) {
    private val spring = MotionTokens.monotonicMoneySpring
    val durationNanos = spring.getDurationNanos(0f, 1f, 0f)

    fun frameAt(nanos: Long, reducedMotion: Boolean = false): MoneyRollFrame {
        if (reducedMotion || nanos >= durationNanos) return MoneyRollFrame(targetCents)
        if (nanos <= 0L) return startFrame
        val progress = spring.getValueFromNanos(nanos, 0f, 1f, 0f).coerceIn(0f, 1f)
        val position = startFrame.position + (targetCents.toDouble() - startFrame.position) * progress
        val integral = floor(position)
        val last = maxOf(startFrame.upper, targetCents)
        val lower = integral.toLong().coerceIn(minOf(startFrame.lower, targetCents), last)
        val fraction = (position - integral).toFloat()
        return if (fraction <= 0f || lower == last) MoneyRollFrame(lower)
        else if (fraction >= 1f) MoneyRollFrame(lower + 1)
        else MoneyRollFrame(lower, lower + 1, fraction)
    }

    fun valueAt(nanos: Long, reducedMotion: Boolean = false): Long = frameAt(nanos, reducedMotion).visibleCents

    fun retargetAt(nanos: Long, target: Long): MoneyAmountTransition {
        val frame = frameAt(nanos)
        return MoneyAmountTransition(frame.visibleCents, target, frame)
    }
}

internal fun scaledMotionNanos(frameNanos: Long, scale: Float): Long =
    if (!scale.isFinite() || scale <= 0f) frameNanos
    else (frameNanos.toDouble() / scale).roundToLong()

@Composable
internal fun AnimatedMoney(value: Long, style: TextStyle, modifier: Modifier = Modifier) {
    val durationScale = LocalKattoMotionScale.current
    var transition by remember { mutableStateOf(MoneyAmountTransition(value, value)) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(value, durationScale) {
        transition = transition.retargetAt(elapsed, value)
        elapsed = 0L
        if (durationScale == 0f || transition.frameAt(0) == MoneyRollFrame(value)) {
            elapsed = transition.durationNanos
            return@LaunchedEffect
        }

        var previousFrame = withFrameNanos { it }
        do {
            val frame = withFrameNanos { it }
            elapsed += scaledMotionNanos(frame - previousFrame, durationScale)
                .coerceAtMost(transition.durationNanos - elapsed)
            previousFrame = frame
        } while (elapsed < transition.durationNanos)
        elapsed = transition.durationNanos
    }

    MoneyRollText(
        if (durationScale == 0f) MoneyRollFrame(value) else transition.frameAt(elapsed),
        transition.startCents,
        value,
        style,
        modifier,
    )
}

@Composable
internal fun MoneyRollText(frame: MoneyRollFrame, start: Long, target: Long, style: TextStyle, modifier: Modifier = Modifier) {
    val tabular = style.withTabularDigits()
    val color = tabular.color.takeOrElse { LocalContentColor.current }
    val finalText = remember(target) { money(target) }
    val visibleText = money(frame.visibleCents)
    val otherText = if (frame.lower == frame.upper) visibleText
        else money(if (frame.visibleCents == frame.lower) frame.upper else frame.lower)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val reservedWidth = remember(start, finalText, tabular, measurer) {
        maxOf(measurer.measure(AnnotatedString(money(start)), tabular).size.width,
            measurer.measure(AnnotatedString(finalText), tabular).size.width)
    }
    Text(
        text = visibleText,
        modifier = modifier.widthIn(min = with(density) { reservedWidth.toDp() })
            .clearAndSetSemantics { text = AnnotatedString(finalText) }
            .then(if (visibleText == otherText) Modifier else Modifier.drawWithCache {
                val current = measurer.measure(AnnotatedString(visibleText), tabular, maxLines = 1)
                if (current.size.width > size.width) {
                    onDrawWithContent { drawContent() }
                } else {
                    val other = measurer.measure(AnnotatedString(otherText), tabular, maxLines = 1)
                    val currentIsLower = frame.visibleCents == frame.lower
                    val lineHeight = current.getLineBottom(0) - current.getLineTop(0)
                    val currentOffset = (if (currentIsLower) -frame.fraction else 1f - frame.fraction) * lineHeight
                    val otherOffset = currentOffset + if (currentIsLower) lineHeight else -lineHeight
                    onDrawWithContent {
                        var edge = 0f
                        for ((index, digit) in visibleText.withIndex()) {
                            val otherIndex = index + otherText.length - visibleText.length
                            val nextDigit = otherText.getOrNull(otherIndex)
                            if (!digit.isDigit() || nextDigit?.isDigit() != true || digit == nextDigit) continue
                            val cell = current.getBoundingBox(index)
                            val nextCell = other.getBoundingBox(otherIndex)
                            clipRect(left = edge, right = cell.left) { drawText(current, color) }
                            clipRect(left = cell.left, right = cell.right, bottom = lineHeight) {
                                drawText(current, color, Offset(0f, currentOffset))
                                drawText(other, color, Offset(cell.left - nextCell.left, otherOffset))
                            }
                            edge = cell.right
                        }
                        clipRect(left = edge) { drawText(current, color) }
                    }
                }
            }),
        style = tabular,
    )
}
