package com.squeeze.app.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Shared timings, curves and colours for the motion kit, so every effect in the app moves with
 * the same feel. Anything that carries meaning (a number, a ring, a fill) snaps to its final
 * value when [rememberReducedMotion] is true; anything decorative (aurora, sparks, shimmer)
 * simply does not run.
 */
object MotionSpec {
    /** Count-ups and ring sweeps. */
    const val CountUpMillis = 1_200

    /** One aurora loop, there and back. Long, so it is felt rather than seen. */
    const val AuroraLoopMillis = 18_000

    /** Gap between staggered card entrances. */
    const val StaggerMillis = 60L

    /** A strong ease-out: fast start, long soft landing. */
    val EaseOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** The standard count-up / sweep curve. */
    fun <T> countUp(durationMillis: Int = CountUpMillis): FiniteAnimationSpec<T> =
        tween(durationMillis, easing = EaseOut)

    /** Cards settling into place: soft, barely any overshoot. */
    fun <T> softSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow)

    /** Press sink and release: quick, with a little give. */
    fun <T> pressSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)

    /** Medals and badges landing. */
    fun <T> popSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
}

/** The kit's palette: the app's blues, white, and gold (records and Pro only). */
object MotionColors {
    val Navy = Color(0xFF081C45)
    val Night = Color(0xFF050B18)
    val Blue = Color(0xFF1768FF)
    val BlueLight = Color(0xFF36A0FF)
    val Gold = Color(0xFFF5C55E)
    val GoldSoft = Color(0xFFFDE68A)
    val White = Color.White

    val Sparks: List<Color> = listOf(Blue, BlueLight, White, BlueLight)
    val Confetti: List<Color> = listOf(Blue, BlueLight, White, Color(0xFF9CCBFF), Blue)
    val GoldSparks: List<Color> = listOf(Gold, GoldSoft, White, Gold)
}

/**
 * True when the phone's animator duration scale is 0 (Remove animations): show final values
 * at once, no particles, no ambient drift.
 */
fun isReducedMotion(context: Context): Boolean =
    runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

/** [isReducedMotion] for composition; read once per context. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotion(context) }
}
