package com.squeeze.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** What the user chose in Settings. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Whether the app is currently rendering dark.
 *
 * Exposed as a composition local because several brand surfaces need the answer and must
 * not each re-derive it from the system setting, which would ignore an explicit override.
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Brand.Blue,
    onPrimary = Color.White,
    primaryContainer = Brand.Ice,
    onPrimaryContainer = Brand.BlueDeep,

    secondary = Brand.Navy,
    onSecondary = Color.White,
    secondaryContainer = Brand.Sunken,
    onSecondaryContainer = Brand.Navy,

    tertiary = Brand.BlueDeep,
    onTertiary = Color.White,

    background = Brand.Ground,
    onBackground = Brand.Navy,
    surface = Brand.Card,
    onSurface = Brand.Navy,

    // The pale disc behind the full-colour mark, and any inset that should read as
    // "recessed but still white-ish".
    surfaceVariant = Brand.Ice,
    onSurfaceVariant = Brand.Muted,

    // Material derives these from the primary when they are left unset, which tints every
    // default Card a pale lavender — visibly off-brand against the flat white the design is
    // built on. Pinning them to the real neutrals is what keeps a stock Card looking like
    // the rest of the app.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Brand.Sunken,
    surfaceContainerHigh = Brand.Sunken,
    surfaceContainerHighest = Brand.Ice,
    surfaceBright = Color.White,
    surfaceDim = Brand.Sunken,

    // Elevation overlay colour. Left at its default, a raised surface picks up a blue wash.
    surfaceTint = Color.Transparent,

    error = Brand.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),

    // The edge of a field or an unpicked chip: firmer than a card's, because it is there to be tapped.
    outline = Color(0xFF9DB0D3),
    outlineVariant = Brand.Line,
)

private val DarkColors = darkColorScheme(
    primary = Brand.DarkBlue,
    onPrimary = Color(0xFF04122B),
    primaryContainer = Brand.DarkIce,
    onPrimaryContainer = Color(0xFFCFE0FF),

    secondary = Color(0xFFCFE0FF),
    onSecondary = Brand.Navy,
    secondaryContainer = Brand.DarkSunken,
    onSecondaryContainer = Color(0xFFCFE0FF),

    tertiary = Brand.DarkBlue,
    onTertiary = Color(0xFF04122B),

    background = Brand.DarkGround,
    onBackground = Brand.DarkInk,
    surface = Brand.DarkCard,
    onSurface = Brand.DarkInk,

    surfaceVariant = Brand.DarkIce,
    onSurfaceVariant = Brand.DarkMuted,

    surfaceContainerLowest = Brand.DarkGround,
    surfaceContainerLow = Brand.DarkCard,
    surfaceContainer = Brand.DarkCard,
    surfaceContainerHigh = Brand.DarkSunken,
    surfaceContainerHighest = Brand.DarkSunken,
    surfaceBright = Brand.DarkSunken,
    surfaceDim = Brand.DarkGround,
    surfaceTint = Color.Transparent,

    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Color(0xFF465B8C),
    outlineVariant = Brand.DarkLine,
)

/**
 * The brand sheet's type scale.
 *
 * Sizes are the design's own, taken from its phone frame rather than its desktop hero: the
 * mockup's 355px phone is close to a real handset, so `.metric` at 68px maps to 68sp and
 * `.stat b` at 18px maps to 18sp directly. The one exception is the hero wordmark, where the
 * design's own `max-width:720px` breakpoint drops 74px to 48px — that is the design telling
 * us what it wants at phone width, so [Typography.displayMedium] uses 48sp.
 *
 * Tracking is scaled with the size rather than copied, since -5px at 74px and -5px at 48px
 * are very different tightnesses. The ratio (about -0.068em) is what stays constant.
 */
