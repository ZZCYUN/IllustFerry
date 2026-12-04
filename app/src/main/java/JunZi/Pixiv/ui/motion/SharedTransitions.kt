package JunZi.Pixiv.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

internal object PuxivTransitions {
    fun <S> pushOverlaySpec(motion: PuxivMotionConfig): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        if (motion.reducedMotionEnabled) {
            fadeIn(PuxivMotionTokens.screenEnterTween(true)) togetherWith
                fadeOut(PuxivMotionTokens.screenExitTween(true))
        } else {
            (slideInHorizontally(PuxivMotionTokens.screenEnterTween(false)) { fullWidth -> (fullWidth * 0.12f).toInt() } +
                fadeIn(PuxivMotionTokens.screenEnterTween(false)) +
                scaleIn(
                    animationSpec = PuxivMotionTokens.screenEnterTween(false),
                    initialScale = 0.96f,
                )) togetherWith
                (slideOutHorizontally(PuxivMotionTokens.screenExitTween(false)) { fullWidth -> -(fullWidth * 0.06f).toInt() } +
                    fadeOut(PuxivMotionTokens.screenExitTween(false)) +
                    scaleOut(
                        animationSpec = PuxivMotionTokens.screenExitTween(false),
                        targetScale = 0.96f,
                    ))
        }
    }

    fun <S> popOverlaySpec(motion: PuxivMotionConfig): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        if (motion.reducedMotionEnabled) {
            fadeIn(PuxivMotionTokens.screenEnterTween(true)) togetherWith
                fadeOut(PuxivMotionTokens.screenExitTween(true))
        } else {
            (slideInHorizontally(PuxivMotionTokens.screenEnterTween(false)) { fullWidth -> -(fullWidth * 0.06f).toInt() } +
                fadeIn(PuxivMotionTokens.screenEnterTween(false)) +
                scaleIn(
                    animationSpec = PuxivMotionTokens.screenEnterTween(false),
                    initialScale = 0.96f,
                )) togetherWith
                (slideOutHorizontally(PuxivMotionTokens.screenExitTween(false)) { fullWidth -> (fullWidth * 0.14f).toInt() } +
                    fadeOut(PuxivMotionTokens.screenExitTween(false)) +
                    scaleOut(
                        animationSpec = PuxivMotionTokens.screenExitTween(false),
                        targetScale = 0.94f,
                    ))
        }
    }

    fun pushEnter(motion: PuxivMotionConfig) =
        if (motion.reducedMotionEnabled) {
            fadeIn(PuxivMotionTokens.screenEnterTween(true))
        } else {
            slideInHorizontally(PuxivMotionTokens.screenEnterTween(false)) { fullWidth -> (fullWidth * 0.12f).toInt() } +
                fadeIn(PuxivMotionTokens.screenEnterTween(false)) +
                scaleIn(
                    animationSpec = PuxivMotionTokens.screenEnterTween(false),
                    initialScale = 0.96f,
                )
        }

    fun popExit(motion: PuxivMotionConfig) =
        if (motion.reducedMotionEnabled) {
            fadeOut(PuxivMotionTokens.screenExitTween(true))
        } else {
            slideOutHorizontally(PuxivMotionTokens.screenExitTween(false)) { fullWidth -> (fullWidth * 0.14f).toInt() } +
                fadeOut(PuxivMotionTokens.screenExitTween(false)) +
                scaleOut(
                    animationSpec = PuxivMotionTokens.screenExitTween(false),
                    targetScale = 0.94f,
                )
        }

    fun modalEnter(motion: PuxivMotionConfig) =
        if (motion.reducedMotionEnabled) {
            fadeIn(PuxivMotionTokens.microTween(true))
        } else {
            fadeIn(PuxivMotionTokens.screenEnterTween(false)) +
                scaleIn(
                    animationSpec = PuxivMotionTokens.screenEnterTween(false),
                    initialScale = 0.94f,
                )
        }

    fun modalExit(motion: PuxivMotionConfig) =
        if (motion.reducedMotionEnabled) {
            fadeOut(PuxivMotionTokens.microTween(true))
        } else {
            fadeOut(PuxivMotionTokens.screenExitTween(false)) +
                scaleOut(
                    animationSpec = PuxivMotionTokens.screenExitTween(false),
                    targetScale = 0.96f,
                )
        }

    fun transientEnter(motion: PuxivMotionConfig) = pushEnter(motion)

    fun transientExit(motion: PuxivMotionConfig) = popExit(motion)

    fun <S> screenSwitch(motion: PuxivMotionConfig): AnimatedContentTransitionScope<S>.() -> ContentTransform =
        pushOverlaySpec(motion)
}

/** 轻量按压弹跳反馈修饰符：在卡片/按钮按住期间做微缩放，零重排。 */
internal fun Modifier.puxivPressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val motion = LocalPuxivMotionConfig.current
    if (!enabled || motion.reducedMotionEnabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = PuxivMotionTokens.expressiveSpring(motion.reducedMotionEnabled),
        label = "press-scale",
    )
    this
        .pointerInput(enabled) {
            detectTapGestures(
                onPress = {
                    isPressed = true
                    tryAwaitRelease()
                    isPressed = false
                },
            )
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}
