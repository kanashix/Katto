package dev.katto.app

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

internal val LocalKattoMotionScale = staticCompositionLocalOf { 1f }

private val observedMotionSettings = listOf(
    Settings.Global.ANIMATOR_DURATION_SCALE,
    Settings.Global.WINDOW_ANIMATION_SCALE,
    Settings.Global.TRANSITION_ANIMATION_SCALE,
)

internal fun effectiveMotionScale(values: Iterable<Float>): Float {
    val normalized = values.map { it.takeIf(Float::isFinite)?.coerceAtLeast(0f) ?: 1f }
    if (normalized.any { it == 0f }) return 0f
    return normalized.firstOrNull() ?: 1f
}

@Composable
internal fun KattoDialogMotionOwner() {
    val scale = LocalKattoMotionScale.current
    val window = generateSequence(LocalView.current) { it.parent as? View }
        .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window ?: return
    val originalAnimations = remember(window) { window.attributes.windowAnimations }
    // Keep the outgoing window still while Compose disposes its contents.
    SideEffect { window.setWindowAnimations(if (scale == 0f) 0 else originalAnimations) }
}

@Composable
internal fun rememberAndroidMotionScale(): Float {
    val resolver = LocalContext.current.contentResolver
    fun readScale() = effectiveMotionScale(observedMotionSettings.map { key ->
        Settings.Global.getFloat(resolver, key, 1f)
    })
    var scale by remember(resolver) { mutableFloatStateOf(readScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { scale = readScale() }
        }
        observedMotionSettings.forEach { key ->
            resolver.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
        }
        scale = readScale()
        onDispose {
            resolver.unregisterContentObserver(observer)
        }
    }
    return scale
}

@Composable
internal fun KattoBusyLine(modifier: Modifier = Modifier, label: String = "Carregando…") {
    if (LocalKattoMotionScale.current == 0f) {
        Row(
            modifier.fillMaxWidth().clearAndSetSemantics {
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                stateDescription = label
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Box(
                Modifier.weight(1f).height(Space.xs).background(MaterialTheme.colorScheme.primary),
            )
            Text(label, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LinearProgressIndicator(modifier.fillMaxWidth())
    }
}

@Composable
internal fun KattoBusyRing() {
    if (LocalKattoMotionScale.current == 0f) Text(
        "Carregando…",
        modifier = Modifier.clearAndSetSemantics {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            stateDescription = "Carregando…"
        },
    )
    else CircularProgressIndicator()
}