/**
 * One family drawn from a variable font: a [Font] for each standard weight, each pinned to that
 * weight on the font's own axis, so `FontWeight.ExtraBold` on any Text still finds a real face.
 * [min] and [max] are the axis range; weights outside it are clamped rather than faked.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variableFamily(res: Int, min: Int = 100, max: Int = 900): androidx.compose.ui.text.font.FontFamily =
    androidx.compose.ui.text.font.FontFamily(
        listOf(100, 200, 300, 400, 500, 600, 700, 800, 900).map { w ->
            androidx.compose.ui.text.font.Font(
                res,
                FontWeight(w),
                variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
                    androidx.compose.ui.text.font.FontVariation.weight(w.coerceIn(min, max)),
                ),
            )
        },
    )

/** Outfit (SIL OFL, third_party/outfit): the big thin numbers and headings. */
val Outfit = variableFamily(com.squeeze.app.R.font.outfit)

/** Inter (SIL OFL, third_party/inter): everything you read. */
val Inter = variableFamily(com.squeeze.app.R.font.inter)

private fun TextStyle.display() = copy(fontFamily = Outfit)
private fun TextStyle.reading() = copy(fontFamily = Inter)

/**
 * Readex Pro (SIL OFL, third_party/readex-pro), for Arabic. Drawn for Arabic and Latin together,
 * so numbers and the odd English word inside Arabic text still look like the brand.
 */
val ArabicFont = variableFamily(com.squeeze.app.R.font.readex_pro, min = 160, max = 700)

/**
 * The same scale for Arabic: Readex Pro, no letter spacing (it pulls joined letters apart), and
 * line heights left to the font, whose taller marks above and below the line would be clipped by
 * the Latin heights.
 */
private fun TextStyle.arabic() = copy(
    fontFamily = ArabicFont,
    letterSpacing = 0.sp,
    lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
)

private val SqueezeTypography = Typography().run {
    copy(
        // `.metric` — the hero number, the whole point of the home screen.
        displayLarge = displayLarge.copy(
            fontWeight = FontWeight.ExtraLight,
            fontSize = 72.sp,
            lineHeight = 74.sp,
            letterSpacing = (-3).sp,
        ),
        // `.wordmark` at the design's phone breakpoint.
        displayMedium = displayMedium.copy(
            fontWeight = FontWeight.Light,
            fontSize = 48.sp,
            lineHeight = 52.sp,
            letterSpacing = (-1.6).sp,
        ),
        displaySmall = displaySmall.copy(
            fontWeight = FontWeight.Light,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.8).sp,
        ),
        // `.celebrate h2`
        headlineMedium = headlineMedium.copy(
            fontWeight = FontWeight.Normal,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.5).sp,
        ),
        // `.panel h3`
        headlineSmall = headlineSmall.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.4).sp,
        ),
        // `.metric small` — the unit riding beside the hero number.
        titleLarge = titleLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp,
        ),
        // `.stat b`, `.mini-brand`
        titleMedium = titleMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.3).sp,
        ),
        // `.feature h4`, `.history h4`
        titleSmall = titleSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            letterSpacing = (-0.2).sp,
        ),
        // `.eyebrow`, and the label on both buttons.
        labelLarge = labelLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
        ),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        // `.sub`, `.row`, `.feature p`
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
        // `.nav`
        labelMedium = labelMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.1.sp,
        ),
        // `.stat span`
        labelSmall = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.4.sp,
        ),
    )
}.let { t ->
    t.copy(
        displayLarge = t.displayLarge.display(),
        displayMedium = t.displayMedium.display(),
        displaySmall = t.displaySmall.display(),
        headlineLarge = t.headlineLarge.display(),
        headlineMedium = t.headlineMedium.display(),
        headlineSmall = t.headlineSmall.display(),
        titleLarge = t.titleLarge.reading(),
        titleMedium = t.titleMedium.reading(),
        titleSmall = t.titleSmall.reading(),
        bodyLarge = t.bodyLarge.reading(),
        bodyMedium = t.bodyMedium.reading(),
        bodySmall = t.bodySmall.reading(),
        labelLarge = t.labelLarge.reading(),
        labelMedium = t.labelMedium.reading(),
        labelSmall = t.labelSmall.reading(),
    )
}

