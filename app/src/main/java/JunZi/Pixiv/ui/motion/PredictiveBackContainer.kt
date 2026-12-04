package JunZi.Pixiv.ui.motion

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Stable
internal class PredictiveBackProgressState {
    var progress by mutableFloatStateOf(0f)
        private set
    var commitExitProgress by mutableFloatStateOf(0f)
        private set
    var revealProgress by mutableFloatStateOf(0f)
        private set
    var swipeEdge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
        private set
    var isActive by mutableStateOf(false)
        private set

    internal fun update(
        progress: Float,
        commitExitProgress: Float,
        revealProgress: Float,
        swipeEdge: Int,
        isActive: Boolean,
    ) {
        this.progress = sanitizeBackProgress(progress, fallback = 0f)
        this.commitExitProgress = sanitizeBackProgress(commitExitProgress, fallback = 0f)
        this.revealProgress = sanitizeBackProgress(revealProgress, fallback = 0f)
        this.swipeEdge = swipeEdge
        this.isActive = isActive
    }

    internal fun reset() {
        progress = 0f
        commitExitProgress = 0f
        revealProgress = 0f
        swipeEdge = BackEventCompat.EDGE_LEFT
        isActive = false
    }
}

internal fun computePredictiveRevealProgress(
    gestureProgress: Float,
    commitExitProgress: Float,
): Float {
    val p = sanitizeBackProgress(gestureProgress, fallback = 0f)
    val exitP = sanitizeBackProgress(commitExitProgress, fallback = 0f)
    if (p <= 0.002f && exitP <= 0.002f) return 0f
    val dragEased = PuxivMotionTokens.PredictiveGestureEasing.transform(p)
    val exitEased = PuxivMotionTokens.PredictiveCommitEasing.transform(exitP)
    val baseReveal = 0.52f * dragEased
    return (baseReveal + (1f - baseReveal) * exitEased).coerceIn(0f, 1f)
}

internal fun sanitizeBackProgress(raw: Float, fallback: Float = 0f): Float {
    return if (raw.isFinite() && raw >= 0f) {
        raw.coerceAtMost(1f)
    } else {
        if (fallback.isFinite() && fallback >= 0f) fallback.coerceAtMost(1f) else 0f
    }
}

internal tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

@Stable
internal class PredictiveBackGestureState {
    var isActive by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var swipeEdge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
        private set
    var initialTouchY by mutableFloatStateOf(0f)
        private set
    var currentTouchY by mutableFloatStateOf(0f)
        private set

    val touchDeltaY: Float
        get() {
            val delta = currentTouchY - initialTouchY
            return if (delta.isFinite()) delta else 0f
        }

    internal fun start(event: BackEventCompat, sanitizedProgress: Float) {
        val touchY = if (event.touchY.isFinite()) event.touchY else 0f
        isActive = true
        swipeEdge = event.swipeEdge
        initialTouchY = touchY
        currentTouchY = touchY
        progress = sanitizedProgress
    }

    internal fun update(event: BackEventCompat, sanitizedProgress: Float) {
        isActive = true
        swipeEdge = event.swipeEdge
        if (event.touchY.isFinite()) {
            currentTouchY = event.touchY
        }
        progress = sanitizedProgress
    }

    internal fun finishTracking() {
        isActive = false
    }

    internal fun reset() {
        isActive = false
        progress = 0f
        initialTouchY = 0f
        currentTouchY = 0f
    }
}

@Composable
internal fun rememberPredictiveBackGestureState(): PredictiveBackGestureState =
    remember { PredictiveBackGestureState() }

/**
 * Directly attaches an [OnBackPressedCallback] to `ComponentActivity.onBackPressedDispatcher`
 * with NaN/non-finite progress sanitization and two-phase continuity:
 * 1) `animatedProgress` follows the finger edge drag;
 * 2) on commit (`handleOnBackPressed`), `commitExitProgress` slides & fades the foreground smoothly
 *    out from the exact release pose while `animatedProgress` finishes settling the underlying
 *    destination to rest (1.0x scale, 1.0 alpha), preventing any snap or double transition.
 *
 * [onCommitBack] returns `true` if this layer remains mounted to display the destination content
 * (e.g., `MainShell` switching tabs or transient stack popping within `TRANSIENT_SCREENS`),
 * or `false` if this overlay layer itself is being dismissed (`AnimatedVisibility` exiting).
 */
