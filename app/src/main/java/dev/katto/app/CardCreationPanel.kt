package dev.katto.app

import android.os.Build
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

internal fun <T> cardPanelMotion(motionScale: Float = 1f): FiniteAnimationSpec<T> =
    if (motionScale == 0f) snap() else MotionTokens.panel()

internal fun cardScrimAlpha(offset: Float, panelHeight: Int): Float =
    if (panelHeight <= 0) 0f else .32f * (1f - offset.coerceIn(0f, panelHeight.toFloat()) / panelHeight)

@Composable
internal fun CardCreationPanel(
    busy: Boolean,
    saved: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (close: () -> Unit, closing: Boolean, dragHandle: Modifier) -> Unit,
) {
    val motionScale = LocalKattoMotionScale.current
    val visible = remember { MutableTransitionState(motionScale == 0f).apply { targetState = true } }
    val dismiss by rememberUpdatedState(onDismiss)
    val blocked by rememberUpdatedState(busy)
    val close = remember {
        {
            if (!blocked) visible.targetState = false
        }
    }
    val snapBack = remember { Animatable(0f) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var panelHeight by remember { mutableIntStateOf(0) }
    fun sheetOffset() = if (dragging) dragOffset else snapBack.value
    val dragThreshold = with(LocalDensity.current) { Space.huge.toPx() }
    val dragHandle = Modifier.draggable(
        state = rememberDraggableState { delta -> dragOffset = (dragOffset + delta).coerceAtLeast(0f) },
        orientation = Orientation.Vertical,
        enabled = !busy && visible.currentState && visible.targetState,
        onDragStarted = {
            snapBack.stop()
            dragOffset = snapBack.value
            dragging = true
        },
        onDragStopped = { velocity ->
            snapBack.snapTo(dragOffset)
            dragging = false
            if (!blocked && (dragOffset >= dragThreshold || (dragOffset > 0f && velocity > dragThreshold * 12f))) {
                close()
            } else {
                snapBack.animateTo(0f, cardPanelMotion(motionScale))
            }
        },
    )
    LaunchedEffect(saved) {
        if (saved) visible.targetState = false
    }
    LaunchedEffect(visible.isIdle, visible.currentState, visible.targetState) {
        if (visible.isIdle && !visible.currentState && !visible.targetState) dismiss()
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val lightBars = MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.5f
        SideEffect {
            if (window != null) {
                window.setWindowAnimations(0)
                window.setDimAmount(0f)
                window.addFlags(LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // The full-screen dialog draws its own insets, including the keyboard.
                    window.attributes = window.attributes.apply { setFitInsetsTypes(0) }
                    window.setSoftInputMode(LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightNavigationBars = lightBars
                    isAppearanceLightStatusBars = lightBars
                }
            }
        }
        val transition = rememberTransition(visible, label = "Cadastro de cartão")
        Box(Modifier.fillMaxSize()) {
            transition.AnimatedVisibility(
                visible = { it },
                enter = fadeIn(cardPanelMotion(motionScale)),
                exit = fadeOut(cardPanelMotion(motionScale)),
            ) {
                Box(Modifier.fillMaxSize()
                    .graphicsLayer { alpha = cardScrimAlpha(sheetOffset(), panelHeight) }
                    .background(MaterialTheme.colorScheme.scrim)
                    .pointerInput(Unit) { detectTapGestures { close() } })
            }
            transition.AnimatedVisibility(
                visible = { it },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(top = Space.md),
                enter = slideInVertically(cardPanelMotion(motionScale)) { it },
                exit = slideOutVertically(cardPanelMotion(motionScale)) { it },
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                        .onSizeChanged { panelHeight = it.height }
                        .graphicsLayer { translationY = sheetOffset() },
                    shape = RoundedCornerShape(topStart = Space.xl, topEnd = Space.xl),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    content(close, !visible.targetState, dragHandle)
                }
            }
        }
    }
}
