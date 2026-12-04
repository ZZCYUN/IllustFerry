package JunZi.Pixiv.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Puxiv 动效设计 Token。
 * 与设置中的「返回预测」和「减弱动效」开关联动，统一管理全应用转场曲线、弹簧阻尼和微交互节奏。
 */
internal object PuxivMotionTokens {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    /** 手势跟手映射曲线：跟手响应清晰、后段不过早封顶，确保松手收尾时仍有自然位移余量。 */
    val PredictiveGestureEasing = CubicBezierEasing(0.15f, 0.72f, 0.30f, 1.0f)
    /** 松手提交收尾曲线：承接指尖离开瞬间的初速度滑出，再柔和收停。 */
    val PredictiveCommitEasing = CubicBezierEasing(0.16f, 0.86f, 0.30f, 1.0f)
    val PredictiveCommitAlphaEasing = CubicBezierEasing(0.32f, 0.0f, 0.68f, 1.0f)

    const val PredictiveCornerRadiusMaxDp = 28f
    const val PredictiveForegroundMinScale = 0.89f
    const val PredictiveHorizontalSlideFraction = 0.13f
    const val PredictiveCommitExitSlideFraction = 0.48f
    const val PredictiveMaxVerticalShiftFraction = 0.06f
    const val PredictiveUnderlyingParallaxFraction = 0.055f
    const val PredictiveUnderlyingMinScale = 0.935f
    const val PredictiveScrimMaxAlpha = 0.26f
    val FullScreenDragDismissThreshold: Dp = 110.dp

    fun <T> screenEnterTween(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 140 else 280,
            easing = EmphasizedDecelerate,
        )

    fun <T> screenExitTween(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 110 else 220,
            easing = EmphasizedAccelerate,
        )

    fun <T> predictiveCommitTween(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 120 else 220,
            easing = PredictiveCommitEasing,
        )

    fun <T> predictiveCommitLinearTween(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 120 else 220,
            easing = androidx.compose.animation.core.LinearEasing,
        )

    fun <T> microTween(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 90 else 180,
            easing = StandardEasing,
        )

    fun <T> springCancel(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) {
            tween(durationMillis = 120, easing = StandardEasing)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        }

    fun <T> expressiveSpring(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) {
            tween(durationMillis = 120, easing = StandardEasing)
        } else {
            spring(
                dampingRatio = 0.62f,
                stiffness = Spring.StiffnessMedium,
            )
        }
}

@Immutable
data class PuxivMotionConfig(
    val predictiveBackEnabled: Boolean = true,
    val reducedMotionEnabled: Boolean = false,
)

internal val LocalPuxivMotionConfig = staticCompositionLocalOf { PuxivMotionConfig() }

@Composable
internal fun rememberMotionConfig(): PuxivMotionConfig = LocalPuxivMotionConfig.current
