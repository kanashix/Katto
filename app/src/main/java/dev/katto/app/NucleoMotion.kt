package dev.katto.app

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics

internal val LocalKattoMotionScale = staticCompositionLocalOf { 1f }

@Composable
internal fun rememberAndroidMotionScale(): Float {
    val resolver = LocalContext.current.contentResolver
    fun readScale() = Settings.Global
        .getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        .takeIf { it.isFinite() && it >= 0f } ?: 1f
    var scale by remember(resolver) { mutableFloatStateOf(readScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { scale = readScale() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        scale = readScale()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return scale
}

@Composable
internal fun KattoBusyLine(modifier: Modifier = Modifier) {
    if (LocalKattoMotionScale.current == 0f) {
        Box(modifier.height(Space.xs).background(MaterialTheme.colorScheme.primary).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        })
    } else {
        LinearProgressIndicator(modifier)
    }
}

@Composable
internal fun KattoBusyRing() {
    if (LocalKattoMotionScale.current == 0f) Text("Carregando…")
    else CircularProgressIndicator()
}