@Composable
internal fun PredictiveBackLayer(
    enabled: Boolean,
    onCommitBack: suspend (fromPredictiveGesture: Boolean) -> Boolean,
    modifier: Modifier = Modifier,
    allowUnderlyingDuringGesture: Boolean = true,
    transparentBackdropDuringGesture: Boolean = false,
    anchorToBottomCorners: Boolean = false,
    progressState: PredictiveBackProgressState? = null,
    underlayContent: @Composable (progress: Float) -> Unit,
    foregroundContent: @Composable () -> Unit,
) {
    val motion = LocalPuxivMotionConfig.current
    val currentMotion by rememberUpdatedState(motion)
    val currentOnCommitBack by rememberUpdatedState(onCommitBack)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentAllowUnderlying by rememberUpdatedState(allowUnderlyingDuringGesture)
    val scope = rememberCoroutineScope()
    val state = rememberPredictiveBackGestureState()
    val animatedProgress = remember { Animatable(0f) }
    val commitExitProgress = remember { Animatable(0f) }
    var isCommitting by remember { mutableStateOf(false) }
    var holdUnderlayDuringCommit by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val ownerDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val dispatcher = remember(context, ownerDispatcher) {
        context.findComponentActivity()?.onBackPressedDispatcher ?: ownerDispatcher
    }

    val dynamicCornerShape = remember(animatedProgress, motion.predictiveBackEnabled, motion.reducedMotionEnabled) {
        RoundedCornerShape(
            object : CornerSize {
                override fun toPx(shapeSize: Size, density: Density): Float {
                    if (!motion.predictiveBackEnabled || motion.reducedMotionEnabled) return 0f
                    val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
                    if (p <= 0.002f) return 0f
                    val eased = PuxivMotionTokens.PredictiveGestureEasing.transform(p)
                    return with(density) { (eased * PuxivMotionTokens.PredictiveCornerRadiusMaxDp).dp.toPx() }
                }
            },
        )
    }

    LaunchedEffect(progressState, motion.predictiveBackEnabled) {
        if (progressState == null) return@LaunchedEffect
        if (!motion.predictiveBackEnabled) {
            progressState.reset()
            return@LaunchedEffect
        }
        snapshotFlow {
            val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
            val exitP = sanitizeBackProgress(commitExitProgress.value, fallback = 0f)
            val reveal = computePredictiveRevealProgress(p, exitP)
            val active = state.isActive || isCommitting || p > 0.002f || (exitP > 0.002f && exitP < 1f)
            listOf(p, exitP, reveal, state.swipeEdge.toFloat(), if (active) 1f else 0f)
        }
            .distinctUntilChanged()
            .collect { values ->
                val p = values[0]
                val exitP = values[1]
                val reveal = values[2]
                val edge = values[3].toInt()
                val active = values[4] > 0.5f
                progressState.update(
                    progress = if (active) p else 0f,
                    commitExitProgress = if (active) exitP else 0f,
                    revealProgress = if (active) reveal else 0f,
                    swipeEdge = edge,
                    isActive = active,
                )
            }
    }

    LaunchedEffect(enabled) {
        if (!isCommitting && !state.isActive && !animatedProgress.isRunning && !commitExitProgress.isRunning) {
            if (enabled) {
                if (commitExitProgress.value > 0f) {
                    commitExitProgress.snapTo(0f)
                }
                if (animatedProgress.value > 0f) {
                    animatedProgress.snapTo(0f)
                }
            } else if (commitExitProgress.value == 0f && animatedProgress.value > 0f) {
                animatedProgress.snapTo(0f)
            }
        }
    }

    if (dispatcher != null) {
        val callback = remember(dispatcher) {
            object : OnBackPressedCallback(false) {
                private var lastGoodProgress = 0f
                private var started = false
                private var hadVisualProgress = false
                private var settleJob: Job? = null

                override fun handleOnBackStarted(backEvent: BackEventCompat) {
                    settleJob?.cancel()
                    isCommitting = false
                    holdUnderlayDuringCommit = false
                    started = true
                    val p = sanitizeBackProgress(backEvent.progress, fallback = 0f)
                    lastGoodProgress = p
                    hadVisualProgress = p > 0.002f
                    state.start(backEvent, p)
                    Log.d("PuxivBack", "start edge=${backEvent.swipeEdge} raw=${backEvent.progress} sanitized=$p")
                    settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        commitExitProgress.snapTo(0f)
                        if (currentMotion.predictiveBackEnabled) {
                            animatedProgress.snapTo(p)
                        }
                    }
                }

                override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                    val p = sanitizeBackProgress(backEvent.progress, fallback = lastGoodProgress)
                    lastGoodProgress = p
                    if (!started) {
                        started = true
                        state.start(backEvent, p)
                    } else {
                        state.update(backEvent, p)
                    }
                    if (p > 0.002f) {
                        hadVisualProgress = true
                    }
                    if (currentMotion.predictiveBackEnabled) {
                        settleJob?.cancel()
                        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            animatedProgress.snapTo(p)
                        }
                    }
                }

                override fun handleOnBackPressed() {
                    settleJob?.cancel()
                    val finalProgress = sanitizeBackProgress(animatedProgress.value, fallback = lastGoodProgress)
                    val shouldAnimateCommit = started &&
                        hadVisualProgress &&
                        currentMotion.predictiveBackEnabled &&
                        finalProgress > 0.002f
                    Log.d(
                        "PuxivBack",
                        "commit started=$started hadVisualProgress=$hadVisualProgress finalProgress=$finalProgress animate=$shouldAnimateCommit",
                    )
                    lastGoodProgress = 0f
                    started = false
                    hadVisualProgress = false

                    if (!shouldAnimateCommit) {
                        isCommitting = false
                        holdUnderlayDuringCommit = false
                        state.reset()
                        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            commitExitProgress.snapTo(0f)
                            animatedProgress.snapTo(0f)
                            currentOnCommitBack(false)
                        }
                    } else {
                        val settleFrom = finalProgress.coerceAtLeast(0.08f)
                        val reduced = currentMotion.reducedMotionEnabled
                        val hadUnderlay = currentAllowUnderlying
                        isCommitting = true
                        holdUnderlayDuringCommit = hadUnderlay
                        state.finishTracking()
                        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            var keepHiddenUntilSwap = false
                            try {
                                animatedProgress.snapTo(settleFrom)
                                commitExitProgress.snapTo(0f)
                                val settleSpec = PuxivMotionTokens.predictiveCommitTween<Float>(reduced)
                                val exitSpec = PuxivMotionTokens.predictiveCommitLinearTween<Float>(reduced)
                                coroutineScope {
                                    launch {
                                        animatedProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = settleSpec,
                                        )
                                    }
                                    launch {
                                        commitExitProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = exitSpec,
                                        )
                                    }
                                }
                                val stayMountedWithNewContent = currentOnCommitBack(true)
                                keepHiddenUntilSwap = stayMountedWithNewContent
                                if (stayMountedWithNewContent) {
                                    // Wait for Compose to commit the popped destination frame while the
                                    // foreground remains at alpha = 0f and underlay sits at 1.0f.
                                    withFrameNanos { }
                                    withFrameNanos { }
                                    commitExitProgress.snapTo(0f)
                                    animatedProgress.snapTo(0f)
                                    progressState?.reset()
                                }
                            } finally {
                                if (!keepHiddenUntilSwap) {
                                    progressState?.reset()
                                }
                                state.reset()
                                holdUnderlayDuringCommit = false
                                isCommitting = false
                            }
                        }
                    }
                }

                override fun handleOnBackCancelled() {
                    settleJob?.cancel()
                    isCommitting = false
                    holdUnderlayDuringCommit = false
                    val cancelFrom = sanitizeBackProgress(animatedProgress.value, fallback = lastGoodProgress)
                    Log.d("PuxivBack", "cancelled from=$cancelFrom")
                    lastGoodProgress = 0f
                    started = false
                    hadVisualProgress = false
                    state.finishTracking()
                    settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            commitExitProgress.snapTo(0f)
                            if (cancelFrom > 0.002f && currentMotion.predictiveBackEnabled) {
                                animatedProgress.snapTo(cancelFrom)
                                animatedProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = PuxivMotionTokens.springCancel(currentMotion.reducedMotionEnabled),
                                )
                            } else {
                                animatedProgress.snapTo(0f)
                            }
                        } finally {
                            state.reset()
                        }
                    }
                }

                fun dispose() {
                    settleJob?.cancel()
                    settleJob = null
                    isCommitting = false
                    holdUnderlayDuringCommit = false
                    lastGoodProgress = 0f
                    started = false
                    hadVisualProgress = false
                    remove()
                }
            }
        }

        SideEffect {
            if (callback.isEnabled != currentEnabled) {
                callback.isEnabled = currentEnabled
                Log.d("PuxivBack", "callback isEnabled=${currentEnabled}")
            }
        }

        DisposableEffect(dispatcher, callback) {
            callback.isEnabled = currentEnabled
            dispatcher.addCallback(callback)
            Log.d("PuxivBack", "callback attached enabled=${callback.isEnabled}")
            onDispose {
                Log.d("PuxivBack", "callback detached")
                callback.dispose()
                isCommitting = false
                holdUnderlayDuringCommit = false
                state.reset()
                progressState?.reset()
            }
        }
    }

    val isUnderlayAttached = (allowUnderlyingDuringGesture || holdUnderlayDuringCommit) &&
        motion.predictiveBackEnabled

    Box(modifier = modifier.fillMaxSize()) {
        if (isUnderlayAttached) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
                        val exitP = sanitizeBackProgress(commitExitProgress.value, fallback = 0f)
                        val reveal = computePredictiveRevealProgress(p, exitP)
                        if (reveal > 0.002f) {
                            val minScale = if (motion.reducedMotionEnabled) 1f else PuxivMotionTokens.PredictiveUnderlyingMinScale
                            val scale = minScale + (1f - minScale) * reveal
                            scaleX = scale
                            scaleY = scale
                            if (!motion.reducedMotionEnabled) {
                                val dir = if (state.swipeEdge == BackEventCompat.EDGE_LEFT) -1f else 1f
                                translationX = dir * size.width * PuxivMotionTokens.PredictiveUnderlyingParallaxFraction * (1f - reveal)
                            } else {
                                translationX = 0f
                            }
                            alpha = 0.78f + 0.22f * reveal
                        } else {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            alpha = 0f
                        }
                    },
            ) {
                underlayContent(0f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
                        val exitP = sanitizeBackProgress(commitExitProgress.value, fallback = 0f)
                        val reveal = computePredictiveRevealProgress(p, exitP)
                        if (reveal > 0.002f && reveal < 0.998f) {
                            val scrimAlpha = PuxivMotionTokens.PredictiveScrimMaxAlpha * (1f - reveal)
                            if (scrimAlpha > 0.001f) {
                                drawRect(color = Color.Black, alpha = scrimAlpha)
                            }
                        }
                    },
            )
        } else if (transparentBackdropDuringGesture && motion.predictiveBackEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
                        val exitP = sanitizeBackProgress(commitExitProgress.value, fallback = 0f)
                        val reveal = computePredictiveRevealProgress(p, exitP)
                        if (reveal > 0.002f && reveal < 0.998f) {
                            val scrimAlpha = (0.86f * (1f - reveal)).coerceIn(0f, 0.86f)
                            if (scrimAlpha > 0.001f) {
                                drawRect(color = Color.Black, alpha = scrimAlpha)
                            }
                        }
                    },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = sanitizeBackProgress(animatedProgress.value, fallback = 0f)
                    val exitP = sanitizeBackProgress(commitExitProgress.value, fallback = 0f)
                    if (motion.predictiveBackEnabled && (p > 0.002f || exitP > 0.002f)) {
                        if (motion.reducedMotionEnabled) {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            alpha = ((1f - p * 0.35f) * (1f - exitP)).coerceIn(0f, 1f)
                            clip = false
                            shadowElevation = 0f
                        } else {
                            val easedDrag = PuxivMotionTokens.PredictiveGestureEasing.transform(p)
                            val exitSlideEased = PuxivMotionTokens.PredictiveCommitEasing.transform(exitP)
                            val exitFadeEased = PuxivMotionTokens.PredictiveCommitAlphaEasing.transform(exitP)

                            val dragScale = 1f - (1f - PuxivMotionTokens.PredictiveForegroundMinScale) * easedDrag
                            val scale = dragScale * (1f - 0.08f * exitSlideEased)
                            scaleX = scale
                            scaleY = scale

                            val fromLeftEdge = state.swipeEdge == BackEventCompat.EDGE_LEFT
                            transformOrigin = if (anchorToBottomCorners) {
                                TransformOrigin(
                                    pivotFractionX = if (fromLeftEdge) 1f else 0f,
                                    pivotFractionY = 1f,
                                )
                            } else {
                                TransformOrigin(
                                    pivotFractionX = if (fromLeftEdge) 0.84f else 0.16f,
                                    pivotFractionY = 0.5f,
                                )
                            }

                            val dir = if (fromLeftEdge) 1f else -1f
                            val dragTx = dir * size.width * PuxivMotionTokens.PredictiveHorizontalSlideFraction * easedDrag
                            val commitTx = dir * size.width * PuxivMotionTokens.PredictiveCommitExitSlideFraction * exitSlideEased
                            translationX = dragTx + commitTx

                            if (anchorToBottomCorners) {
                                translationY = 0f
                            } else {
                                val rawVerticalShift = state.touchDeltaY * 0.22f
                                val maxVertical = size.height * PuxivMotionTokens.PredictiveMaxVerticalShiftFraction
                                translationY = rawVerticalShift.coerceIn(-maxVertical, maxVertical) *
                                    easedDrag * (1f - 0.30f * exitSlideEased)
                            }

                            alpha = (1f - exitFadeEased).coerceIn(0f, 1f)
                            shape = dynamicCornerShape
                            clip = true
                            shadowElevation = (easedDrag * 16f * (1f - exitSlideEased * 0.65f)).dp.toPx()
                        }
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        alpha = 1f
                        clip = false
                        shadowElevation = 0f
                    }
                },
        ) {
            foregroundContent()
        }
    }
}