private val ArabicTypography = SqueezeTypography.let { t ->
    t.copy(
        displayLarge = t.displayLarge.arabic(),
        displayMedium = t.displayMedium.arabic(),
        displaySmall = t.displaySmall.arabic(),
        headlineLarge = t.headlineLarge.arabic(),
        headlineMedium = t.headlineMedium.arabic(),
        headlineSmall = t.headlineSmall.arabic(),
        titleLarge = t.titleLarge.arabic(),
        titleMedium = t.titleMedium.arabic(),
        titleSmall = t.titleSmall.arabic(),
        bodyLarge = t.bodyLarge.arabic(),
        bodyMedium = t.bodyMedium.arabic(),
        bodySmall = t.bodySmall.arabic(),
        labelLarge = t.labelLarge.arabic(),
        labelMedium = t.labelMedium.arabic(),
        labelSmall = t.labelSmall.arabic(),
    )
}

/** Whether the app is drawing in Arabic, right to left. */
val LocalArabic = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Dark and light are separately designed schemes, not one flipped.
 *
 * Material You dynamic colour is deliberately not used. The identity is two specific
 * colours; letting the wallpaper repaint them would mean the same screenshot looks like a
 * different product on every phone.
 */
@Composable
fun SqueezeTheme(
    // Matches the stored default, so a preview shows what a new user actually gets.
    themeMode: ThemeMode = ThemeMode.LIGHT,
    arabic: Boolean = com.squeeze.app.i18n.Translator.arabic,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // The layout direction is set both ways, so English stays left to right on an Arabic phone.
    CompositionLocalProvider(
        LocalIsDarkTheme provides dark,
        LocalArabic provides arabic,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (arabic) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        val colors = if (dark) DarkColors else LightColors
        MaterialTheme(
            colorScheme = colors,
            typography = if (arabic) ArabicTypography else SqueezeTypography,
        ) {
            // MaterialTheme does not set the content colour, so a Text with no colour of its own
            // took whatever an outer Surface left behind: navy from the light app inside an
            // always-dark screen, or black in an activity or window with no Surface at all.
            // The theme's own ink is the right default for everything drawn on its ground.
            CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides colors.onBackground,
                content = content,
            )
        }
    }
}

/**
 * Sets the status and navigation bar icons for what is drawn under them: light icons on a dark
 * ground ([darkGround] true), dark icons on a light one. A screen that keeps its own fixed ground
 * whatever the app theme (the paywall, onboarding) calls this too; when it leaves, the icons go
 * back to what the screen under it asks for.
 */
@Composable
fun SystemBarIcons(darkGround: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (view.isInEditMode) return
    val hold = androidx.compose.runtime.remember(view) { BarHold(darkGround) }
    androidx.compose.runtime.DisposableEffect(view, hold) {
        val window = view.context.findWindow()
        if (window == null) {
            onDispose { }
        } else {
            val holds = barHolds.getOrPut(window) { mutableListOf() }
            holds += hold
            showBars(window)
            onDispose {
                holds -= hold
                showBars(window)
            }
        }
    }
    androidx.compose.runtime.SideEffect {
        if (hold.dark != darkGround) {
            hold.dark = darkGround
            view.context.findWindow()?.let(::showBars)
        }
    }
}

/** One screen's wish for the bars. The one that came last and is still here has its way. */
private class BarHold(var dark: Boolean)

// Screens cross over: the next one arrives before the last one leaves. Each used to put back what
// it had found, so two dark screens in a row could leave white icons on a light page.
private val barHolds = java.util.WeakHashMap<android.view.Window, MutableList<BarHold>>()

private fun showBars(window: android.view.Window) {
    val dark = barHolds[window]?.lastOrNull()?.dark ?: return
    val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
    controller.isAppearanceLightStatusBars = !dark
    controller.isAppearanceLightNavigationBars = !dark
}

private tailrec fun android.content.Context.findWindow(): android.view.Window? = when (this) {
    is android.app.Activity -> window
    is android.content.ContextWrapper -> baseContext.findWindow()
    else -> null
}
